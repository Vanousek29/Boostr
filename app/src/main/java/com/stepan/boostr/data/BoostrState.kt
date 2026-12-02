package com.stepan.boostr.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import kotlin.math.roundToInt

const val MAX_BOOST_DB = 12f

val EQ_FREQS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
val EQ_FREQS_HZ = listOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

/**
 * @param matchDevice když se připojí sluchátka, jejichž jméno tohle obsahuje (bez ohledu na velká písmena
 * a mezery), preset se sám načte – pokud uživatel k zařízení nepřiřadil jiný.
 */
data class Preset(
    val name: String,
    val bands: List<Float>,
    val builtIn: Boolean = false,
    val matchDevice: String? = null,
)

private val GENERAL_PRESETS = listOf(
    Preset("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), builtIn = true),
    Preset("Bass", listOf(5f, 4.5f, 3.5f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f), builtIn = true),
    Preset("Loud", listOf(4f, 3f, 1.5f, 0f, -1f, 0f, 1f, 2.5f, 3f, 3f), builtIn = true),
    Preset("Vocal", listOf(-2f, -2f, -1f, 0.5f, 2f, 3f, 3f, 2f, 0f, -1f), builtIn = true),
)

/**
 * Presety na konkrétní sluchátka.
 *
 * CMF Buds 2 Plus – podle měření SoundGuys (B&K 5128): silné sub-basy (20–60 Hz),
 * ale basa 100–250 Hz propadá → kopák a basová linka zní slabě, i když "hučí".
 * Navíc výrazný vrchol kolem 2–3 kHz (ostré) a 8 kHz (sykavky).
 * Preset dorovná propad 100–250 Hz, sub-basy skoro nechá a zkrotí 2 kHz a 8 kHz.
 * Doporučení: Ultra Bass v Nothing X vypnout nebo na 1, jinak se basa zdvojí.
 */
val HEADPHONE_PRESETS = listOf(
    Preset(
        "CMF Buds 2 Plus",
        listOf(1f, 1f, 3f, 1.5f, 0.5f, 0f, -2.5f, 0.5f, -2f, 0f),
        builtIn = true,
        matchDevice = "CMF Buds 2 Plus",
    ),
    Preset(
        "CMF Buds 2 Plus Bass",
        listOf(3f, 4f, 5.5f, 3f, 0.5f, 0f, -2f, 0.5f, -1.5f, 0f),
        builtIn = true,
    ),
)

val BUILT_IN_PRESETS = GENERAL_PRESETS + HEADPHONE_PRESETS

private fun normDevice(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

/** Preset určený pro tahle sluchátka (nejdelší shoda jména vyhrává), nebo null. */
fun headphonePresetFor(deviceName: String): Preset? {
    val n = normDevice(deviceName)
    return HEADPHONE_PRESETS
        .filter { it.matchDevice != null && n.contains(normDevice(it.matchDevice)) }
        .maxByOrNull { it.matchDevice!!.length }
}

enum class EffectId(
    val title: String,
    val desc: String,
    val param: String,
    val min: Float,
    val max: Float,
    val step: Float,
    val percent: Boolean,
) {
    BASS("Bass Boost", "Low-end punch", "Strength", 0f, 100f, 1f, true),
    LOUDNESS("Loudness", "Lifts quiet passages", "Gain", 0f, 6f, 0.5f, false),
    LIMITER("Limiter", "Prevents distortion", "Ceiling", -6f, 0f, 0.1f, false),
    VIRTUALIZER("Virtualizer", "Wider stereo for headphones", "Width", 0f, 100f, 1f, true),
}

data class EffectState(val enabled: Boolean, val value: Float)

enum class ProcessingMode { MUSIC_APPS, GLOBAL }

/** Preset, který se sám načte, když se připojí tohle zařízení. */
data class DeviceAssignment(val deviceKey: String, val deviceName: String, val preset: String)

val DEFAULT_EFFECTS: Map<EffectId, EffectState> = mapOf(
    EffectId.BASS to EffectState(false, 50f),
    EffectId.LOUDNESS to EffectState(false, 3f),
    EffectId.LIMITER to EffectState(true, -1f),
    EffectId.VIRTUALIZER to EffectState(false, 35f),
)

data class BoostrState(
    val enabled: Boolean = true,
    val boostDb: Float = 3f,
    val preampDb: Float = 0f,
    val bands: List<Float> = BUILT_IN_PRESETS[0].bands,
    /** null = EQ byl upraven ručně ("Custom") */
    val activePreset: String? = "Flat",
    val customPresets: List<Preset> = emptyList(),
    val effects: Map<EffectId, EffectState> = DEFAULT_EFFECTS,
    val mode: ProcessingMode = ProcessingMode.MUSIC_APPS,
    val accent: Long = 0xFFA56BFF,
    val assignments: List<DeviceAssignment> = emptyList(),
    val onboardingDone: Boolean = false,
) {
    val allPresets: List<Preset> get() = BUILT_IN_PRESETS + customPresets
    val presetLabel: String get() = activePreset ?: "Custom"
    fun assignmentFor(deviceKey: String?): DeviceAssignment? = assignments.firstOrNull { it.deviceKey == deviceKey }

    /** Preset, který se má na zařízení sám načíst: ruční přiřazení má přednost, pak preset na tahle sluchátka. */
    fun autoPresetFor(deviceKey: String, deviceName: String): String? =
        assignmentFor(deviceKey)?.preset ?: headphonePresetFor(deviceName)?.name
}

/**
 * Jediný zdroj pravdy pro celou appku. UI, service i dlaždice čtou [state].
 * Ukládání řeší [Persistence] – stačí na začátku zavolat [init].
 */
object BoostrStore {
    private val _state = MutableStateFlow(BoostrState())
    val state: StateFlow<BoostrState> = _state.asStateFlow()

    private var persistence: Persistence? = null

    /** Načte uložený stav. Bezpečné volat víckrát (Activity, Service, dlaždice). */
    fun init(context: android.content.Context) {
        if (persistence != null) return
        val p = Persistence(context.applicationContext)
        persistence = p
        p.load()?.let { _state.value = it }
    }

    fun persistNow() {
        persistence?.save(_state.value)
    }

    fun setEnabled(on: Boolean) = _state.update { it.copy(enabled = on) }
    fun toggle() = _state.update { it.copy(enabled = !it.enabled) }

    fun setBoost(db: Float) = _state.update { it.copy(boostDb = db.coerceIn(0f, MAX_BOOST_DB)) }
    fun setPreamp(db: Float) = _state.update { it.copy(preampDb = db.coerceIn(-12f, 6f)) }

    fun setBand(index: Int, db: Float) = _state.update { s ->
        if (index !in s.bands.indices) s
        else s.copy(
            bands = s.bands.toMutableList().also { it[index] = db.coerceIn(-12f, 12f) },
            activePreset = null,
        )
    }

    fun resetEq() = _state.update {
        it.copy(bands = List(EQ_FREQS.size) { 0f }, preampDb = 0f, activePreset = "Flat")
    }

    fun applyPreset(p: Preset) = _state.update { it.copy(bands = p.bands, activePreset = p.name) }

    fun applyPresetByName(name: String) {
        _state.value.allPresets.firstOrNull { it.name == name }?.let { applyPreset(it) }
    }

    fun nextPreset() = _state.update { s ->
        val all = s.allPresets
        val i = all.indexOfFirst { it.name == s.activePreset }
        val next = all[(i + 1) % all.size]
        s.copy(bands = next.bands, activePreset = next.name)
    }

    /** @return false když je jméno prázdné nebo patří vestavěnému presetu */
    fun saveCurrentAsPreset(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || BUILT_IN_PRESETS.any { it.name.equals(clean, ignoreCase = true) }) return false
        _state.update { s ->
            s.copy(
                customPresets = s.customPresets.filterNot { it.name == clean } + Preset(clean, s.bands),
                activePreset = clean,
            )
        }
        return true
    }

    fun renamePreset(p: Preset, newName: String): Boolean {
        val clean = newName.trim()
        val s0 = _state.value
        if (p.builtIn || clean.isEmpty()) return false
        if (clean != p.name && s0.allPresets.any { it.name.equals(clean, ignoreCase = true) }) return false
        _state.update { s ->
            s.copy(
                customPresets = s.customPresets.map { if (it.name == p.name) it.copy(name = clean) else it },
                activePreset = if (s.activePreset == p.name) clean else s.activePreset,
                assignments = s.assignments.map { if (it.preset == p.name) it.copy(preset = clean) else it },
            )
        }
        return true
    }

    fun duplicatePreset(p: Preset) = _state.update { s ->
        s.copy(customPresets = s.customPresets + Preset(uniqueName(s, "${p.name} copy"), p.bands))
    }

    fun deletePreset(p: Preset) = _state.update { s ->
        if (p.builtIn) s
        else s.copy(
            customPresets = s.customPresets.filterNot { it.name == p.name },
            activePreset = if (s.activePreset == p.name) null else s.activePreset,
            assignments = s.assignments.filterNot { it.preset == p.name },
        )
    }

    fun assignPresetToDevice(preset: Preset, deviceKey: String, deviceName: String) = _state.update { s ->
        s.copy(assignments = s.assignments.filterNot { it.deviceKey == deviceKey } + DeviceAssignment(deviceKey, deviceName, preset.name))
    }

    fun removeAssignment(deviceKey: String) = _state.update { s ->
        s.copy(assignments = s.assignments.filterNot { it.deviceKey == deviceKey })
    }

    fun setEffectEnabled(id: EffectId, on: Boolean) = _state.update {
        it.copy(effects = it.effects + (id to it.effects.getValue(id).copy(enabled = on)))
    }

    fun setEffectValue(id: EffectId, value: Float) = _state.update {
        it.copy(effects = it.effects + (id to it.effects.getValue(id).copy(value = value.coerceIn(id.min, id.max))))
    }

    fun setMode(mode: ProcessingMode) = _state.update { it.copy(mode = mode) }
    fun setAccent(argb: Long) = _state.update { it.copy(accent = argb) }
    fun setOnboardingDone(done: Boolean) = _state.update { it.copy(onboardingDone = done) }

    private fun uniqueName(s: BoostrState, base: String): String {
        var name = base
        var k = 2
        while (s.allPresets.any { it.name == name }) name = "$base ${k++}"
        return name
    }
}

// ---------- formátování ----------

/** "+6.0", "-1.5", "0.0" */
fun fmtDb(v: Float, decimals: Int = 1): String {
    val txt = String.format(Locale.US, "%.${decimals}f", v)
    return if (v > 0f) "+$txt" else txt
}

/** Popisek nad posuvníkem pásma: "+4", "-1.5", "0" */
fun fmtBand(v: Float): String = when {
    v == 0f -> "0"
    v % 1f == 0f -> (if (v > 0) "+" else "") + v.roundToInt()
    else -> fmtDb(v)
}

fun fmtEffect(id: EffectId, v: Float): String =
    if (id.percent) "${v.roundToInt()}%" else "${fmtDb(v)} dB"
