package com.mineradio.android.ui

import com.mineradio.android.data.RhythmMode
import com.mineradio.android.ui.GpuStageController.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpuStageControllerTest {
    @Test
    fun modesUseNormalizedGains() {
        assertEquals(0f, RhythmMode.OFF.gain, 0f)
        assertTrue(RhythmMode.SOFT.gain in 0.1f..0.6f)
        assertEquals(1f, RhythmMode.VIVID.gain, 0f)
    }

    @Test
    fun throttlesCommonRefreshRatesWithoutBurstAfterStall() {
        for (hz in listOf(60, 90, 120, 144)) {
            val c = GpuStageController()
            assertEquals(Action.START, c.update(true, true, RhythmMode.VIVID))
            val draws = (0 until hz).count { c.frameDue(it * 1_000_000_000L / hz) }
            assertEquals("vsync at $hz Hz", 30, draws)
            assertTrue(c.frameDue(4_000_000_000L))
            assertFalse(c.frameDue(4_001_000_000L))
        }
    }

    @Test
    fun pauseAndOffDrawOneStillWhileHiddenStageStopsImmediately() {
        val c = GpuStageController()
        assertEquals(Action.NONE, c.update(true, true, RhythmMode.OFF))
        assertFalse(c.frameDue(0L))
        assertEquals(Action.START, c.update(true, true, RhythmMode.SOFT))
        assertTrue(c.frameDue(1L))
        assertEquals(Action.STILL, c.update(true, false, RhythmMode.SOFT))
        assertEquals(Action.NONE, c.update(true, false, RhythmMode.SOFT))
        assertFalse(c.frameDue(100_000_000L))
        assertEquals(Action.START, c.update(true, true, RhythmMode.VIVID))
        assertEquals(Action.STILL, c.update(true, true, RhythmMode.OFF))
        assertFalse(c.running)
        assertEquals(Action.START, c.update(true, true, RhythmMode.VIVID))
        assertEquals(Action.STOP, c.update(false, true, RhythmMode.VIVID))
        assertFalse(c.frameDue(2_000_000_000L))
        assertEquals(Action.NONE, c.update(false, true, RhythmMode.SOFT))
    }

    @Test
    fun oldCoverCannotWinAfterRapidTrackChanges() {
        val requests = CoverRequests()
        val first = requests.begin()
        val second = requests.begin()
        val latest = requests.begin()
        assertFalse(requests.accepts(first))
        assertFalse(requests.accepts(second))
        assertTrue(requests.accepts(latest))
    }

    @Test
    fun clockUsesSpeedAndRejectsMissingOrStaleAnchor() {
        val anchor = 1_000_000_000L
        assertEquals(3_150_000L, stagePositionUs(3_000_000L, anchor, 1.5f, anchor + 100_000_000L))
        assertEquals(250_000L, stagePositionUs(250_000L, anchor, 1f, anchor - 1L))
        assertEquals(-1L, stagePositionUs(0L, 0L, 1f, anchor))
        assertEquals(-1L, stagePositionUs(0L, anchor, 1f, anchor + 500_000_001L))
    }

    @Test
    fun shadersExposeTheCompleteStageContract() {
        val fragment = StageShaders.FRAGMENT
        assertTrue(StageShaders.VERTEX.contains("gl_Position"))
        assertTrue(fragment.contains("gl_FragColor"))
        for (uniform in listOf("uCover", "uHasCover", "uPrimary", "uSecondary", "uGlow",
            "uPulse", "uBass", "uEnergy", "uRhythmGain")) {
            assertTrue(uniform, Regex("uniform [a-zA-Z0-9]+ $uniform;").containsMatchIn(fragment))
            assertTrue(uniform, fragment.indexOf(uniform) != fragment.lastIndexOf(uniform))
        }
        for (op in listOf("floor(", "fract(", "smoothstep(", "texture2D(", "72.0", "0.35 + 0.08", "0.04 * kick")) {
            assertTrue(op, fragment.contains(op))
        }
    }
}
