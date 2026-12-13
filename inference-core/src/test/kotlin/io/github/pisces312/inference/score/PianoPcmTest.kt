// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (c) pisces312

package io.github.pisces312.inference.score

import java.io.RandomAccessFile
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PianoPcmTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun streamingReaderKeepsOppositeChannelsAndPadsBothEdges() {
        val file = folder.newFile()
        file.writeBytes(byteArrayOf(0, 64, 0, -64, 0, 32, 0, -32))
        RandomAccessFile(file, "r").use {
            val pcm = PianoPcm(it, 44100, 2)
            val signals = Array(2) { FloatArray(4096) }
            pcm.read(-1, signals) {}
            assertEquals(listOf(0f, .5f, .25f, 0f), signals[0].slice(2048..2051))
            assertEquals(listOf(0f, -.5f, -.25f, 0f), signals[1].slice(2048..2051))
        }
    }
}
