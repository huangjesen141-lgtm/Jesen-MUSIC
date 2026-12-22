package com.mineradio.android.player

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackFailureTest {
    @Test
    fun failuresGiveChineseActionsInsteadOfExceptionText() {
        assertTrue(playbackFailureMessage(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT).contains("超时"))
        assertTrue(playbackFailureMessage(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS).contains("重新获取"))
        assertTrue(playbackFailureMessage(PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED).contains("拦截"))
        assertTrue(playbackFailureMessage(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED).contains("音质"))
        assertTrue(playbackFailureMessage(PlaybackException.ERROR_CODE_UNSPECIFIED).contains("重试"))
    }

    @Test
    fun freshResolutionAfterFailureIdleOrWrongMedia() {
        val id = "netease:1"
        assertTrue(needsFreshStream(id, id, Player.STATE_IDLE, false, true))
        assertTrue(needsFreshStream(id, id, Player.STATE_READY, true, true))
        assertTrue(needsFreshStream(id, "netease:2", Player.STATE_READY, false, true))
        assertTrue(needsFreshStream(id, null, Player.STATE_IDLE, false, false))
        assertTrue(needsFreshStream(id, id, Player.STATE_READY, false, false))
        assertFalse(needsFreshStream(id, id, Player.STATE_READY, false, true))
        assertFalse(needsFreshStream(id, id, Player.STATE_ENDED, false, true))
    }
}
