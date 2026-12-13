// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 pisces312

package io.github.pisces312.music.tempo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TapTempoTest {
    @Test
    fun `tap reports the last accepted press and discards accidental taps`() {
        val taps = TapTempo()
        assertNull(taps.tap(1_000_000_000))
        assertEquals(TapTempo.Result(120, 1_500_000_000), taps.tap(1_500_000_000))
        assertNull(taps.tap(1_525_000_000))
        assertEquals(TapTempo.Result(120, 2_000_000_000), taps.tap(2_000_000_000))
    }

    @Test
    fun `tap restarts after rhythm change or explicit reset`() {
        val taps = TapTempo()
        taps.tap(0)
        taps.tap(500_000_000)
        assertNull(taps.tap(1_500_000_000))
        assertEquals(TapTempo.Result(60, 2_500_000_000), taps.tap(2_500_000_000))
        taps.reset()
        assertNull(taps.tap(3_500_000_000))
    }

    @Test
    fun `tempo is clamped to the caller's range`() {
        val taps = TapTempo(60..180)
        assertNull(taps.tap(0))
        assertEquals(TapTempo.Result(180, 200_000_000), taps.tap(200_000_000))
        taps.reset()
        assertNull(taps.tap(0))
        assertEquals(TapTempo.Result(60, 1_500_000_000), taps.tap(1_500_000_000))
    }
}
