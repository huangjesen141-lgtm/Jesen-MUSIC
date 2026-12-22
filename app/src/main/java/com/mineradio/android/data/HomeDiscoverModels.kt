package com.mineradio.android.data

/** Sections are cached independently for the current account. */
data class HomeDiscover(
    val dailySongs: List<Song> = emptyList(),
    val privateFmSongs: List<Song> = emptyList(),
    val recommendPlaylists: List<Playlist> = emptyList(),
    val dailyLoaded: Boolean = false,
    val dailyLoading: Boolean = false,
    val fmLoaded: Boolean = false,
    val fmLoading: Boolean = false,
    val playlistsLoaded: Boolean = false,
    val playlistsLoading: Boolean = false,
)

data class WeatherSnapshot(
    val locationName: String = "",
    val label: String = "",
    val temperature: Double? = null,
    val isDay: Boolean? = null,
    val moodKey: String = "clear",
    val moodTitle: String = "晴朗电台",
    val moodTagline: String = "让节奏亮一点，像窗边的光",
    val seedQueries: List<String> = emptyList(),
    val fallback: Boolean = false,
)

data class WeatherRadio(
    val weather: WeatherSnapshot = WeatherSnapshot(),
    val songs: List<Song> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
)

data class ListenRecord(
    val id: String,
    val name: String,
    val artist: String,
    val cover: String,
    val provider: String = "netease",
    val playedAt: Long = System.currentTimeMillis(),
) {
    fun toSong(): Song = Song(id = id, name = name, artist = artist, cover = cover, provider = provider)
}
