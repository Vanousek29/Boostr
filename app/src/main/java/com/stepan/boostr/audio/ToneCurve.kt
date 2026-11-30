package com.stepan.boostr.audio

import com.stepan.boostr.data.EQ_FREQS_HZ
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Převod 10 posuvníků na hladkou křivku pro DynamicsProcessing.
 *
 * Proč: DynamicsProcessing EQ není "zvonek" kolem frekvence, ale SCHODIŠTĚ –
 * každé pásmo dá svůj zisk natvrdo všemu mezi dvěma hranicemi (FFT biny).
 * S 10 pásmy to jsou velké skoky a basa se "rozmaže" do středů.
 * Wavelet i Equalizer314 (github.com/bearinmindcat/Equalizer314) proto používají
 * hodně úzkých pásem (127–128) a do nich navzorkují plynulou křivku.
 *
 * Tady: 64 pásem log rozestupem 20 Hz–20 kHz, křivka přes 10 bodů
 * interpolovaná PCHIP (monotónní kubika – nepřestřelí, na rozdíl od Catmull-Rom).
 */
object ToneCurve {

    /** Počet pásem pre-EQ v DynamicsProcessing (API zvládne max 128). */
    const val DP_BANDS = 64

    private const val F_LO = 20f
    private const val F_HI = 20000f
    private const val F_TOP = 22000f

    /** Hranice pásem. Pásmo i pokrývá (CUTOFFS[i-1], CUTOFFS[i]]. */
    val CUTOFFS: FloatArray = FloatArray(DP_BANDS) { i ->
        if (i == DP_BANDS - 1) F_TOP else F_LO * (F_HI / F_LO).pow(i / (DP_BANDS - 2f))
    }

    /** Frekvence, na které se zisk pásma změří (geometrický střed pásma). */
    val CENTERS: FloatArray = FloatArray(DP_BANDS) { i ->
        val lo = if (i == 0) F_LO / 1.5f else CUTOFFS[i - 1]
        sqrt(lo * min(CUTOFFS[i], F_HI * 1.1f))
    }

    // ---------- Bass Boost ----------

    /** Bass Boost na 100 % = +8 dB ve špičce. */
    const val BASS_BOOST_MAX_DB = 8f

    /** Střed "punče" basy. Kolem 70 Hz je kopák a basová linka – ne sub-hučení ani zahuhlané středy. */
    private const val BASS_CENTER_HZ = 70f

    /** Šířka v oktávách (gaussovka v log frekvenci). */
    private const val BASS_WIDTH_OCT = 0.85f

    // ---------- veřejné API ----------

    /** Zisk v dB pro každé DP pásmo. */
    fun dpGains(bands: List<Float>, bassBoostDb: Float): FloatArray =
        FloatArray(DP_BANDS) { i -> gainAt(bands, bassBoostDb, CENTERS[i]) }

    /** Největší zisk v rozsahu frekvencí (pro nastavení kompresoru). */
    fun maxGain(gains: FloatArray, loHz: Float, hiHz: Float): Float {
        var m = -99f
        for (i in 0 until DP_BANDS) {
            val f = CENTERS[i]
            if (f >= loHz && f <= hiHz && gains[i] > m) m = gains[i]
        }
        return if (m == -99f) 0f else m
    }

    /** Výsledná křivka (EQ + Bass Boost) v dB na frekvenci [f]. */
    fun gainAt(bands: List<Float>, bassBoostDb: Float, f: Float): Float {
        var g = interpolate(bands, f)
        // Pod ~30 Hz zesílení pomalu ubereme: sluchátka ani mobil to nezahrajou,
        // jen by to žralo rezervu a nutilo kompresor/limiter tlumit všechno ostatní.
        if (g > 0f) g *= subsonicTaper(f)
        if (bassBoostDb > 0f) {
            val oct = log2(f / BASS_CENTER_HZ)
            g += bassBoostDb * exp(-(oct * oct) / (2f * BASS_WIDTH_OCT * BASS_WIDTH_OCT)) * subsonicTaper(f)
        }
        return g.coerceIn(-15f, 12f) // víc než +12 dB v jednom místě už jen nutí kompresor tlumit
    }

    // ---------- interní ----------

    private fun subsonicTaper(f: Float): Float = when {
        f >= 32f -> 1f
        f <= 14f -> 0f
        else -> {
            val t = (f - 14f) / (32f - 14f)
            t * t * (3f - 2f * t) // smoothstep
        }
    }

    private fun log2(x: Float): Float = (ln(x.toDouble()) / ln(2.0)).toFloat()

    /** PCHIP (Fritsch–Carlson) interpolace v log2(frekvence). Mimo rozsah drží krajní hodnotu. */
    private fun interpolate(bands: List<Float>, f: Float): Float {
        val n = min(bands.size, EQ_FREQS_HZ.size)
        if (n == 0) return 0f
        if (n == 1) return bands[0]
        val x = FloatArray(n) { log2(EQ_FREQS_HZ[it]) }
        val y = FloatArray(n) { bands[it] }
        val xf = log2(f)
        if (xf <= x[0]) return y[0]
        if (xf >= x[n - 1]) return y[n - 1]

        val h = FloatArray(n - 1) { x[it + 1] - x[it] }
        val d = FloatArray(n - 1) { (y[it + 1] - y[it]) / h[it] }
        val m = FloatArray(n)
        m[0] = d[0]
        m[n - 1] = d[n - 2]
        for (k in 1 until n - 1) {
            m[k] = if (d[k - 1] * d[k] <= 0f) 0f else {
                val w1 = 2f * h[k] + h[k - 1]
                val w2 = h[k] + 2f * h[k - 1]
                (w1 + w2) / (w1 / d[k - 1] + w2 / d[k])
            }
        }
        var k = 0
        while (k < n - 2 && xf > x[k + 1]) k++
        val t = (xf - x[k]) / h[k]
        val t2 = t * t
        val t3 = t2 * t
        val h00 = 2f * t3 - 3f * t2 + 1f
        val h10 = t3 - 2f * t2 + t
        val h01 = -2f * t3 + 3f * t2
        val h11 = t3 - t2
        return h00 * y[k] + h10 * h[k] * m[k] + h01 * y[k + 1] + h11 * h[k] * m[k + 1]
    }
}
