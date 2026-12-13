// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (c) pisces312

package io.github.pisces312.inference.game

val gameModelNames = listOf("encoder", "dur2bd", "segmenter", "bd2dur", "estimator")

data class GameInference(
    val notes: List<GameNote>,
    val loadMs: Long,
    val inferenceMs: Long,
    val windowCount: Int,
    val fixedSampling: Boolean,
    val engineBaselinePssKiB: Long = 0,
    val enginePeakPssKiB: Long = 0,
)
