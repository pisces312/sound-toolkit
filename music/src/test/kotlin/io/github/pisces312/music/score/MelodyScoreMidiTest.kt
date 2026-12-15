// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 pisces312

package io.github.pisces312.music.score

import java.io.ByteArrayInputStream
import javax.sound.midi.MetaMessage
import javax.sound.midi.MidiEvent
import javax.sound.midi.MidiSystem
import javax.sound.midi.Sequence
import javax.sound.midi.ShortMessage
import javax.sound.midi.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MelodyScoreMidiTest {
    @Test
    fun `piano export writes conductor metadata, independent voice ties, split staves and pedals`() {
        val bytes = writeMelodyScoreMidi(
            "Piano & Test",
            MelodyScore(
                measures = listOf(
                    MelodyMeasure(
                        number = 1, startMs = 0, endMs = 2_000, ticks = 48, tempo = 120.0,
                        events = listOf(
                            MelodyEvent(0, 24, 60, 0, 1_000, true, false, "half", 0, false, voice = 1),
                            MelodyEvent(0, 48, 64, 0, 2_000, false, false, "half", 0, false, voice = 2),
                            MelodyEvent(12, 12, 60, 500, 1_000, false, false, "quarter", 0, false, voice = 2),
                        ),
                        harmonies = emptyList(), implicit = false,
                        tempoChanges = listOf(MelodyTempo(24, 90.0)),
                        bassEvents = listOf(MelodyEvent(0, 48, 48, 0, 2_000, false, false, "half", 0, false)),
                    ),
                    MelodyMeasure(
                        number = 2, startMs = 2_000, endMs = 4_000, ticks = 48, tempo = 90.0,
                        events = listOf(
                            MelodyEvent(0, 24, 60, 1_000, 2_000, false, true, "half", 0, false, voice = 1),
                        ),
                        harmonies = emptyList(), implicit = false, tempoChanges = emptyList(),
                    ),
                ),
                beatsPerBar = 4, key = ChordKey(1, false), clef = MelodyClef.TREBLE,
                originalAudio = true, piano = true,
                pedals = listOf(ScorePedal(0, 48, 64)),
            ),
        )
        assertEquals(0, bytes[8].toInt())
        assertEquals(1, bytes[9].toInt())
        val sequence = MidiSystem.getSequence(ByteArrayInputStream(bytes))
        assertEquals(Sequence.PPQ, sequence.divisionType)
        assertEquals(480, sequence.resolution)
        assertEquals(3, sequence.tracks.size)

        val conductor = sequence.tracks[0]
        assertEquals("Piano & Test", String(metaPayloads(conductor, 0x03).single()))
        assertEquals(listOf("4,2,24,8"), metaPayloads(conductor, 0x58).map { it.csv() })
        assertEquals(listOf("-5,0"), metaPayloads(conductor, 0x59).map { it.joinToString(",") { b -> "${b.toInt()}" } })
        assertEquals(listOf(0L to 500_000, 480L to 666_667, 960L to 666_667), metaEvents(conductor, 0x51).map { event ->
            val d = event.message.message
            event.tick to (((d[3].toInt() and 0xFF) shl 16) or ((d[4].toInt() and 0xFF) shl 8) or (d[5].toInt() and 0xFF))
        })

        val rightHand = sequence.tracks[1]
        assertEquals(listOf(0L to 60, 0L to 64, 240L to 60), shortMessages(rightHand, ShortMessage.NOTE_ON))
        assertEquals(listOf(480L to 60, 960L to 64, 1_440L to 60), shortMessages(rightHand, ShortMessage.NOTE_OFF))
        assertEquals(listOf(0L to 127, 960L to 0), controllerValues(rightHand))

        val leftHand = sequence.tracks[2]
        assertEquals(listOf(0L to 48), shortMessages(leftHand, ShortMessage.NOTE_ON))
        assertEquals(listOf(960L to 48), shortMessages(leftHand, ShortMessage.NOTE_OFF))
        assertEquals(listOf(0L to 127, 960L to 0), controllerValues(leftHand))
    }

    @Test
    fun `melody export writes compound meter minor key and optional transposed accompaniment`() {
        val score = MelodyScore(
            measures = listOf(
                MelodyMeasure(
                    number = 1, startMs = 0, endMs = 1_500, ticks = 72, tempo = 100.0,
                    events = listOf(MelodyEvent(0, 72, 69, 0, 1_500, false, false, "whole", 0, false)),
                    harmonies = listOf(MelodyHarmony(0, ChordSymbol(9, ChordQuality.MINOR))),
                    implicit = false, tempoChanges = emptyList(),
                ),
            ),
            beatsPerBar = 3, key = ChordKey(9, true), clef = MelodyClef.TREBLE, compound = true,
        )
        val plain = MidiSystem.getSequence(ByteArrayInputStream(writeMelodyScoreMidi("Song", score)))
        assertEquals(2, plain.tracks.size)
        assertEquals(listOf("6,3,36,8"), metaPayloads(plain.tracks[0], 0x58).map { it.csv() })
        assertEquals(listOf("0,1"), metaPayloads(plain.tracks[0], 0x59).map { it.csv() })

        val ensemble = MidiSystem.getSequence(ByteArrayInputStream(writeMelodyScoreMidi(
            "Song", score, includeAccompaniment = true, pattern = AccompanimentPattern.BLOCK, transpose = 2,
        )))
        assertEquals(3, ensemble.tracks.size)
        assertEquals(listOf(0L to 71), shortMessages(ensemble.tracks[1], ShortMessage.NOTE_ON))
        assertEquals(listOf(0L to 47, 0L to 59, 0L to 62, 0L to 66),
            shortMessages(ensemble.tracks[2], ShortMessage.NOTE_ON))
        assertEquals(listOf(1_440L to 47, 1_440L to 59, 1_440L to 62, 1_440L to 66),
            shortMessages(ensemble.tracks[2], ShortMessage.NOTE_OFF))
    }

    @Test
    fun `original audio ignores accompaniment and clamps out-of-range releases`() {
        val score = MelodyScore(
            measures = listOf(
                MelodyMeasure(
                    number = 1, startMs = 0, endMs = 1_000, ticks = 48, tempo = 120.0,
                    events = listOf(MelodyEvent(24, 48, 67, 500, 1_500, false, false, "half", 0, false)),
                    harmonies = listOf(MelodyHarmony(0, ChordSymbol(0))),
                    implicit = false, tempoChanges = emptyList(),
                    bassEvents = listOf(MelodyEvent(0, 24, 43, 0, 500, false, false, "quarter", 0, false)),
                ),
            ),
            beatsPerBar = 4, key = null, clef = MelodyClef.TREBLE, originalAudio = true,
        )
        val sequence = MidiSystem.getSequence(ByteArrayInputStream(writeMelodyScoreMidi(
            "Original", score, includeAccompaniment = true,
        )))
        assertEquals(3, sequence.tracks.size)
        assertTrue(metaPayloads(sequence.tracks[0], 0x59).isEmpty())
        assertEquals(listOf(480L to 67), shortMessages(sequence.tracks[1], ShortMessage.NOTE_ON))
        assertEquals(listOf(960L to 67), shortMessages(sequence.tracks[1], ShortMessage.NOTE_OFF))
        assertEquals(listOf(480L to 43), shortMessages(sequence.tracks[2], ShortMessage.NOTE_OFF))
    }

    private fun metaEvents(track: Track, type: Int): List<MidiEvent> =
        (0 until track.size()).map { track[it] }.filter { (it.message as? MetaMessage)?.type == type }

    private fun metaPayloads(track: Track, type: Int): List<ByteArray> =
        metaEvents(track, type).map { (it.message as MetaMessage).data }

    private fun ByteArray.csv(): String = joinToString(",") { "${it.toInt() and 0xFF}" }

    private fun shortMessages(track: Track, command: Int): List<Pair<Long, Int>> =
        (0 until track.size()).map { track[it] }.mapNotNull { event ->
            val message = event.message as? ShortMessage
            if (message?.command == command) event.tick to message.data1 else null
        }

    private fun controllerValues(track: Track): List<Pair<Long, Int>> =
        (0 until track.size()).map { track[it] }.mapNotNull { event ->
            val message = event.message as? ShortMessage
            if (message?.command == ShortMessage.CONTROL_CHANGE) {
                assertEquals(64, message.data1)
                event.tick to message.data2
            } else null
        }
}
