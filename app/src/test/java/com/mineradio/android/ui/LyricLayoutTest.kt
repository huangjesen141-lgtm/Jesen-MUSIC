package com.mineradio.android.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricLayoutTest {
    @Test
    fun shortLineStaysCentered() {
        assertEquals(300f, lyricHorizontalOffset(1000f, 400f, 0.7f, 20f), 0.001f)
    }

    @Test
    fun longLineTravelsFromStartToEndWithoutWrapping() {
        assertEquals(20f, lyricHorizontalOffset(1000f, 1600f, 0f, 20f), 0.001f)
        assertEquals(-620f, lyricHorizontalOffset(1000f, 1600f, 1f, 20f), 0.001f)
        val middle = lyricHorizontalOffset(1000f, 1600f, 0.5f, 20f)
        assertTrue(middle in -619f..19f)
    }

    @Test
    fun highlightBoundaryIsClippedToViewport() {
        assertEquals(20f, lyricHighlightRight(20f, 1600f, 0f, 1000f, 20f), 0.001f)
        assertEquals(980f, lyricHighlightRight(-620f, 1600f, 1f, 1000f, 20f), 0.001f)
    }
}
