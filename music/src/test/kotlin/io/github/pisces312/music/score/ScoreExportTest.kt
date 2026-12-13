// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 pisces312

package io.github.pisces312.music.score

import io.github.pisces312.music.midi.MidiFingerprint
import java.io.StringWriter
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreExportTest {
    @Test
    fun `MIDI and MusicXML match the PiscesPlayer exports`() {
        val score = exampleScore()
        val xml = StringWriter().also { writeMelodyMusicXml("MIDI & MusicXML", score, it) }
        val original = writeScoreMidi(score, ScoreAudition.ORIGINAL)
        val ensemble = writeScoreMidi(
            score.copy(originalAudio = false, piano = false),
            ScoreAudition.ENSEMBLE,
            pattern = AccompanimentPattern.ARPEGGIO,
            transpose = 2,
            startPositionMs = 250,
        )

        // Hashes generated with the original writers at PiscesPlayer commit 75df9e5aa.
        assertEquals("8872430f83a7f4220c852d78752bcf70f8f0cf1400db4a62b420b396e846cda6", xml.toString().toByteArray().sha256())
        assertEquals("d623a4c5c7040ddb88addff88e6bf2e77353dcb54b798bc1069db80ef2a04e9a", original.bytes.sha256())
        assertEquals("815fc165221cc16b7c08622d05bb396080d5ce393657082009366b6efffee1e5", ensemble.bytes.sha256())
        assertEquals(listOf(0L, 980L), original.measurePositionsMs)
        assertEquals(1_460L, original.durationMs)
        assertEquals(listOf(0L, 725L), ensemble.measurePositionsMs)
        assertEquals(1_205L, ensemble.durationMs)
        val analysis = MidiFingerprint.analyze(ensemble.bytes)
        assertEquals("a1057655a9a5f44cd5e19cc9c328ff29ecf6d76cc37b5ddeb5b3636276228d6e", analysis?.musicHash)
        assertEquals(1_205L, analysis?.durationMs)
    }

    private fun ByteArray.sha256() = MessageDigest.getInstance("SHA-256").digest(this).toHexString()

    private fun exampleScore() = MelodyScore(
        measures = listOf(
            MelodyMeasure(
                number = 1,
                startMs = 0,
                endMs = 960,
                ticks = 48,
                tempo = 120.0,
                events = listOf(MelodyEvent(0, 48, 61, 0, 1_440, true, false, "half", 0, false)),
                harmonies = listOf(MelodyHarmony(0, ChordSymbol(1, bass = 5))),
                implicit = true,
                tempoChanges = listOf(MelodyTempo(24, 125.0)),
                bassEvents = listOf(MelodyEvent(0, 48, 41, 0, 960, false, false, "half", 0, false, velocity = 73)),
                upperClef = MelodyClef.TREBLE,
            ),
            MelodyMeasure(
                number = 2,
                startMs = 960,
                endMs = 1_440,
                ticks = 24,
                tempo = 125.0,
                events = listOf(MelodyEvent(0, 24, 61, 0, 1_440, false, true, "quarter", 0, false)),
                harmonies = listOf(MelodyHarmony(0, ChordSymbol.NoChord)),
                implicit = false,
                tempoChanges = emptyList(),
                upperClef = MelodyClef.TREBLE,
            ),
        ),
        beatsPerBar = 2,
        key = ChordKey(1, false),
        clef = MelodyClef.TREBLE,
        originalAudio = true,
        piano = true,
        pedals = listOf(ScorePedal(12, 60, 64)),
    )
}
