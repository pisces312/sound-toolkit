/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 pisces312
 * (design/piscesplayer docs/soundscape-pack-download-plan.md §3.6).
 */
package io.github.pisces312.soundscape

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EventClipSourceTest {

    private val sampleRate = 48_000
    private val blockFrames = 1_024

    private fun constantClip(seconds: Double, value: Float): FloatArray {
        val n = (seconds * sampleRate).toInt()
        return FloatArray(n * 2) { value }
    }

    /** Runs [seconds] of audio, returning the max absolute sample per block. */
    private fun runBlocks(
        source: EventClipSource,
        seconds: Double,
        gain: Float = 1f,
    ): List<Float> {
        source.setTargetGain(gain)
        val out = FloatArray(blockFrames * 2)
        val blocks = ((seconds * sampleRate) / blockFrames).toInt()
        val peaks = ArrayList<Float>(blocks)
        repeat(blocks) {
            source.generate(out, blockFrames)
            var peak = 0f
            for (v in out) peak = maxOf(peak, abs(v))
            peaks.add(peak)
        }
        return peaks
    }

    @Test
    fun silentBeforeTheInitialDelay() {
        val source = EventClipSource(
            clips = listOf(constantClip(0.5, 0.5f)),
            sampleRate = sampleRate,
            baseIntervalSec = 2.0,
            random = Random(42),
        )
        // Initial delay is at least 0.5 * interval = 1.0 s; 0.9 s must be silent.
        val peaks = runBlocks(source, 0.9)
        assertTrue("expected silence before the first event", peaks.all { it == 0f })
    }

    @Test
    fun firstEventFiresInsideTheInitialWindow() {
        val source = EventClipSource(
            clips = listOf(constantClip(1.0, 0.5f)),
            sampleRate = sampleRate,
            baseIntervalSec = 2.0,
            random = Random(7),
        )
        // Window: [0.5 * interval, 1.5 * interval] = [1 s, 3 s].
        val peaks = runBlocks(source, 3.5)
        val firstActive = peaks.indexOfFirst { it > 0f }
        assertTrue("no event fired within 3.5 s", firstActive >= 0)
        val firstSecond = firstActive * blockFrames.toDouble() / sampleRate
        assertTrue("event too early at $firstSecond s", firstSecond >= 0.97)
        assertTrue("event too late at $firstSecond s", firstSecond <= 3.01)
    }

    @Test
    fun eventsKeepFiringOverALongRun() {
        val source = EventClipSource(
            clips = listOf(constantClip(0.3, 0.5f)),
            sampleRate = sampleRate,
            baseIntervalSec = 1.0,
            random = Random(11),
        )
        // 30 s at ~1 s intervals (±30%): expect at least 15 bursts; count
        // active windows (a 0.3 s burst lights one or two windows).
        val peaks = runBlocks(source, 30.0)
        val windows = peaks.chunked(peaks.size / 60)
        val activeWindows = windows.count { w -> w.any { it > 0.01f } }
        assertTrue("too few events: $activeWindows active windows", activeWindows >= 15)
    }

    @Test
    fun neverRepeatsTheSameClipBackToBack() {
        val low = constantClip(0.2, 0.05f)
        val high = constantClip(0.2, 0.6f)
        val source = EventClipSource(
            clips = listOf(low, high),
            sampleRate = sampleRate,
            baseIntervalSec = 1.0,
            maxVoices = 1,
            random = Random(5),
        )
        val peaks = runBlocks(source, 20.0)
        // Identify each burst by its peak level: 0.05 * 1.41 < 0.071 vs
        // 0.6 * 0.71 > 0.42 — well separated even with ±3 dB event jitter.
        val order = mutableListOf<Boolean>() // true = high clip
        var inBurst = false
        for (peak in peaks) {
            if (!inBurst && peak > 0.01f) {
                inBurst = true
                order.add(peak > 0.2f)
            } else if (inBurst && peak < 0.005f) {
                inBurst = false
            }
        }
        assertTrue("expected several bursts, got ${order.size}", order.size >= 8)
        for (i in 1 until order.size) {
            assertTrue(
                "same clip twice in a row at burst $i",
                order[i] != order[i - 1],
            )
        }
    }

    @Test
    fun zeroTrackGainSilencesActiveEvents() {
        val source = EventClipSource(
            clips = listOf(constantClip(0.5, 0.5f)),
            sampleRate = sampleRate,
            baseIntervalSec = 1.0,
            random = Random(3),
        )
        val peaks = runBlocks(source, 6.0, gain = 0f)
        assertTrue(peaks.all { it == 0f })
    }

    @Test
    fun singleVoiceNeverOverlapsClips() {
        val source = EventClipSource(
            clips = listOf(constantClip(3.0, 0.4f)),
            sampleRate = sampleRate,
            baseIntervalSec = 1.0,
            maxVoices = 1,
            random = Random(9),
        )
        val peaks = runBlocks(source, 12.0)
        // Two overlapping 0.4 clips could reach 2 * 0.4 * 1.41 > 1.1.
        val maxAllowed = 0.4f * 1.42f + 1e-3f
        assertTrue(
            "overlap detected: ${peaks.max()}",
            peaks.all { it <= maxAllowed },
        )
    }

    @Test
    fun eventGainStaysInsideTheJitterBounds() {
        val source = EventClipSource(
            clips = listOf(constantClip(0.5, 0.5f)),
            sampleRate = sampleRate,
            baseIntervalSec = 1.0,
            maxVoices = 1,
            random = Random(13),
        )
        val peaks = runBlocks(source, 20.0)
        val loudest = peaks.max()
        val quietestActive = peaks.filter { it > 0.01f }.min()
        // ±3 dB on 0.5: [0.354, 0.707]; gain smoothing only undershoots.
        assertTrue("too loud: $loudest", loudest <= 0.707f + 1e-3f)
        assertTrue("too quiet: $quietestActive", quietestActive >= 0.354f - 0.05f)
    }

    @Test
    fun rejectsInvalidConstruction() {
        assertThrows(IllegalArgumentException::class.java) {
            EventClipSource(emptyList(), sampleRate, 1.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EventClipSource(listOf(FloatArray(3)), sampleRate, 1.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EventClipSource(listOf(constantClip(0.1, 0.5f)), sampleRate, 0.0)
        }
    }

    @Test
    fun gainIsClampedToUnitRange() {
        val source = EventClipSource(
            clips = listOf(constantClip(1.0, 0.5f)),
            sampleRate = sampleRate,
            baseIntervalSec = 1.0,
            random = Random(17),
        )
        val peaks = runBlocks(source, 4.0, gain = 5f)
        assertTrue(peaks.max() <= 0.707f + 1e-3f)
    }
}
