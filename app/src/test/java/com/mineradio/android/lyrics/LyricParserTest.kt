package com.mineradio.android.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricParserTest {
    @Test
    fun parsesYrcWordTimingAndProgress() {
        val yrc = "[1000,2000](1000,500,0)你(1500,500,0)好"
        val lines = LyricParser.parseBest(yrc = yrc, lrc = "", fallbackText = "fallback")

        assertEquals(1, lines.size)
        assertEquals("你好", lines[0].text)
        assertEquals(2, lines[0].words.size)
        assertTrue(LyricParser.lineProgress(lines[0], null, 1.25f, 8f) in 0.1f..0.5f)
        assertTrue(LyricParser.lineProgress(lines[0], null, 1.8f, 8f) > 0.5f)
    }

    @Test
    fun fallsBackToLrcWhenYrcIsMissing() {
        val lrc = """
            [00:01.00]第一句
            [00:03.50]第二句
        """.trimIndent()
        val lines = LyricParser.parseBest(yrc = "", lrc = lrc, fallbackText = "fallback")

        assertEquals(2, lines.size)
        assertEquals("第一句", lines[0].text)
        assertEquals(2.5f, lines[0].duration, 0.01f)
        assertEquals(0, LyricParser.findCurrentIndex(lines, 2.0f))
        assertEquals(1, LyricParser.findCurrentIndex(lines, 3.6f))
    }

    @Test
    fun usesSongTitleFallbackForNoLyricResponses() {
        val lines = LyricParser.parseBest(
            yrc = "",
            lrc = "[00:00.00]纯音乐，请欣赏",
            fallbackText = "Song - Artist",
        )

        assertEquals(1, lines.size)
        assertEquals("Song - Artist", lines[0].text)
        assertTrue(lines[0].fallback)
    }
}
