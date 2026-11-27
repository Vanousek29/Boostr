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

data class Preset(val name: String, val bands: List<Float>, val builtIn: Boolean = false)

val BUILT_IN_PRESETS = listOf(
    Preset("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), builtIn = true),
    Preset("Bass", listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f), builtIn = true),
    Preset("Loud", listOf(5f, 4f, 2f, 0f, -1f, 0f, 1f, 3f, 4f, 4f), builtIn = true),
    Preset("Vocal", listOf(-2f, -2f, -1f, 1f, 3f, 4f, 3f, 2f, 0f, -1f), builtIn = true),
)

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
    LOUDNESS("Loudness", "Lifts quiet passages", "Gain", 0f, 10f, 0.5f, false),
    LIMITER("Limiter", "Prevents distortion", "Ceiling", -6f, 0f, 0.1f, false),
    VIRTUALIZER("Virtualizer", "Wider stereo for headphones", "Width", 0f, 100f, 1f, true),
}

data class EffectState(val enabled: Boolean, val value: Float)

enum class ProcessingMode { MUSIC_APPS, GLOBAL }
enum class ThemeMode { DARK, LIGHT, SYSTEM }

data class BoostrState(
    val enabled: Boolean = true,
    val boostDb: Float = 6f,
    val preampDb: Float = 0f,
    val bands: List<Float> = BUILT_IN_PRESETS[1].bands,
    /** null = EQ was edited by hand ("Custom") */
    val activePreset: String? = "Bass",
    val customPresets: List<Preset> = emptyList(),
    val effects: Map<EffectId, EffectState> = mapOf(
        EffectId.BASS to EffectState(true, 60f),
        EffectId.LOUDNESS to EffectState(true, 4f),
        EffectId.LIMITER to EffectState(true, -1f),
        EffectId.VIRTUALIZER to EffectState(false, 35f),
    ),
    val mode: ProcessingMode = ProcessingMode.MUSIC_APPS,
    val theme: ThemeMode = ThemeMode.DARK,
    val accent: Long = 0xFFA56BFF,
    val showNotification: Boolean = true,
) {
    val allPresets: List<Preset> get() = BUILT_IN_PRESETS + customPresets
    val presetLabel: String get() = activePreset ?: "Custom"
}

/**
 * Jediný zdroj pravdy pro celou appku. UI i service čtou [state].
 * V kroku 3 sem přidáme ukládání (DataStore), v kroku 2 ho bude poslouchat audio engine.
 */
object BoostrStore {
    private val _state = MutableStateFlow(BoostrState())
    val state: StateFlow<BoostrState> = _state.asStateFlow()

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
        )
    }

    fun setEffectEnabled(id: EffectId, on: Boolean) = _state.update {
        it.copy(effects = it.effects + (id to it.effects.getValue(id).copy(enabled = on)))
    }

    fun setEffectValue(id: EffectId, value: Float) = _state.update {
        it.copy(effects = it.effects + (id to it.effects.getValue(id).copy(value = value.coerceIn(id.min, id.max))))
    }

    fun setMode(mode: ProcessingMode) = _state.update { it.copy(mode = mode) }
    fun setTheme(theme: ThemeMode) = _state.update { it.copy(theme = theme) }
    fun setAccent(argb: Long) = _state.update { it.copy(accent = argb) }
    fun setShowNotification(on: Boolean) = _state.update { it.copy(showNotification = on) }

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
