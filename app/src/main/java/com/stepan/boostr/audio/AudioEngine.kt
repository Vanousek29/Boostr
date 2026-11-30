package com.stepan.boostr.audio

import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer
import android.util.Log
import com.stepan.boostr.data.BoostrState
import com.stepan.boostr.data.EffectId
import com.stepan.boostr.data.EngineStatusStore
import com.stepan.boostr.data.ProcessingMode
import kotlin.math.roundToInt

/**
 * Audio engine Boostru (v0.4).
 *
 * Řetězec na každé audio session (vše v jednom DynamicsProcessing):
 *   input gain (boost + preamp) → 64pásmový plynulý EQ → 5pásmový kompresor → limiter
 *
 * Co bylo špatně ve v0.3 a proč se basy a zbytek navzájem "tlumily":
 *  1. Výchozí FFT rámec DynamicsProcessing je 10 ms = biny ~94 Hz široké.
 *     31 Hz, 62 Hz i 125 Hz padaly skoro do stejných binů → basa se rozmazala a zahuhlala středy.
 *     Teď 40 ms rámec (~23 Hz biny), stejně jako Equalizer314 (ten má 40–80 ms).
 *  2. Jen 10 EQ pásem = schodiště se skoky. Teď 64 pásem s plynulou křivkou (viz [ToneCurve]).
 *  3. Kompresor měl pevný práh −4 dB → tlačil hudbu i když nic nezesilujeme
 *     a Bass Boost hned zase "snědl". Teď se práh každého pásma počítá z toho,
 *     kolik do pásma opravdu přidáváme – komprimuje jen tolik, aby se pásmo vešlo.
 *  4. Celou hlasitost hlídal hlavně jeden limiter: každý kopák stáhl i zpěv (pumpování).
 *     Teď špičky chytá 5 samostatných pásem (sub, basa, spodní středy, středy, výšky),
 *     takže basa tlumí jen basu. Limiter na konci jen pojistka, s delším release.
 *  5. LoudnessEnhancer byl další kompresor navíc na stejném zvuku → zdvojené pumpování.
 *     Odstraněn; Loudness se teď dělá v kompresoru (zvedne tiché pasáže, špičky ne).
 *
 * Volá se jen z hlavního vlákna (service).
 */
@Suppress("DEPRECATION") // Virtualizer je deprecated, ale pořád funguje
class AudioEngine(private val context: Context) {

    private class SessionFx(
        val dp: DynamicsProcessing,
        val virtualizer: Virtualizer?,
    ) {
        fun release() {
            runCatching { dp.release() }
            runCatching { virtualizer?.release() }
        }
    }

    /** Session, které nám ohlásily přehrávače (session ID → package). Pamatujeme si je i v globálním režimu. */
    private val appSessions = linkedMapOf<Int, String?>()

    /** Na které session jsou právě navěšené efekty. */
    private val attached = mutableMapOf<Int, SessionFx>()

    private var state: BoostrState? = null
    private var error: String? = null

    // ---------- veřejné API ----------

    fun onSessionOpened(session: Int, packageName: String?) {
        if (session <= 0) return
        Log.d(TAG, "open session=$session pkg=$packageName")
        appSessions[session] = packageName
        reconcile()
    }

    fun onSessionClosed(session: Int) {
        Log.d(TAG, "close session=$session")
        appSessions.remove(session)
        reconcile()
    }

    fun apply(newState: BoostrState) {
        val modeChanged = state?.mode != newState.mode
        state = newState
        if (modeChanged) reconcile()
        attached.values.forEach { applyTo(it, newState) }
    }

    fun release() {
        attached.values.forEach { it.release() }
        attached.clear()
        appSessions.clear()
        publish()
    }

    // ---------- interní ----------

    /** Navěsí / odvěsí efekty tak, aby odpovídaly režimu a známým session. */
    private fun reconcile() {
        val s = state ?: return
        // V globálním režimu jen session 0 (výstupní mix), jinak bychom Spotify zesílili dvakrát.
        val wanted: Set<Int> = if (s.mode == ProcessingMode.GLOBAL) setOf(GLOBAL_SESSION) else appSessions.keys.toSet()

        (attached.keys - wanted).forEach { attached.remove(it)?.release() }

        error = null
        (wanted - attached.keys).forEach { session ->
            val fx = create(session)
            if (fx != null) {
                attached[session] = fx
                applyTo(fx, s)
            }
        }
        publish()
    }

    private fun create(session: Int): SessionFx? {
        val dp = try {
            DynamicsProcessing(PRIORITY, session, dpConfig())
        } catch (e: Exception) {
            Log.w(TAG, "DynamicsProcessing failed for session $session", e)
            error = if (session == GLOBAL_SESSION) {
                "Global mode isn't supported on this phone. Switch to \"Spotify & music apps\"."
            } else {
                "Couldn't attach to the music app (${e.javaClass.simpleName})"
            }
            return null
        }
        val virtualizer = runCatching { Virtualizer(PRIORITY, session) }
            .onFailure { Log.w(TAG, "Virtualizer unavailable", it) }
            .getOrNull()
        return SessionFx(dp, virtualizer)
    }

    private fun dpConfig(): DynamicsProcessing.Config =
        DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            CHANNELS,
            true, ToneCurve.DP_BANDS, // pre-EQ: 64 úzkých pásem
            true, MBC_BANDS.size,     // 5pásmový kompresor
            false, 0,                 // post-EQ (nepoužíváme)
            true,                     // limiter
        )
            // Délka FFT rámce = rozlišení v basech. Výchozích 10 ms basy rozmazávalo.
            .setPreferredFrameDuration(FRAME_MS)
            .build()

    private fun applyTo(fx: SessionFx, s: BoostrState) {
        val bass = s.effects.getValue(EffectId.BASS)
        val loud = s.effects.getValue(EffectId.LOUDNESS)
        val lim = s.effects.getValue(EffectId.LIMITER)
        val virt = s.effects.getValue(EffectId.VIRTUALIZER)

        val bassDb = if (bass.enabled) bass.value / 100f * ToneCurve.BASS_BOOST_MAX_DB else 0f
        val eqGains = ToneCurve.dpGains(s.bands, bassDb)
        val inputGain = s.preampDb + s.boostDb
        val makeup = if (loud.enabled) loud.value else 0f

        try {
            val eq = DynamicsProcessing.Eq(true, true, ToneCurve.DP_BANDS)
            for (i in 0 until ToneCurve.DP_BANDS) {
                eq.setBand(i, DynamicsProcessing.EqBand(true, ToneCurve.CUTOFFS[i], eqGains[i]))
            }
            fx.dp.setPreEqAllChannelsTo(eq)
            fx.dp.setInputGainAllChannelsTo(inputGain)

            var anyMbc = false
            val mbc = DynamicsProcessing.Mbc(true, true, MBC_BANDS.size)
            var lo = 0f
            MBC_BANDS.forEachIndexed { i, b ->
                // Kolik dB do tohohle pásma celkem přidáváme (boost + preamp + nejvyšší bod EQ v pásmu).
                val added = inputGain + ToneCurve.maxGain(eqGains, lo, b.cutoff)
                val band = mbcBand(b, added, makeup)
                if (band.isEnabled) anyMbc = true
                mbc.setBand(i, band)
                lo = b.cutoff
            }
            mbc.isEnabled = anyMbc
            fx.dp.setMbcAllChannelsTo(mbc)

            fx.dp.setLimiterAllChannelsTo(
                DynamicsProcessing.Limiter(
                    true,           // inUse
                    lim.enabled,    // enabled
                    0,              // linkGroup – oba kanály spolu, ať se neposouvá stereo
                    1f,             // attack ms
                    LIMITER_RELEASE_MS,
                    20f,            // ratio – skutečný limiter
                    lim.value,      // threshold = ceiling v dB
                    0f,             // postGain
                ),
            )
            fx.dp.setEnabled(s.enabled)
        } catch (e: Exception) {
            // Typicky IllegalStateException: jiná appka s vyšší prioritou nám vzala kontrolu.
            Log.w(TAG, "Failed to apply DynamicsProcessing", e)
        }

        fx.virtualizer?.let {
            runCatching {
                if (it.strengthSupported) it.setStrength((virt.value * 10).roundToInt().coerceIn(0, 1000).toShort())
                it.setEnabled(s.enabled && virt.enabled)
            }
        }
    }

    /**
     * Kompresor jednoho pásma, nastavený tak, aby se jeho špičky po zesílení vešly pod [TARGET_PEAK_DB].
     *
     * Hudba ze Spotify má špičky kolem [SOURCE_PEAK_DB]. Když pásmo zesílíme o `added` dB,
     * špička bude na `in = SOURCE_PEAK_DB + added`. Hledáme práh T a poměr R tak, aby
     *   T + (in − T) / R + makeup = TARGET_PEAK_DB
     * → komprese začne až tam, kde by jinak hrozilo přebuzení. Čím víc zesilujeme, tím vyšší poměr.
     * Tiché pasáže (pod prahem) zůstanou zesílené celé – proto je to hlasitější a nepumpuje to.
     */
    private fun mbcBand(b: MbcSetting, added: Float, makeup: Float): DynamicsProcessing.MbcBand {
        val inPeak = SOURCE_PEAK_DB + added
        // Nic nepřidáváme → pásmo necháme úplně na pokoji (žádná komprese "jen tak").
        val needsCompression = added + makeup > 0.5f
        val active = needsCompression || makeup > 0f

        var ratio = 1f
        var threshold = 0f
        if (needsCompression) {
            val over = inPeak + makeup - TARGET_PEAK_DB
            ratio = (1.5f + over / 3f).coerceIn(1.5f, 4.5f)
            threshold = ((TARGET_PEAK_DB - makeup - inPeak / ratio) / (1f - 1f / ratio)).coerceIn(-36f, -0.5f)
        }
        return DynamicsProcessing.MbcBand(
            active,         // enabled
            b.cutoff,       // horní hranice pásma (Hz)
            b.attack,       // ms
            b.release,      // ms
            ratio,
            threshold,      // dB
            KNEE_DB,        // měkký nástup
            -90f,           // noise gate (vypnuto)
            1f,             // expander (vypnuto)
            0f,             // preGain
            makeup,         // postGain = Loudness
        )
    }

    private fun publish() {
        val names = attached.keys.map { session ->
            if (session == GLOBAL_SESSION) "All audio" else appLabel(appSessions[session])
        }.distinct()
        EngineStatusStore.update { it.copy(attachedTo = names, error = error) }
    }

    private fun appLabel(pkg: String?): String = when (pkg) {
        null -> "music app"
        SPOTIFY -> "Spotify"
        else -> try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            pkg
        }
    }

    private class MbcSetting(val cutoff: Float, val attack: Float, val release: Float)

    companion object {
        private const val TAG = "BoostrEngine"
        private const val PRIORITY = 1000
        private const val CHANNELS = 2
        private const val GLOBAL_SESSION = 0
        private const val SPOTIFY = "com.spotify.music"

        /** FFT rámec v ms. 40 ms ≈ 23 Hz biny při 48 kHz – basy jdou od sebe oddělit. */
        private const val FRAME_MS = 40f

        /** Kde mají hudební mastery obvykle špičky (Spotify ~ −1 dBTP). */
        private const val SOURCE_PEAK_DB = -1f

        /** Kam chceme špičky každého pásma dostat. Rezerva 2 dB, aby součet pásem limiter skoro nepotřeboval. */
        private const val TARGET_PEAK_DB = -2f

        private const val KNEE_DB = 8f

        /** Delší release = limiter nepumpuje do rytmu, jen tiše chytí špičku. */
        private const val LIMITER_RELEASE_MS = 150f

        /**
         * 5 pásem kompresoru. Basy pomalejší attack (ať kopák projde a basa nepraská),
         * výšky rychlé. Každé pásmo se tlumí samo → kopák nestáhne zpěv.
         */
        private val MBC_BANDS = listOf(
            MbcSetting(cutoff = 90f, attack = 30f, release = 250f),     // sub-basy
            MbcSetting(cutoff = 250f, attack = 20f, release = 200f),    // basa, kopák
            MbcSetting(cutoff = 1200f, attack = 12f, release = 150f),   // spodní středy, tělo zpěvu
            MbcSetting(cutoff = 5000f, attack = 6f, release = 110f),    // zpěv, kytary, prezence
            MbcSetting(cutoff = 20000f, attack = 3f, release = 80f),    // výšky, činely
        )
    }
}
