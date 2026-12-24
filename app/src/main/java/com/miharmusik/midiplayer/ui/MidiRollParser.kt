package com.miharmusik.midiplayer.ui

import java.io.File

object MidiRollParser {
    data class RollNote(
        val pitch: Int = 60,
        val startMs: Long = 0L,
        val durationMs: Long = 200L
    )

    data class ParsedRoll(
        val notes: List<RollNote> = emptyList(),
        val durationMs: Long = 0L
    )

    fun parse(file: File, bpm: Double): ParsedRoll {
        val approxMs = ((file.length().coerceAtLeast(0L)) / 16L).coerceAtMost(600_000L)
        return ParsedRoll(notes = emptyList(), durationMs = approxMs)
    }
}
