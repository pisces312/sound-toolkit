// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (c) pisces312

package io.github.pisces312.inference.score

import io.github.pisces312.inference.game.GameNote
import org.junit.Assert.assertEquals
import org.junit.Test

class OriginalPitchDecoderTest {
    @Test
    fun repeatedStrongOnsetsSplitSustainedSamePitch() {
        val decoder = OriginalPitchDecoder(durationSeconds = 1.0)
        val notes = FloatArray(88).also { it[46] = 0.9f }
        val onsets = FloatArray(88)
        repeat(48) { frame ->
            onsets[46] = if (frame in 0..2 || frame in 24..26) 0.95f else 0f
            decoder.accept(notes, onsets, 0)
        }
        val split = 24 * 256.0 / 22_050
        assertEquals(listOf(GameNote(0.0, split, 67), GameNote(split, split * 2, 67)), decoder.finish())
    }

    @Test
    fun noteDecoderKeepsSimultaneousNotesAcrossWindowsAndFlushesTail() {
        val decoder = OriginalPitchDecoder(durationSeconds = 3.0)
        val note = FloatArray(88)
        val onset = FloatArray(88)
        repeat(150) { index ->
            note[27] = if (index in 130..149) 0.8f else 0f
            note[46] = if (index in 130..145) 0.9f else 0f
            note[50] = 0.9f
            onset[27] = if (index == 130) 0.9f else 0f
            onset[46] = onset[27]
            decoder.accept(note, onset, 0)
        }
        val notes = decoder.finish()
        fun seconds(frame: Int) = frame * 256.0 / 22050
        assertEquals(listOf(GameNote(seconds(130), seconds(150), 48), GameNote(seconds(130), seconds(146), 67)), notes)
    }
}
