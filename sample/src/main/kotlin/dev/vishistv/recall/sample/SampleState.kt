package dev.vishistv.recall.sample

import dev.vishistv.recall.Hit
import dev.vishistv.recall.IndexStats
import dev.vishistv.recall.SearchMode

sealed interface SampleState {

    /** Downloading the model, loading it, or indexing. [fraction] is null while the length is unknown. */
    data class Preparing(val step: String, val fraction: Float?) : SampleState

    data class Failed(val message: String) : SampleState

    data class Ready(
        val notes: List<Note>,
        val query: String,
        val mode: SearchMode,
        val topic: Topic?,
        val hits: List<NoteHit>,
        val latencyMs: Long,
        val stats: IndexStats,
    ) : SampleState
}

data class NoteHit(val note: Note, val hit: Hit)

/** The editor target: an existing note, or null for a new one. */
data class Draft(val note: Note?)
