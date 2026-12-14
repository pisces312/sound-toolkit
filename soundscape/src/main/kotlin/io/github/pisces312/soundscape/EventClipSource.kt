/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 pisces312
 * (design/piscesplayer docs/soundscape-pack-download-plan.md §2).
 */
package io.github.pisces312.soundscape

import java.util.Arrays
import kotlin.math.pow
import kotlin.random.Random

/**
 * A [TrackSource] that plays short event clips at random intervals: distant
 * thunder, birds, loons — sparse sounds that would feel mechanical as a fixed
 * loop. After an initial delay, a clip starts every [baseIntervalSec]
 * ± [jitterFraction] seconds, picked at random (never the same clip twice in
 * a row when the pool has more than one), with a small per-event gain jitter
 * so repetitions stay unnoticeable.
 *
 * Up to [maxVoices] clips may overlap (thunder rumble can outlast the
 * interval); an event that comes due while every voice is busy fires as soon
 * as one frees.
 *
 * Pure Kotlin; [generate] runs on the audio thread only, [setTargetGain] may
 * be called from anywhere. Clips are interleaved stereo PCM at [sampleRate].
 * The [random] source is injectable for deterministic tests.
 */
class EventClipSource(
    private val clips: List<FloatArray>,
    private val sampleRate: Int,
    private val baseIntervalSec: Double,
    private val jitterFraction: Float = DEFAULT_JITTER_FRACTION,
    private val gainJitterDb: Float = DEFAULT_GAIN_JITTER_DB,
    private val maxVoices: Int = DEFAULT_MAX_VOICES,
    private val random: Random = Random,
) : GainControlledTrackSource {

    init {
        require(clips.isNotEmpty()) { "EventClipSource needs at least one clip" }
        require(clips.all { it.size >= 2 && it.size % 2 == 0 }) {
            "Clips must be non-empty interleaved stereo"
        }
        require(baseIntervalSec > 0.0) { "baseIntervalSec must be positive" }
        require(jitterFraction in 0f..1f) { "jitterFraction must be within 0..1" }
        require(maxVoices >= 1) { "maxVoices must be at least 1" }
    }

    private class Voice {
        var clip: FloatArray = FloatArray(0)
        var gain: Float = 1f
        var framePos: Long = 0L
        var active: Boolean = false
    }

    private val voices = Array(maxVoices) { Voice() }

    private var gain = 0f

    @Volatile private var targetGain = 0f

    private var clock = 0L
    private var nextEventFrame = initialDelayFrames()
    private var lastClipIndex = -1

    override fun setTargetGain(value: Float) {
        targetGain = value.coerceIn(0f, 1f)
    }

    override fun generate(out: FloatArray, frames: Int) {
        Arrays.fill(out, 0, frames * 2, 0f)
        var g = gain
        for (n in 0 until frames) {
            g += (targetGain - g) * GAIN_SMOOTHING
            if (clock >= nextEventFrame) {
                tryStartEvent()
            }
            var left = 0f
            var right = 0f
            for (voice in voices) {
                if (!voice.active) continue
                val pos = (voice.framePos * 2).toInt()
                if (pos >= voice.clip.size) {
                    voice.active = false
                    continue
                }
                left += voice.clip[pos] * voice.gain
                right += voice.clip[pos + 1] * voice.gain
                voice.framePos++
            }
            out[n * 2] = left * g
            out[n * 2 + 1] = right * g
            clock++
        }
        gain = g
    }

    /** Starts a clip when a voice is free; the event stays due while all voices are busy. */
    private fun tryStartEvent() {
        val voice = voices.firstOrNull { !it.active } ?: return
        val index = pickClipIndex()
        voice.clip = clips[index]
        voice.gain = eventGain()
        voice.framePos = 0L
        voice.active = true
        lastClipIndex = index
        nextEventFrame = clock + intervalFrames()
    }

    private fun pickClipIndex(): Int {
        if (clips.size == 1) return 0
        var index = random.nextInt(clips.size)
        if (index == lastClipIndex) index = (index + 1) % clips.size
        return index
    }

    private fun eventGain(): Float {
        val db = (random.nextFloat() * 2f - 1f) * gainJitterDb
        return 10.0.pow(db / 20.0).toFloat()
    }

    private fun intervalFrames(): Long {
        val scale = 1.0 + (random.nextDouble() * 2.0 - 1.0) * jitterFraction
        return (baseIntervalSec * scale * sampleRate).toLong().coerceAtLeast(1L)
    }

    private fun initialDelayFrames(): Long {
        val scale = 0.5 + random.nextDouble()
        return (baseIntervalSec * scale * sampleRate).toLong().coerceAtLeast(1L)
    }

    companion object {
        /** Per-frame track gain smoothing; matches [SoundscapeMixer.MASTER_SMOOTHING]. */
        const val GAIN_SMOOTHING = 0.0005f

        const val DEFAULT_JITTER_FRACTION = 0.3f
        const val DEFAULT_GAIN_JITTER_DB = 3f
        const val DEFAULT_MAX_VOICES = 2
    }
}
