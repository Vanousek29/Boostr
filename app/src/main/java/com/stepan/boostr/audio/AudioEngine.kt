package com.stepan.boostr.audio

import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.util.Log
import com.stepan.boostr.data.BoostrState
import com.stepan.boostr.data.EQ_FREQS_HZ
import com.stepan.boostr.data.EffectId
import com.stepan.boostr.data.EngineStatus
import com.stepan.boostr.data.EngineStatusStore
import com.stepan.boostr.data.ProcessingMode
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Audio engine Boostru.
 *
 * Řetězec na každé audio session:
 *   DynamicsProcessing: input gain (preamp + boost) → 10pásmový pre-EQ (+ bass boost) → limiter
 *   + LoudnessEnhancer (efekt Loudness)
 *   + Virtualizer (efekt Virtualizer, na hodně telefonech nedělá nic)
 *
 * Volá se jen z hlavního vlákna (service).
 */
@Suppress("DEPRECATION") // Virtualizer je deprecated, ale pořád funguje
class AudioEngine(private val context: Context) {

    private class SessionFx(
        val dp: DynamicsProcessing,
        val loudness: LoudnessEnhancer?,
        val virtualizer: Virtualizer?,
    ) {
        fun release() {
            runCatching { dp.release() }
            runCatching { loudness?.release() }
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
        val loudness = runCatching { LoudnessEnhancer(session) }
            .onFailure { Log.w(TAG, "LoudnessEnhancer unavailable", it) }
            .getOrNull()
        val virtualizer = runCatching { Virtualizer(PRIORITY, session) }
            .onFailure { Log.w(TAG, "Virtualizer unavailable", it) }
            .getOrNull()
        return SessionFx(dp, loudness, virtualizer)
    }

    private fun dpConfig(): DynamicsProcessing.Config =
        DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            CHANNELS,
            true, BANDS,   // pre-EQ
            false, 0,      // multiband compressor (nepoužíváme)
            false, 0,      // post-EQ (nepoužíváme)
            true,          // limiter
        ).build()

    private fun applyTo(fx: SessionFx, s: BoostrState) {
        val bass = s.effects.getValue(EffectId.BASS)
        val loud = s.effects.getValue(EffectId.LOUDNESS)
        val lim = s.effects.getValue(EffectId.LIMITER)
        val virt = s.effects.getValue(EffectId.VIRTUALIZER)
        val bassAmount = if (bass.enabled) bass.value / 100f else 0f

        try {
            val eq = DynamicsProcessing.Eq(true, true, BANDS)
            for (i in 0 until BANDS) {
                val gain = (s.bands.getOrElse(i) { 0f } + BASS_CURVE[i] * bassAmount).coerceIn(-15f, 20f)
                eq.setBand(i, DynamicsProcessing.EqBand(true, CUTOFFS[i], gain))
            }
            fx.dp.setPreEqAllChannelsTo(eq)
            fx.dp.setInputGainAllChannelsTo(s.preampDb + s.boostDb)
            fx.dp.setLimiterAllChannelsTo(
                DynamicsProcessing.Limiter(
                    true,           // inUse
                    lim.enabled,    // enabled
                    0,              // linkGroup
                    1f,             // attack ms
                    60f,            // release ms
                    20f,            // ratio (skoro brickwall)
                    lim.value,      // threshold = ceiling v dB
                    0f,             // postGain
                ),
            )
            fx.dp.setEnabled(s.enabled)
        } catch (e: Exception) {
            // Typicky IllegalStateException: jiná appka s vyšší prioritou nám vzala kontrolu.
            Log.w(TAG, "Failed to apply DynamicsProcessing", e)
        }

        fx.loudness?.let {
            runCatching {
                it.setTargetGain((loud.value * 100).roundToInt()) // mB = dB × 100
                it.setEnabled(s.enabled && loud.enabled)
            }
        }

        fx.virtualizer?.let {
            runCatching {
                if (it.strengthSupported) it.setStrength((virt.value * 10).roundToInt().coerceIn(0, 1000).toShort())
                it.setEnabled(s.enabled && virt.enabled)
            }
        }
    }

    private fun publish() {
        val names = attached.keys.map { session ->
            if (session == GLOBAL_SESSION) "All audio" else appLabel(appSessions[session])
        }.distinct()
        EngineStatusStore.set(EngineStatus(attachedTo = names, error = error))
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

    companion object {
        private const val TAG = "BoostrEngine"
        private const val PRIORITY = 1000
        private const val CHANNELS = 2
        private const val GLOBAL_SESSION = 0
        private const val SPOTIFY = "com.spotify.music"

        private val BANDS = EQ_FREQS_HZ.size

        /**
         * DynamicsProcessing EQ nemá "střed pásma", ale horní hranici (cutoff).
         * Hranice dáme geometricky mezi sousední středy: 31|44|88|177|354|707|1414|2828|5657|11314|20000
         */
        private val CUTOFFS: FloatArray = FloatArray(BANDS) { i ->
            if (i < BANDS - 1) sqrt(EQ_FREQS_HZ[i] * EQ_FREQS_HZ[i + 1]) else 20000f
        }

        /** Kolik dB přidá Bass Boost na 100 % do jednotlivých pásem. */
        private val BASS_CURVE = floatArrayOf(8f, 7f, 4.5f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f)
    }
}
