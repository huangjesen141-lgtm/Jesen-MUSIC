package com.mineradio.android.player

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player

internal fun playbackFailureMessage(code: Int): String = when (code) {
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
        "音频加载超时，请检查网络后点播放重试"
    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
        "无法连接音频服务器，请检查网络后点播放重试"
    PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
        "系统已拦截不安全的音频地址，请切换音质或下一首"
    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
    PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
        "音频地址已失效或暂不可用，点播放重新获取"
    PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
    PlaybackException.ERROR_CODE_DECODING_FAILED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
    PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
        "无法解码此音频，请切换音质或下一首"
    PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
    PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ->
        "音频输出失败，请检查耳机或扬声器后点播放重试"
    else -> "播放失败，请点播放重试或切换下一首"
}

/** Never resume a previous track after a failed explicit selection, or reuse an expired CDN URL. */
internal fun needsFreshStream(
    selectedId: String,
    loadedId: String?,
    playbackState: Int,
    failed: Boolean,
    playable: Boolean,
): Boolean = failed || playbackState == Player.STATE_IDLE || loadedId != selectedId || !playable
