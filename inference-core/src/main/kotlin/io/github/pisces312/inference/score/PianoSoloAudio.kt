// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (c) pisces312

package io.github.pisces312.inference.score

const val SOLO_SAMPLE_RATE = 32_000
const val SOLO_CLIP_MS = 3_040L

fun resampleSoloClip(input: FloatArray, inputRate: Int): FloatArray {
    if (inputRate == SOLO_SAMPLE_RATE || input.isEmpty()) return input
    val step = inputRate.toDouble() / SOLO_SAMPLE_RATE
    return FloatArray((input.size / step).toInt()) { index ->
        val position = index * step
        val first = position.toInt()
        val fraction = (position - first).toFloat()
        val next = input[minOf(first + 1, input.lastIndex)]
        input[first] + (next - input[first]) * fraction
    }
}
