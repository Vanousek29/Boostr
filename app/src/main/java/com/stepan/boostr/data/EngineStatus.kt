package com.stepan.boostr.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Co právě dělá audio engine – na které appky je navěšený a jestli nenastala chyba.
 * Zapisuje do toho AudioEngine (v service), čte UI a notifikace.
 */
data class EngineStatus(
    /** Lidská jména appek, na které jsou efekty navěšené (např. "Spotify", "All audio"). */
    val attachedTo: List<String> = emptyList(),
    val error: String? = null,
)

object EngineStatusStore {
    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    fun set(status: EngineStatus) {
        _status.value = status
    }
}

/** Krátký text o stavu engine pro UI a notifikaci. */
fun engineSummary(state: BoostrState, status: EngineStatus): String = when {
    status.error != null -> status.error
    status.attachedTo.isEmpty() && state.mode == ProcessingMode.GLOBAL -> "Global mode not supported on this phone"
    status.attachedTo.isEmpty() -> "Waiting for music · start playback in Spotify"
    else -> "Active on ${status.attachedTo.joinToString(", ")}"
}
