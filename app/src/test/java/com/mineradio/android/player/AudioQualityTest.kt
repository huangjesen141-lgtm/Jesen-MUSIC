package com.mineradio.android.player

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioQualityTest {
    @Test
    fun normalizesAliasesToLadder() {
        assertEquals(AudioQuality.HIRES, AudioQuality.fromApiLevel("hi-res"))
        assertEquals(AudioQuality.LOSSLESS, AudioQuality.fromApiLevel("flac"))
        assertEquals(AudioQuality.EXHIGH, AudioQuality.fromApiLevel("hq"))
        assertEquals(AudioQuality.STANDARD, AudioQuality.fromApiLevel("std"))
        assertEquals(AudioQuality.HIRES, AudioQuality.fromApiLevel("unknown"))
    }

    @Test
    fun shortLabelsMatchWinPills() {
        assertEquals("臻音", AudioQuality.HIRES.shortLabel)
        assertEquals("SQ", AudioQuality.LOSSLESS.shortLabel)
        assertEquals("HQ", AudioQuality.EXHIGH.shortLabel)
        assertEquals("STD", AudioQuality.STANDARD.shortLabel)
    }
}
