package com.mineradio.android.player

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.mineradio.android.data.AiRecommendationsCache
import com.mineradio.android.data.HomeDiscover
import com.mineradio.android.data.ListenHistoryStore
import com.mineradio.android.data.ListenRecord
import com.mineradio.android.data.LoginQr
import com.mineradio.android.data.LoginStatus
import com.mineradio.android.data.LyricLine
import com.mineradio.android.data.MineradioApi
import com.mineradio.android.data.DeepSeekClient
import com.mineradio.android.data.Playlist
import com.mineradio.android.data.PlaybackSnapshot
import com.mineradio.android.data.Song
import com.mineradio.android.data.SongMatch
import com.mineradio.android.data.SongUrlInfo
import com.mineradio.android.data.SecureAiConfigStore
import com.mineradio.android.data.DEFAULT_DEEPSEEK_MODEL
import com.mineradio.android.data.RhythmMode
import com.mineradio.android.data.VisualFxStore
import com.mineradio.android.data.VisualPalette
import com.mineradio.android.data.WeatherRadio
import com.mineradio.android.data.WeatherRadioClient
import coil.imageLoader
import com.mineradio.android.lyrics.LyricParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

enum class AppPage { HOME, LOGIN, AI_RECOMMENDATIONS, SETTINGS }

data class MineradioUiState(
    val page: AppPage = AppPage.HOME,
    val query: String = "",
    val searching: Boolean = false,
    val results: List<Song> = emptyList(),
    /** Ordered play queue retained across track changes (search/playlist source list). */
    val queue: List<Song> = emptyList(),
    val queueIndex: Int = -1,
    val canSkipNext: Boolean = false,
    val canSkipPrevious: Boolean = false,
    val playlists: List<Playlist> = emptyList(),
    val libraryOpen: Boolean = false,
    val libraryLoading: Boolean = false,
    /**
     * When true, closing the track-list overlay (results) should reopen the library panel.
     * Set when a playlist is opened from "我的歌单".
     */
    val resultsFromLibrary: Boolean = false,
    val currentSong: Song? = null,
    val songUrlInfo: SongUrlInfo? = null,
    val loginStatus: LoginStatus = LoginStatus(loggedIn = false),
    val loginQr: LoginQr? = null,
    val lyrics: List<LyricLine> = emptyList(),
    val currentLyric: LyricLine? = null,
    val nextLyric: LyricLine? = null,
    val lyricIndex: Int = -1,
    val lyricProgress: Float = 0f,
    val playback: PlaybackSnapshot = PlaybackSnapshot(),
    val palette: VisualPalette = VisualPalette(),
    val rhythmMode: RhythmMode = RhythmMode.VIVID,
    val positionUs: Long = 0L,
    val positionAnchorNs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val resolvingSong: Boolean = false,
    /** Feature-level errors (search / login / AI / library). Not overwritten by the player. */
    val error: String? = null,
    /** PlaybackEngine resolve/transport errors; independent of [error]. */
    val playbackError: String? = null,
    val aiLoading: Boolean = false,
    val aiProgress: Float = 0f,
    val aiStage: String = "",
    val aiRecommendations: List<Song> = emptyList(),
    val playbackMode: PlaybackMode = PlaybackMode.SEQUENTIAL,
    /** Preferred stream quality (user selection ladder). */
    val preferredQuality: String = AudioQuality.DEFAULT.apiLevel,
    /** Engine notice: trial banner / quality downgrade. */
    val playbackNotice: String? = null,
    /** Immersive listening: chrome auto-hides while playing. */
    val immersiveMode: Boolean = false,
    /** Whether top/bottom chrome is currently shown (immersive soft-hide). */
    val controlsVisible: Boolean = true,
    /** Home discovery (daily / FM / recommend playlists). */
    val homeDiscover: HomeDiscover = HomeDiscover(),
    val weatherRadio: WeatherRadio = WeatherRadio(),
    val recentPlays: List<ListenRecord> = emptyList(),
    val discoverOpen: Boolean = false,
    val accountChecked: Boolean = false,
    val likedIdsLoaded: Boolean = false,
    /** Cached NetEase liked ids (string form of song id). */
    val likedSongIds: Set<String> = emptySet(),
    val currentSongLiked: Boolean = false,
    val likeBusy: Boolean = false,
    /** Queue editor panel. */
    val queueOpen: Boolean = false,
    /** Collect-to-playlist target; null = closed. */
    val collectSong: Song? = null,
    val collectPlaylists: List<Playlist> = emptyList(),
    val collectLoading: Boolean = false,
    val collectNewName: String = "",
    /** Track / artist detail sheet. */
    val trackDetailSong: Song? = null,
    val artistTracks: List<Song> = emptyList(),
    val detailLoading: Boolean = false,
    /** Short action feedback (like / collect / queue / logout). */
    val statusMessage: String? = null,
    /** Settings-only draft. Blank means keep the already encrypted key. */
    val aiApiKeyDraft: String = "",
    val aiModel: String = DEFAULT_DEEPSEEK_MODEL,
    val aiConfigured: Boolean = false,
    val cacheBytes: Long = 0L,
    val sleepTimerEndEpochMs: Long = 0L,
)

internal enum class HomeLoad { ACCOUNT, DAILY, PLAYLISTS, LIKES, PRIVATE_FM, WEATHER }

/** Radios require a user action even when their cards are visible. */
internal fun MineradioUiState.pendingLoads(radio: HomeLoad? = null): Set<HomeLoad> = buildSet {
    if (!accountChecked) add(HomeLoad.ACCOUNT)
    if (radio == HomeLoad.WEATHER && !weatherRadio.loading && !weatherRadio.loaded) add(HomeLoad.WEATHER)
    if (!loginStatus.loggedIn) return@buildSet
    if (radio == HomeLoad.PRIVATE_FM && !homeDiscover.fmLoading && !homeDiscover.fmLoaded) add(HomeLoad.PRIVATE_FM)
    if (discoverOpen && page == AppPage.HOME) {
        if (!homeDiscover.dailyLoaded && !homeDiscover.dailyLoading) add(HomeLoad.DAILY)
        if (!homeDiscover.playlistsLoaded && !homeDiscover.playlistsLoading) add(HomeLoad.PLAYLISTS)
    }
    if ((discoverOpen || currentSong != null || page == AppPage.AI_RECOMMENDATIONS) && !likedIdsLoaded && !likeBusy) {
        add(HomeLoad.LIKES)
    }
}

internal val MineradioUiState.showStage: Boolean
    get() = currentSong != null && page == AppPage.HOME && !discoverOpen

internal fun MineradioUiState.stageVisible(resumed: Boolean): Boolean =
    showStage && resumed && !queueOpen && collectSong == null && trackDetailSong == null

internal fun MineradioUiState.shouldAnimateStage(resumed: Boolean): Boolean =
    stageVisible(resumed) && playback.playing && !resolvingSong

internal fun MineradioUiState.withQueue(snapshot: PlaybackEngine.Snapshot): MineradioUiState {
    val song = snapshot.pendingSong ?: snapshot.currentSong
    return copy(
        queue = snapshot.queue,
        queueIndex = snapshot.queueIndex,
        queueOpen = queueOpen && snapshot.queue.isNotEmpty(),
        controlsVisible = controlsVisible || song == null,
        resolvingSong = snapshot.pendingSong != null,
        currentSong = song,
        songUrlInfo = snapshot.songUrlInfo.takeIf { song != null },
        currentSongLiked = song?.id in likedSongIds,
        lyrics = if (song == null || song != snapshot.currentSong) emptyList() else snapshot.lyrics,
    )
}

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class MineradioViewModel(application: Application) : AndroidViewModel(application) {
    val player: ExoPlayer = PlaybackEngine.player(application)

    private val aiCache = AiRecommendationsCache(application)
    private val listenHistory = ListenHistoryStore(application)
    private val visualFxStore = VisualFxStore(application)
    private val weatherClient = WeatherRadioClient()
    private val aiConfigStore = SecureAiConfigStore(application)

    var uiState by mutableStateOf(MineradioUiState())
        private set

    private var loginPollJob: Job? = null
    private var accountJob: Job? = null
    private var listJob: Job? = null
    private var radioJob: Job? = null
    private var lastRecordedPlayKey: String? = null

    private fun api(): MineradioApi = MineradioApi(getApplication())

    private val engineListener = object : PlaybackEngine.Listener {
        override fun onPlaybackSnapshot(snapshot: PlaybackEngine.Snapshot) {
            applyEngineSnapshot(snapshot)
        }

        override fun onTransportChanged() {
            syncPlaybackState()
        }
    }

    init {
        PlaybackEngine.ensureInitialized(application)
        PlaybackEngine.addListener(engineListener)
        uiState = uiState.copy(rhythmMode = visualFxStore.load())
        viewModelScope.launch {
            while (isActive) {
                if (uiState.currentSong != null) syncPlaybackState()
                // The UI interpolates these 100 ms position samples on the render clock. Keeping
                // player polling off the frame loop avoids copying the full screen state at 60 Hz.
                delay(100)
            }
        }
        loadVisibleContent()
    }

    fun setQuery(value: String) {
        uiState = uiState.copy(query = value)
    }

    fun openLoginPage() {
        cancelRadio()
        uiState = uiState.copy(
            page = AppPage.LOGIN, error = null, trackDetailSong = null, collectSong = null, queueOpen = false,
        )
        if (uiState.accountChecked && !uiState.loginStatus.loggedIn && uiState.loginQr == null) createLoginQr()
    }

    /** Opens the AI page only. Generation runs exclusively via [generateAiRecommendations]. */
    fun openAiPage() {
        cancelRadio()
        if (uiState.aiRecommendations.isEmpty() && !uiState.aiLoading) {
            aiCache.load()?.let { cached ->
                uiState = uiState.copy(aiRecommendations = cached.songs, aiStage = cached.stage, aiProgress = 1f)
            }
        }
        uiState = uiState.copy(page = AppPage.AI_RECOMMENDATIONS, error = null)
        loadVisibleContent()
    }

    fun openSettingsPage() {
        cancelRadio()
        val config = aiConfigStore.load()
        uiState = uiState.copy(
            page = AppPage.SETTINGS,
            error = null,
            aiApiKeyDraft = "",
            aiModel = config.model,
            aiConfigured = config.configured,
        )
        refreshCacheSize()
    }

    fun goHome() {
        val leavingLogin = uiState.page == AppPage.LOGIN
        if (leavingLogin) dismissLoginQr()
        uiState = uiState.copy(
            page = AppPage.HOME,
            error = null,
            queueOpen = false,
            collectSong = null,
            trackDetailSong = null,
            artistTracks = emptyList(),
        )
        loadVisibleContent()
    }

    fun setRhythmMode(mode: RhythmMode) {
        if (mode == uiState.rhythmMode) return
        visualFxStore.save(mode)
        uiState = uiState.copy(rhythmMode = mode)
    }

    fun openDiscover() {
        cancelRadio()
        uiState = uiState.copy(
            page = AppPage.HOME,
            discoverOpen = true,
            recentPlays = listenHistory.load(),
            controlsVisible = true,
            libraryOpen = false,
            results = emptyList(),
            error = null,
        )
        loadVisibleContent()
    }

    fun closeDiscover() {
        cancelRadio()
        listJob?.cancel()
        uiState = uiState.copy(
            discoverOpen = false, libraryOpen = false, results = emptyList(),
            resultsFromLibrary = false, searching = false, query = "", error = null, controlsVisible = true,
        )
    }

    /**
     * Clear search/playlist track list. If the list was opened from the library panel,
     * reopen library so system/UI back feels hierarchical (歌单曲目 → 我的歌单 → 发现).
     */
    fun clearHomeOverlays() {
        listJob?.cancel()
        val reopenLibrary = uiState.resultsFromLibrary && uiState.playlists.isNotEmpty()
        uiState = uiState.copy(
            libraryOpen = reopenLibrary,
            results = emptyList(),
            query = "",
            resultsFromLibrary = false,
            error = null,
            searching = false,
        )
    }

    /**
     * Unified Android system / gesture back stack.
     * Returns true when the event was consumed (UI should not finish the Activity).
     */
    fun handleBackPress(): Boolean {
        val state = uiState
        when {
            state.trackDetailSong != null -> {
                closeTrackDetail()
                return true
            }
            state.collectSong != null -> {
                closeCollect()
                return true
            }
            state.queueOpen -> {
                closeQueuePanel()
                return true
            }
            state.page != AppPage.HOME -> {
                goHome()
                return true
            }
            state.libraryOpen -> {
                closeLibrary()
                return true
            }
            state.results.isNotEmpty() || state.searching -> {
                clearHomeOverlays()
                return true
            }
            state.discoverOpen -> {
                closeDiscover()
                return true
            }
            else -> return false
        }
    }

    private fun loadVisibleContent() {
        for (section in uiState.pendingLoads()) {
            when (section) {
                HomeLoad.ACCOUNT -> refreshLoginStatus()
                HomeLoad.DAILY -> loadDaily()
                HomeLoad.PLAYLISTS -> loadRecommendedPlaylists()
                HomeLoad.LIKES -> refreshLikedIds()
                HomeLoad.WEATHER, HomeLoad.PRIVATE_FM -> Unit
            }
        }
    }

    private fun refreshLoginStatus() {
        if (accountJob?.isActive == true) return
        accountJob = viewModelScope.launch {
            val result = runCatching { api().loginStatus() }
            if (!isActive) return@launch
            uiState = uiState.copy(
                accountChecked = true,
                loginStatus = result.getOrDefault(LoginStatus(loggedIn = false)),
                statusMessage = if (result.isFailure) "暂时无法验证登录状态" else uiState.statusMessage,
            )
            if (uiState.page == AppPage.LOGIN && !uiState.loginStatus.loggedIn) createLoginQr()
            loadVisibleContent()
        }
    }

    fun logout() {
        accountJob?.cancel()
        listJob?.cancel()
        viewModelScope.launch {
            runCatching { api().logout() }
            loginPollJob?.cancel()
            uiState = uiState.copy(
                accountChecked = true,
                loginStatus = LoginStatus(loggedIn = false, message = "已退出登录"),
                loginQr = null,
                likedSongIds = emptySet(),
                currentSongLiked = false,
                playlists = emptyList(),
                libraryOpen = false,
                collectSong = null,
                likeBusy = false,
                likedIdsLoaded = false,
                results = emptyList(),
                searching = false,
                homeDiscover = HomeDiscover(),
                statusMessage = "已退出网易云账号",
                page = AppPage.HOME,
            )
        }
    }

    fun dismissStatusMessage() {
        uiState = uiState.copy(statusMessage = null)
    }

    fun openQueuePanel() {
        uiState = uiState.copy(
            queueOpen = true,
            libraryOpen = false,
            // Detail sheet used to sit on top of the dock and hide the queue list.
            trackDetailSong = null,
            artistTracks = emptyList(),
            controlsVisible = true,
        )
    }

    fun closeQueuePanel() {
        uiState = uiState.copy(queueOpen = false)
    }

    /** Cover / queue icon: expand or collapse the dock-attached queue drawer. */
    fun toggleQueuePanel() {
        if (uiState.queueOpen) closeQueuePanel() else openQueuePanel()
    }

    fun playQueueIndex(index: Int) {
        PlaybackEngine.playQueueIndex(index)
        showPlayer()
    }

    fun removeFromQueue(index: Int) {
        PlaybackEngine.removeFromQueue(index)
        uiState = uiState.copy(statusMessage = "已从队列移除")
    }

    fun queuePlayNext(song: Song) {
        PlaybackEngine.insertNext(song)
        uiState = uiState.copy(statusMessage = "已设为下一首播放")
    }

    fun queueAppend(song: Song) {
        val added = PlaybackEngine.appendToQueue(song)
        uiState = uiState.copy(
            statusMessage = if (added) "已加入队列" else "队列中已有该曲",
        )
    }

    fun toggleLikeCurrent() {
        val song = uiState.currentSong ?: run {
            uiState = uiState.copy(statusMessage = "当前没有可红心的歌曲")
            return
        }
        toggleLike(song)
    }

    fun toggleLike(song: Song) {
        if (!uiState.loginStatus.loggedIn) {
            uiState = uiState.copy(statusMessage = "请先登录后再红心")
            openLoginPage()
            return
        }
        if (uiState.likeBusy) return
        if (!uiState.likedIdsLoaded) {
            refreshLikedIds()
            uiState = uiState.copy(statusMessage = "正在同步红心，请稍后重试")
            return
        }
        val next = !uiState.likedSongIds.contains(song.id)
        viewModelScope.launch {
            uiState = uiState.copy(likeBusy = true, statusMessage = null)
            runCatching { api().setSongLiked(song.id, next) }
                .onSuccess {
                    val ids = uiState.likedSongIds.toMutableSet()
                    if (next) ids.add(song.id) else ids.remove(song.id)
                    uiState = uiState.copy(
                        likedSongIds = ids,
                        currentSongLiked = uiState.currentSong?.id?.let { ids.contains(it) } == true,
                        likeBusy = false,
                        statusMessage = if (next) "已加入红心" else "已取消红心",
                    )
                }
                .onFailure { err ->
                    uiState = uiState.copy(
                        likeBusy = false,
                        statusMessage = err.message ?: "红心操作失败",
                    )
                }
        }
    }

    fun openCollectForCurrent() {
        val song = uiState.currentSong
        if (song == null) {
            uiState = uiState.copy(statusMessage = "当前没有可收藏的歌曲")
            return
        }
        openCollect(song)
    }

    fun openCollect(song: Song) {
        if (!uiState.loginStatus.loggedIn) {
            openLoginPage()
            uiState = uiState.copy(statusMessage = "请先登录后再收藏")
            return
        }
        viewModelScope.launch {
            uiState = uiState.copy(
                collectSong = song,
                collectLoading = true,
                collectNewName = "",
                statusMessage = null,
            )
            runCatching { api().userPlaylists(uiState.loginStatus.uid, 80) }
                .onSuccess { list ->
                    // Owned playlists only (not subscribed); keep “我喜欢” out of collect list
                    // since red-heart is the dedicated like path.
                    val targets = list.filter { !it.subscribed && it.specialType != 5 }
                    uiState = uiState.copy(
                        collectPlaylists = targets,
                        collectLoading = false,
                        playlists = list,
                    )
                }
                .onFailure { err ->
                    uiState = uiState.copy(
                        collectLoading = false,
                        statusMessage = err.message ?: "歌单加载失败",
                    )
                }
        }
    }

    fun closeCollect() {
        uiState = uiState.copy(collectSong = null, collectLoading = false, collectNewName = "")
    }

    fun setCollectNewName(value: String) {
        uiState = uiState.copy(collectNewName = value)
    }

    fun collectToPlaylist(playlist: Playlist) {
        val song = uiState.collectSong ?: return
        viewModelScope.launch {
            uiState = uiState.copy(collectLoading = true)
            runCatching { api().addSongToPlaylist(playlist.id, song.id) }
                .onSuccess {
                    uiState = uiState.copy(
                        collectLoading = false,
                        collectSong = null,
                        statusMessage = "已收藏到「${playlist.name}」",
                    )
                }
                .onFailure { err ->
                    uiState = uiState.copy(
                        collectLoading = false,
                        statusMessage = err.message ?: "收藏失败",
                    )
                }
        }
    }

    fun createPlaylistAndCollect() {
        val song = uiState.collectSong ?: return
        val name = uiState.collectNewName.trim()
        if (name.isEmpty()) {
            uiState = uiState.copy(statusMessage = "请输入新歌单名称")
            return
        }
        viewModelScope.launch {
            uiState = uiState.copy(collectLoading = true)
            runCatching {
                val created = api().createPlaylist(name)
                api().addSongToPlaylist(created.id, song.id)
                created
            }.onSuccess { created ->
                uiState = uiState.copy(
                    collectLoading = false,
                    collectSong = null,
                    collectNewName = "",
                    statusMessage = "已新建并收藏到「${created.name}」",
                )
            }.onFailure { err ->
                uiState = uiState.copy(
                    collectLoading = false,
                    statusMessage = err.message ?: "新建歌单失败",
                )
            }
        }
    }

    fun openTrackDetail(song: Song? = uiState.currentSong) {
        val target = song ?: return
        viewModelScope.launch {
            uiState = uiState.copy(
                trackDetailSong = target,
                artistTracks = emptyList(),
                detailLoading = true,
                queueOpen = false,
            )
            val detailed = runCatching { api().songDetail(target.id) }.getOrNull() ?: target
            val artistQuery = detailed.artist.substringBefore('/').trim().ifBlank { detailed.artist }
            val more = if (artistQuery.isNotBlank()) {
                runCatching { api().search(artistQuery, 20) }.getOrNull().orEmpty()
                    .filter { it.id != detailed.id }
            } else emptyList()
            uiState = uiState.copy(
                trackDetailSong = detailed,
                artistTracks = more,
                detailLoading = false,
            )
        }
    }

    fun closeTrackDetail() {
        uiState = uiState.copy(trackDetailSong = null, artistTracks = emptyList(), detailLoading = false)
    }

    private fun refreshLikedIds() {
        val uid = uiState.loginStatus.uid
        uiState = uiState.copy(likeBusy = true)
        viewModelScope.launch {
            val ids = runCatching { api().likedSongIds(uid) }.getOrNull()
            if (uiState.loginStatus.uid != uid) return@launch
            uiState = uiState.copy(
                likeBusy = false,
                likedIdsLoaded = ids != null,
                likedSongIds = ids.orEmpty(),
                currentSongLiked = uiState.currentSong?.id in ids.orEmpty(),
                statusMessage = if (ids == null) "红心同步失败" else uiState.statusMessage,
            )
        }
    }

    private fun loadDaily() {
        val uid = uiState.loginStatus.uid
        uiState = uiState.copy(homeDiscover = uiState.homeDiscover.copy(dailyLoading = true))
        viewModelScope.launch {
            val songs = runCatching { api().dailyRecommendSongs(20) }.getOrNull()
            if (uiState.loginStatus.uid != uid) return@launch
            uiState = uiState.copy(
                homeDiscover = uiState.homeDiscover.copy(
                    dailySongs = songs.orEmpty(), dailyLoaded = songs != null, dailyLoading = false,
                ),
            )
        }
    }

    private fun loadRecommendedPlaylists() {
        val uid = uiState.loginStatus.uid
        uiState = uiState.copy(homeDiscover = uiState.homeDiscover.copy(playlistsLoading = true))
        viewModelScope.launch {
            val lists = runCatching { api().discoverPlaylists() }.getOrNull()
            if (uiState.loginStatus.uid != uid) return@launch
            uiState = uiState.copy(
                homeDiscover = uiState.homeDiscover.copy(
                    recommendPlaylists = lists.orEmpty(), playlistsLoaded = lists != null, playlistsLoading = false,
                ),
            )
        }
    }

    fun retryDiscovery() = loadVisibleContent()

    fun openDailyAsList() {
        cancelRadio()
        if (!uiState.loginStatus.loggedIn) return openLoginPage()
        val daily = uiState.homeDiscover
        when {
            daily.dailyLoading -> return
            !daily.dailyLoaded -> loadDaily()
            daily.dailySongs.isEmpty() -> uiState = uiState.copy(statusMessage = "暂无每日推荐")
            else -> uiState = uiState.copy(
                query = "每日推荐", results = daily.dailySongs, resultsFromLibrary = false, error = null,
            )
        }
    }

    private fun cancelRadio() {
        if (radioJob?.isActive != true) return
        radioJob?.cancel()
        uiState = uiState.copy(
            weatherRadio = uiState.weatherRadio.copy(loading = false),
            homeDiscover = uiState.homeDiscover.copy(fmLoading = false),
        )
    }

    fun playPrivateRadio() {
        if (!uiState.loginStatus.loggedIn) {
            openLoginPage()
            uiState = uiState.copy(statusMessage = "登录网易云后即可收听私人电台")
            return
        }
        if (radioJob?.isActive == true) return
        radioJob = viewModelScope.launch {
            val home = uiState.homeDiscover
            var songs = home.privateFmSongs
            if (HomeLoad.PRIVATE_FM in uiState.pendingLoads(HomeLoad.PRIVATE_FM)) {
                uiState = uiState.copy(homeDiscover = home.copy(fmLoading = true))
                songs = runCatching { api().personalFmSongs() }.getOrDefault(emptyList())
                if (!isActive) return@launch
                uiState = uiState.copy(homeDiscover = uiState.homeDiscover.copy(
                    privateFmSongs = songs, fmLoading = false, fmLoaded = songs.isNotEmpty(),
                ))
            }
            // Reuse previously fetched discovery content if FM has no playable batch.
            if (songs.isEmpty()) songs = home.dailySongs
            if (songs.isEmpty()) {
                home.recommendPlaylists.firstOrNull()?.let { list ->
                    songs = runCatching { api().playlistTracks(list.id) }.getOrDefault(emptyList())
                }
            }
            if (!isActive) return@launch
            radioJob = null
            if (songs.isNotEmpty()) play(songs.first(), songs)
            else uiState = uiState.copy(statusMessage = "私人电台暂无内容，请稍后再试")
        }
    }

    fun playWeatherRadio() {
        if (radioJob?.isActive == true) return
        radioJob = viewModelScope.launch {
            if (HomeLoad.WEATHER in uiState.pendingLoads(HomeLoad.WEATHER)) {
                uiState = uiState.copy(weatherRadio = WeatherRadio(loading = true))
                val result = runCatching {
                    weatherClient.buildRadio(search = { q, limit -> api().search(q, limit) })
                }
                if (!isActive) return@launch
                val (weather, songs) = result.getOrElse {
                    uiState = uiState.copy(weatherRadio = WeatherRadio(), statusMessage = "天气电台加载失败，请重试")
                    return@launch
                }
                uiState = uiState.copy(weatherRadio = WeatherRadio(weather, songs, loaded = songs.isNotEmpty()))
            }
            radioJob = null
            val songs = uiState.weatherRadio.songs
            if (songs.isNotEmpty()) play(songs.first(), songs)
            else uiState = uiState.copy(statusMessage = "天气电台暂时没有可用歌曲")
        }
    }

    fun playRecent(record: ListenRecord) {
        val songs = uiState.recentPlays.map { it.toSong() }
        if (songs.isEmpty()) return
        val start = songs.firstOrNull { it.id == record.id && it.provider == record.provider } ?: record.toSong()
        play(start, songs)
    }

    fun search() {
        val query = uiState.query.trim()
        if (query.isBlank()) return
        cancelRadio()
        listJob?.cancel()
        listJob = viewModelScope.launch {
            uiState = uiState.copy(
                searching = true,
                libraryOpen = false,
                resultsFromLibrary = false,
                error = null,
            )
            runCatching { api().search(query) }
                .onSuccess { songs ->
                    if (!isActive) return@launch
                    uiState = uiState.copy(
                        searching = false,
                        results = songs,
                        resultsFromLibrary = false,
                        error = if (songs.isEmpty()) "没有找到匹配的歌曲" else null,
                    )
                }
                .onFailure { err ->
                    if (!isActive) return@launch
                    uiState = uiState.copy(searching = false, error = err.message ?: "搜索失败")
                }
        }
    }

    fun loadPlaylists() {
        if (!uiState.loginStatus.loggedIn) return openLoginPage()
        cancelRadio()
        listJob?.cancel()
        listJob = viewModelScope.launch {
            uiState = uiState.copy(libraryOpen = true, libraryLoading = true, error = null)
            runCatching { api().userPlaylists(uiState.loginStatus.uid) }
                .onSuccess { playlists ->
                    if (!isActive) return@launch
                    uiState = uiState.copy(libraryLoading = false, playlists = playlists, error = null)
                }
                .onFailure { err ->
                    if (!isActive) return@launch
                    uiState = uiState.copy(libraryLoading = false, error = err.message ?: "歌单获取失败")
                }
        }
    }

    fun closeLibrary() {
        listJob?.cancel()
        uiState = uiState.copy(libraryOpen = false, libraryLoading = false, error = null)
    }

    fun openPlaylist(playlist: Playlist) {
        cancelRadio()
        listJob?.cancel()
        listJob = viewModelScope.launch {
            val fromLibrary = uiState.libraryOpen
            uiState = uiState.copy(
                searching = true, libraryOpen = false, libraryLoading = false, error = null, resultsFromLibrary = fromLibrary,
            )
            runCatching { api().playlistTracks(playlist.id) }
                .onSuccess { tracks ->
                    if (!isActive) return@launch
                    uiState = uiState.copy(
                        searching = false,
                        libraryOpen = tracks.isEmpty() && fromLibrary,
                        query = playlist.name,
                        results = tracks,
                        resultsFromLibrary = fromLibrary,
                        error = if (tracks.isEmpty()) "歌单暂无曲目" else null,
                    )
                }
                .onFailure { err ->
                    if (!isActive) return@launch
                    uiState = uiState.copy(
                        libraryOpen = fromLibrary,
                        searching = false,
                        resultsFromLibrary = false,
                        error = err.message ?: "歌单曲目获取失败",
                    )
                }
        }
    }

    /**
     * Play [song], using [sourceQueue] as the retained multi-song queue when provided
     * (search results / playlist tracks). Does **not** clear the only copy of the queue list.
     */
    fun play(song: Song, sourceQueue: List<Song>? = null, quality: String = uiState.preferredQuality) {
        val queueSource = when {
            sourceQueue != null && sourceQueue.isNotEmpty() -> sourceQueue
            uiState.results.isNotEmpty() -> uiState.results
            uiState.queue.isNotEmpty() -> uiState.queue
            else -> listOf(song)
        }
        showPlayer()
        PlaybackEngine.play(song, queueSource, quality)
    }

    private fun showPlayer() {
        closeDiscover()
        uiState = uiState.copy(
            page = AppPage.HOME, queueOpen = false, trackDetailSong = null, artistTracks = emptyList(),
        )
    }

    fun playNext() {
        revealControls()
        PlaybackEngine.playNext()
    }

    fun playPrevious() {
        revealControls()
        PlaybackEngine.playPrevious(player.currentPosition)
    }

    fun playPause() {
        revealControls()
        PlaybackEngine.playPause()
    }

    fun cyclePlaybackMode() = PlaybackEngine.cyclePlaybackMode()

    fun seekTo(progress: Float) = PlaybackEngine.seekTo(progress)

    /** User picked a preferred quality ladder; reloads current track when needed. */
    fun setPreferredQuality(apiLevel: String) {
        PlaybackEngine.setQualityAndReload(apiLevel)
        uiState = uiState.copy(
            preferredQuality = AudioQuality.fromApiLevel(apiLevel).apiLevel,
            statusMessage = "音质：${AudioQuality.fromApiLevel(apiLevel).fullLabel}",
        )
    }

    fun setSleepTimer(minutes: Int) {
        PlaybackEngine.setSleepTimer(minutes)
        uiState = uiState.copy(statusMessage = "将在 $minutes 分钟后停止播放")
    }

    fun cancelSleepTimer() {
        PlaybackEngine.cancelSleepTimer()
        uiState = uiState.copy(statusMessage = "睡眠定时器已关闭")
    }

    fun setAiApiKeyDraft(value: String) {
        uiState = uiState.copy(aiApiKeyDraft = value.take(256))
    }

    fun setAiModel(value: String) {
        uiState = uiState.copy(aiModel = value.take(80))
    }

    fun saveAiConfig() {
        val existing = aiConfigStore.load()
        val key = uiState.aiApiKeyDraft.trim().ifBlank { existing.apiKey }
        runCatching { aiConfigStore.save(key, uiState.aiModel) }
            .onSuccess {
                uiState = uiState.copy(
                    aiApiKeyDraft = "",
                    aiModel = aiConfigStore.load().model,
                    aiConfigured = true,
                    error = null,
                    statusMessage = "AI 配置已安全保存",
                )
            }
            .onFailure { uiState = uiState.copy(error = it.message ?: "AI 配置保存失败") }
    }

    fun clearAiConfig() {
        aiConfigStore.clear()
        uiState = uiState.copy(
            aiApiKeyDraft = "",
            aiModel = DEFAULT_DEEPSEEK_MODEL,
            aiConfigured = false,
            statusMessage = "AI 配置已清除",
            error = null,
        )
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                cacheRoots().sumOf(::directorySize)
            }
            uiState = uiState.copy(cacheBytes = bytes)
        }
    }

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearAppCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val loader = getApplication<Application>().imageLoader
                loader.memoryCache?.clear()
                val diskCache = loader.diskCache
                diskCache?.clear()
                cacheRoots().forEach { root ->
                    root.listFiles()?.filterNot { it == diskCache?.directory?.toFile() }?.forEach(::deleteRecursivelySafe)
                }
            }
            uiState = uiState.copy(cacheBytes = 0L, statusMessage = "缓存已清理")
        }
    }

    private fun cacheRoots(): List<File> = buildList {
        add(getApplication<Application>().cacheDir)
        getApplication<Application>().externalCacheDir?.let(::add)
    }.distinctBy { it.absolutePath }

    fun dismissPlaybackNotice() = PlaybackEngine.clearNotice()

    fun toggleImmersiveMode() {
        val next = !uiState.immersiveMode
        uiState = uiState.copy(
            immersiveMode = next,
            controlsVisible = true,
            statusMessage = if (next) "沉浸模式 · 轻触舞台显示控制" else "已退出沉浸模式",
        )
    }

    fun setImmersiveMode(enabled: Boolean) {
        if (uiState.immersiveMode == enabled) return
        uiState = uiState.copy(immersiveMode = enabled, controlsVisible = true)
    }

    /** Show chrome; immersive auto-hide will schedule again while playing. */
    fun revealControls() {
        if (!uiState.controlsVisible) {
            uiState = uiState.copy(controlsVisible = true)
        }
    }

    fun hideControlsIfImmersive() {
        if (uiState.immersiveMode && uiState.controlsVisible &&
            uiState.page == AppPage.HOME &&
            !uiState.queueOpen &&
            uiState.collectSong == null &&
            uiState.trackDetailSong == null &&
            !uiState.libraryOpen &&
            uiState.results.isEmpty() &&
            !uiState.searching &&
            !uiState.discoverOpen
        ) {
            uiState = uiState.copy(controlsVisible = false)
        }
    }

    fun onStageTapped() {
        if (!uiState.immersiveMode) return
        uiState = uiState.copy(controlsVisible = !uiState.controlsVisible)
    }

    /** Sequential play-all for current search/playlist track list (from first track). */
    fun playAllResults() {
        val songs = uiState.results
        if (songs.isEmpty()) return
        play(songs.first(), songs)
    }

    /** Shuffle-play current search/playlist track list (random start + shuffle mode). */
    fun shufflePlayResults() {
        val songs = uiState.results
        if (songs.isEmpty()) return
        showPlayer()
        PlaybackEngine.playShuffled(songs)
    }

    fun createLoginQr() {
        loginPollJob?.cancel()
        loginPollJob = viewModelScope.launch {
            uiState = uiState.copy(error = null)
            runCatching { api().createLoginQr() }
                .onSuccess { qr ->
                    if (!isActive) return@launch
                    uiState = uiState.copy(loginQr = qr)
                    pollLoginQr(qr.key)
                }
                .onFailure { err -> if (isActive) uiState = uiState.copy(error = err.message ?: "二维码创建失败") }
        }
    }

    fun dismissLoginQr() {
        loginPollJob?.cancel()
        uiState = uiState.copy(loginQr = null)
    }

    fun generateAiRecommendations() {
        if (uiState.aiLoading) return
        viewModelScope.launch {
            if (!uiState.loginStatus.loggedIn) {
                uiState = uiState.copy(error = "请先登录网易云后再生成 AI 推荐")
                return@launch
            }
            // Snapshot prior results so a failed regenerate does not wipe the last good list.
            val previousSongs = uiState.aiRecommendations
            val previousStage = uiState.aiStage
            uiState = uiState.copy(aiLoading = true, aiProgress = 0.08f, aiStage = "正在读取红心歌曲", error = null)
            runCatching {
                val seeds = api().likedSongs(uiState.loginStatus.uid, 500)
                if (seeds.size < 5) error("红心歌曲不足 5 首，暂时无法生成可靠推荐")
                uiState = uiState.copy(aiProgress = 0.34f, aiStage = "正在等待 DeepSeek 返回")
                val recommendations = DeepSeekClient(getApplication()).recommend(seeds, 16)
                val matched = mutableListOf<Song>()
                recommendations.forEachIndexed { index, rec ->
                    uiState = uiState.copy(
                        aiProgress = 0.62f + (index.toFloat() / recommendations.size.coerceAtLeast(1)) * 0.34f,
                        aiStage = "正在匹配 ${index + 1}/${recommendations.size} · ${rec.name}",
                    )
                    val candidates = runCatching {
                        api().search("${rec.name} ${rec.artist}", 8)
                    }.getOrNull().orEmpty()
                    val song = SongMatch.best(candidates, rec.name, rec.artist)
                    if (song != null) matched += song.copy(recommendationReason = rec.reason)
                }
                if (matched.isEmpty()) error("AI 推荐未匹配到可播放歌曲")
                matched
            }.onSuccess { songs ->
                val stage = "已生成 ${songs.size} 首推荐"
                aiCache.save(songs, stage)
                uiState = uiState.copy(
                    aiLoading = false,
                    aiProgress = 1f,
                    aiStage = stage,
                    aiRecommendations = songs,
                    error = null,
                )
            }.onFailure { err ->
                uiState = uiState.copy(
                    aiLoading = false,
                    aiProgress = if (previousSongs.isNotEmpty()) 1f else 0f,
                    aiStage = previousStage.ifBlank {
                        if (previousSongs.isNotEmpty()) "已生成 ${previousSongs.size} 首推荐" else ""
                    },
                    aiRecommendations = previousSongs,
                    error = err.message ?: "AI 推荐生成失败",
                )
            }
        }
    }

    fun playAllAiRecommendations() {
        val songs = uiState.aiRecommendations
        if (songs.isNotEmpty()) play(songs.first(), songs)
    }

    /** Shuffle-play AI recommendation list (random start + shuffle mode). */
    fun shufflePlayAiRecommendations() {
        val songs = uiState.aiRecommendations
        if (songs.isEmpty()) return
        showPlayer()
        PlaybackEngine.playShuffled(songs)
    }

    private fun applyEngineSnapshot(snapshot: PlaybackEngine.Snapshot) {
        val displaySong = snapshot.pendingSong ?: snapshot.currentSong
        val palette = displaySong?.let(::songPalette) ?: VisualPalette()
        val next = uiState.withQueue(snapshot)
        val songChanged = next.currentSong != uiState.currentSong
        // Record only committed songs for 最近播放.
        if (displaySong == null) lastRecordedPlayKey = null
        val committed = snapshot.currentSong
        if (committed != null && snapshot.pendingSong == null) {
            val key = "${committed.provider}:${committed.id}"
            if (key != lastRecordedPlayKey) {
                lastRecordedPlayKey = key
                listenHistory.record(committed)
            }
        }
        uiState = next.copy(
            canSkipNext = snapshot.canSkipNext,
            canSkipPrevious = snapshot.canSkipPrevious || player.currentPosition > 3_000L,
            palette = palette,
            // Engine owns playback errors only — never clobber search/login/AI [error].
            playbackError = snapshot.error,
            playbackMode = snapshot.playbackMode,
            preferredQuality = snapshot.quality,
            sleepTimerEndEpochMs = snapshot.sleepTimerEndEpochMs,
            playbackNotice = snapshot.notice,
        )
        if (songChanged && displaySong != null && uiState.loginStatus.loggedIn) loadVisibleContent()
        syncPlaybackState()
    }

    private fun pollLoginQr(key: String) {
        loginPollJob?.cancel()
        loginPollJob = viewModelScope.launch {
            while (isActive) {
                delay(1400)
                val status = runCatching { api().checkLoginQr(key) }.getOrNull() ?: continue
                if (!isActive) return@launch
                when {
                    status.loggedIn -> {
                        accountJob?.cancel()
                        uiState = uiState.copy(
                            accountChecked = true,
                            loginStatus = status,
                            loginQr = null,
                            error = null,
                            page = AppPage.HOME,
                        )
                        loadVisibleContent()
                        break
                    }
                    status.qrExpired -> {
                        uiState = uiState.copy(
                            error = status.message.ifBlank { "二维码已过期，请刷新" },
                        )
                        break
                    }
                }
            }
        }
    }

    private fun syncPlaybackState() {
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val anchorNs = if (player.isPlaying) System.nanoTime() else 0L
        val position = positionMs / 1000f
        val durationMs = normalizedDurationMs()
        val duration = durationMs / 1000f
        val lyrics = uiState.lyrics
        val idx = LyricParser.findCurrentIndex(lyrics, position)
        val current = lyrics.getOrNull(idx)
        val next = lyrics.getOrNull(idx + 1)
        val progress = LyricParser.lineProgress(current, next, position, duration)

        val info = uiState.songUrlInfo
        val engineSnap = PlaybackEngine.snapshot()
        uiState = uiState.copy(
            currentLyric = current,
            nextLyric = next,
            lyricIndex = idx,
            lyricProgress = progress,
            positionUs = positionMs * 1_000L,
            positionAnchorNs = anchorNs,
            playbackSpeed = player.playbackParameters.speed,
            canSkipNext = engineSnap.canSkipNext,
            canSkipPrevious = engineSnap.canSkipPrevious || positionMs > 3_000L,
            queue = engineSnap.queue,
            queueIndex = engineSnap.queueIndex,
            playback = PlaybackSnapshot(
                time = position,
                duration = duration,
                playing = player.isPlaying,
                quality = info?.quality.orEmpty(),
                trial = info?.trial == true,
                restriction = info?.restriction,
            ),
        )
    }

    private fun normalizedDurationMs(): Long {
        val duration = player.duration
        return if (duration == C.TIME_UNSET || duration < 0L) 0L else duration
    }

    private fun songPalette(song: Song): VisualPalette {
        val seed = abs((song.name + song.artist + song.cover).hashCode())
        val hue = (seed % 360).toFloat()
        val accent = hsv(hue, 0.58f, 1.0f)
        val secondary = hsv((hue + 48f) % 360f, 0.45f, 1.0f)
        val glow = hsv((hue + 118f) % 360f, 0.38f, 1.0f)
        return VisualPalette(
            primary = 0xFFF6FDFF,
            secondary = secondary,
            highlight = accent,
            glow = glow,
        )
    }

    private fun hsv(h: Float, s: Float, v: Float): Long {
        return android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)).toLong() and 0xFFFFFFFFL
    }

    override fun onCleared() {
        loginPollJob?.cancel()
        // Detach UI only — PlaybackEngine keeps the Player.Listener for auto-advance
        // while MineradioPlaybackService owns background transport.
        PlaybackEngine.removeListener(engineListener)
        super.onCleared()
    }
}

private fun directorySize(file: File): Long = runCatching {
    if (!file.exists()) 0L
    else if (file.isFile) file.length()
    else file.listFiles()?.sumOf(::directorySize) ?: 0L
}.getOrDefault(0L)

private fun deleteRecursivelySafe(file: File) {
    runCatching {
        if (file.isDirectory) file.listFiles()?.forEach(::deleteRecursivelySafe)
        file.delete()
    }
}
