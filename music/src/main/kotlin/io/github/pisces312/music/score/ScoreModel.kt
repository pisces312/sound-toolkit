// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 pisces312

package io.github.pisces312.music.score

const val MELODY_TICKS_PER_BEAT = 24

data class MelodyScore(
    val measures: List<MelodyMeasure>,
    val beatsPerBar: Int,
    val key: ChordKey?,
    val clef: MelodyClef,
    val originalAudio: Boolean = false,
    val piano: Boolean = false,
    val pedals: List<ScorePedal> = emptyList(),
    val compound: Boolean = false,
) {
    fun auditions(): List<ScoreAudition> {
        val hasNotes = measures.any { measure ->
            measure.events.any { it.pitch != null } || measure.bassEvents.any { it.pitch != null }
        }
        if (originalAudio) return if (hasNotes) listOf(ScoreAudition.ORIGINAL) else emptyList()
        val hasChords = measures.any { measure -> measure.harmonies.any { it.symbol != ChordSymbol.NoChord } }
        return buildList {
            if (hasNotes) add(ScoreAudition.MELODY)
            if (hasChords) add(ScoreAudition.ACCOMPANIMENT)
            if (hasNotes && hasChords) add(ScoreAudition.ENSEMBLE)
        }
    }
}

enum class MelodyClef(val sign: Char, val line: Int, val staffBottom: Int) {
    TREBLE('G', 2, 4 * 7 + 2),
    BASS('F', 4, 2 * 7 + 4),
}

enum class MelodyBeam(val xml: String) {
    BEGIN("begin"), CONTINUE("continue"), END("end"),
    FORWARD_HOOK("forward hook"), BACKWARD_HOOK("backward hook"),
}

data class MelodyMeasure(
    val number: Int,
    val startMs: Long,
    val endMs: Long,
    val ticks: Int,
    val tempo: Double,
    val events: List<MelodyEvent>,
    val harmonies: List<MelodyHarmony>,
    val implicit: Boolean,
    val tempoChanges: List<MelodyTempo>,
    val bassEvents: List<MelodyEvent> = emptyList(),
    val beatOffsetTicks: Int = 0,
    val upperClef: MelodyClef? = null,
    val lowerClef: MelodyClef = MelodyClef.BASS,
)

data class MelodyEvent(
    val tick: Int,
    val ticks: Int,
    val pitch: Int?,
    val originalStartMs: Long?,
    val originalEndMs: Long?,
    val tieStart: Boolean,
    val tieStop: Boolean,
    val type: String,
    val dots: Int,
    val triplet: Boolean,
    val beams: List<MelodyBeam> = emptyList(),
    val chord: List<MelodyChordTone> = emptyList(),
    val voice: Int = 1,
    val stemDown: Boolean? = null,
    val velocity: Int = 80,
)

data class MelodyChordTone(
    val pitch: Int,
    val originalStartMs: Long,
    val originalEndMs: Long,
    val tieStart: Boolean,
    val tieStop: Boolean,
    val velocity: Int = 80,
)

data class MelodyHarmony(val tick: Int, val symbol: ChordSymbol)
data class MelodyTempo(val tick: Int, val bpm: Double)

data class ScorePedal(val from: Int, val to: Int, val control: Int)
