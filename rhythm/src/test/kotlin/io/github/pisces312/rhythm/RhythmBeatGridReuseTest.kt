/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 pisces312
 */
package io.github.pisces312.rhythm

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class RhythmBeatGridReuseTest {
    @Test
    fun cachedGridPreservesMasterAndSkipsTimingStages() {
        val sampleRate = 44_100
        val pcm = RhythmTestAudio.drumLoop(12.0, sampleRate)
        val params = RhythmAnalysisParams(bpmOverride = 120.0, extraOffsetMs = 18)
        val cold = RhythmChartGenerator.analyze(pcm, sampleRate, 12_000, params)
        val progress = mutableListOf<Double>()
        val warm = RhythmChartGenerator.analyze(
            pcm, sampleRate, 12_000, params, cold.beatGrid,
            onProgress = { progress += it.toDouble() },
        )
        assertEquals(cold.beatGrid, warm.beatGrid)
        assertEquals(RhythmChartGenerator.renderMaster(cold), RhythmChartGenerator.renderMaster(warm))
        assertArrayEquals(cold.onsetTimesMs, warm.onsetTimesMs, 0.0)
        assertArrayEquals(cold.onsetRms, warm.onsetRms, 0f)
        assertEquals(false, progress.any { it in 0.929..0.961 })
    }
}
