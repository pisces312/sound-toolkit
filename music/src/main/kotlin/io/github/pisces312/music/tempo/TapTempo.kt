// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 pisces312

package io.github.pisces312.music.tempo

import kotlin.math.roundToInt

class TapTempo(private val bpmRange: IntRange = 20..300) {
    init {
        require(!bpmRange.isEmpty() && bpmRange.first > 0)
    }

    data class Result(val bpm: Int, val anchorNanos: Long)

    private var lastTapNanos: Long? = null
    private val recentIntervals = ArrayDeque<Long>(HISTORY_SIZE)

    /** Estimates tempo from a tap timestamp on the caller's monotonic clock. */
    fun tap(nowNanos: Long): Result? {
        val previousTap = lastTapNanos
        if (previousTap == null) {
            lastTapNanos = nowNanos
            return null
        }

        val interval = nowNanos - previousTap
        if (interval < MIN_TAP_GAP_NANOS) return null
        lastTapNanos = nowNanos

        val previousInterval = recentIntervals.lastOrNull()
        val changedTempo = previousInterval != null &&
            maxOf(interval, previousInterval) > minOf(interval, previousInterval) * 1.4
        if (interval !in MIN_INTERVAL_NANOS..MAX_INTERVAL_NANOS || changedTempo) {
            recentIntervals.clear()
            return null
        }

        if (recentIntervals.size == HISTORY_SIZE) recentIntervals.removeFirst()
        recentIntervals.addLast(interval)
        val bpm = (NANOS_PER_MINUTE / recentIntervals.average()).roundToInt()
        return Result(bpm.coerceIn(bpmRange), nowNanos)
    }

    fun reset() {
        lastTapNanos = null
        recentIntervals.clear()
    }

    private companion object {
        const val HISTORY_SIZE = 4
        const val NANOS_PER_MINUTE = 60_000_000_000.0
        const val MIN_TAP_GAP_NANOS = 50_000_000L
        const val MIN_INTERVAL_NANOS = 140_000_000L
        const val MAX_INTERVAL_NANOS = 3_000_000_000L
    }
}
