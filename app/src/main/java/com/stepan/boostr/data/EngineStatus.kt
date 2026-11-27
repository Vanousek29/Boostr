package com.stepan.boostr.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Aktuální výstup zvuku (sluchátka, reproduktor…). [key] slouží pro auto-switch presetů. */
data class OutputDevice(val key: String, val name: String, val kind: String, val isHeadphones: Boolean)

val PHONE_SPEAKER = OutputDevice(key = "speaker", name = "Phone speaker", kind = "Built-in", isHeadphones = false)

/**
 * Co právě dělá audio engine – na které appky je navěšený, chyba a aktuální výstup.
 * Zapisuje service (AudioEngine + hlídání zařízení), čte UI, notifikace a dlaždice.
 */
data class EngineStatus(
    /** Lidská jména appek, na které jsou efekty navěšené (např. "Spotify", "All audio"). */
    val attachedTo: List<String> = emptyList(),
    val error: String? = null,
    val device: OutputDevice = PHONE_SPEAKER,
)

object EngineStatusStore {
    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    fun update(transform: (EngineStatus) -> EngineStatus) = _status.update(transform)
}

/** Krátký text o stavu engine pro UI a notifikaci. */
fun engineSummary(state: BoostrState, status: EngineStatus): String = when {
    status.error != null -> status.error
    status.attachedTo.isEmpty() -> "Waiting for music · start playback in Spotify"
    else -> "Active on ${status.attachedTo.joinToString(", ")}"
}
