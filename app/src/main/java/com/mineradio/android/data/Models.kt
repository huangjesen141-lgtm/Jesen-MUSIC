package com.mineradio.android.data

data class Song(
    val id: String,
    val name: String,
    val artist: String,
    val cover: String,
    val provider: String = "netease",
    val recommendationReason: String = "",
)

data class AiRecommendation(
    val name: String,
    val artist: String,
    val reason: String,
)

data class Playlist(
    val id: String,
    val name: String,
    val cover: String,
    val trackCount: Int = 0,
    /** NetEase specialType: 5 = “我喜欢的音乐”. */
    val specialType: Int = 0,
    val subscribed: Boolean = false,
)

data class PlaybackRestriction(
    val provider: String = "netease",
    val category: String = "",
    val action: String = "",
    val message: String = "",
)

data class SongUrlInfo(
    val url: String?,
    val playable: Boolean,
    val trial: Boolean,
    val quality: String,
    val restriction: PlaybackRestriction? = null,
)

data class LyricResponse(
    val lyric: String,
    val translatedLyric: String,
    val yrc: String,
    val source: String,
)

data class LyricWord(
    val text: String,
    val start: Float,
    val duration: Float,
    val charStart: Int,
    val charEnd: Int,
)

data class LyricLine(
    val time: Float,
    val duration: Float,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val charCount: Int = text.length.coerceAtLeast(1),
    val source: String = "lrc",
    val fallback: Boolean = false,
)

data class LoginQr(
    val key: String,
    val imageDataUri: String,
    val url: String,
)

data class LoginStatus(
    val loggedIn: Boolean,
    val nickname: String = "",
    val avatar: String = "",
    val vipLabel: String = "",
    val message: String = "",
    /** NetEase QR poll code 800 — key expired; stop polling and ask user to refresh. */
    val qrExpired: Boolean = false,
    val uid: Long = 0L,
)

data class VisualPalette(
    val primary: Long = 0xFFF6FDFF,
    val secondary: Long = 0xFF8FE9FF,
    val highlight: Long = 0xFFFFF0B8,
    val glow: Long = 0xFF9CFFDF,
)

data class PlaybackSnapshot(
    val time: Float = 0f,
    val duration: Float = 0f,
    val playing: Boolean = false,
    val quality: String = "",
    val trial: Boolean = false,
    val restriction: PlaybackRestriction? = null,
)
