package com.mineradio.android.player

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.mineradio.android.data.VisualColorMode
import com.mineradio.android.data.VisualFxSettings
import com.mineradio.android.data.VisualFxStore
import com.mineradio.android.data.VisualPalette
import com.mineradio.android.data.VisualPreset
import com.mineradio.android.data.VisualQuality
import com.mineradio.android.data.WeatherRadio
import com.mineradio.android.data.WeatherRadioClient
import com.mineradio.android.data.fixedPalette
import com.mineradio.android.gesture.HandGestureEngine
import com.mineradio.android.gesture.HandGestureSnapshot
import com.mineradio.android.lyrics.LyricParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max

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
    /** Mobile visual DIY (Win fx-panel subset). */
    val visualFx: VisualFxSettings = VisualFxSettings.DEFAULT,
    /** Visual console bottom panel. */
    val visualConsoleOpen: Boolean = false,
    val beatPulse: Float = 0f,
    val audioEnergy: Float = 0f,
    val audioBass: Float = 0f,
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
    /** One-shot home tip; dismissed for the process session after close. */
    val homeGuideVisible: Boolean = true,
    /**
     * Whether the home discover overlay is visible.
     * Starts open; hides when a track is selected so the lyric stage is front-and-center,
     * and can be reopened anytime via [MineradioViewModel.openDiscover] without stopping playback.
     */
    val discoverOpen: Boolean = true,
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
    /** Portrait camera hand-gesture HUD (when cameraGesture enabled). */
    val handGesture: HandGestureSnapshot = HandGestureSnapshot.OFF,
    /** Settings-only draft. Blank means keep the already encrypted key. */
    val aiApiKeyDraft: String = "",
    val aiModel: String = DEFAULT_DEEPSEEK_MODEL,
    val aiConfigured: Boolean = false,
    val cacheBytes: Long = 0L,
    val sleepTimerEndEpochMs: Long = 0L,
)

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
    private var beatBurst by mutableFloatStateOf(0f)
    private var lastLyricIndex = -99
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
        applyEngineSnapshot(PlaybackEngine.snapshot())
        // Restore last successful AI list so reopening the page never auto-regenerates.
        aiCache.load()?.let { cached ->
            uiState = uiState.copy(
                aiRecommendations = cached.songs,
                aiStage = cached.stage,
                aiProgress = 1f,
                aiLoading = false,
            )
        }
        val restoredFx = visualFxStore.load()
        uiState = uiState.copy(
            recentPlays = listenHistory.load(),
            visualFx = restoredFx,
            palette = resolvePalette(uiState.currentSong, restoredFx),
        )
        viewModelScope.launch {
            while (isActive) {
                syncPlaybackState()
                // The UI interpolates these 100 ms position samples on the render clock. Keeping
                // player polling off the frame loop avoids copying the full screen state at 60 Hz.
                delay(100)
            }
        }
        // Light HUD poll for camera-gesture status text (lattice itself samples every frame).
        viewModelScope.launch {
            while (isActive) {
                if (uiState.visualFx.cameraGesture) {
                    val g = HandGestureEngine.snapshot()
                    if (g != uiState.handGesture) {
                        uiState = uiState.copy(handGesture = g)
                    }
                } else if (uiState.handGesture.active || uiState.handGesture.label != HandGestureSnapshot.OFF.label) {
                    uiState = uiState.copy(handGesture = HandGestureSnapshot.OFF)
                }
                delay(120)
            }
        }
        refreshLoginStatus()
        loadWeatherRadio()
    }

    fun setQuery(value: String) {
        uiState = uiState.copy(query = value)
    }

    fun openLoginPage() {
        uiState = uiState.copy(page = AppPage.LOGIN, error = null)
        if (!uiState.loginStatus.loggedIn && uiState.loginQr == null) createLoginQr()
    }

    /** Opens the AI page only. Generation runs exclusively via [generateAiRecommendations]. */
    fun openAiPage() {
        uiState = uiState.copy(page = AppPage.AI_RECOMMENDATIONS, error = null)
    }

    fun openSettingsPage() {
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
            // Returning from login/AI should land on discover, not a blank stage.
            discoverOpen = true,
            libraryOpen = false,
            results = emptyList(),
            resultsFromLibrary = false,
            searching = false,
            queueOpen = false,
            visualConsoleOpen = false,
            collectSong = null,
            trackDetailSong = null,
            artistTracks = emptyList(),
        )
        // Re-check session after leaving login so the home CTA reflects the latest cookie state.
        if (leavingLogin) refreshLoginStatus()
    }

    fun openVisualConsole() {
        uiState = uiState.copy(
            visualConsoleOpen = true,
            queueOpen = false,
            collectSong = null,
            trackDetailSong = null,
            controlsVisible = true,
        )
    }

    fun closeVisualConsole() {
        if (uiState.visualConsoleOpen) {
            uiState = uiState.copy(visualConsoleOpen = false)
        }
    }

    fun setVisualPreset(preset: VisualPreset) {
        commitVisualFx(uiState.visualFx.withPresetDefaults(preset), toast = "视觉预设：${preset.displayName}")
    }

    fun setVisualQuality(quality: VisualQuality) {
        commitVisualFx(uiState.visualFx.copy(quality = quality), toast = "性能：${quality.displayName}")
    }

    fun setVisualColorMode(mode: VisualColorMode) {
        commitVisualFx(uiState.visualFx.copy(colorMode = mode), toast = "主题色：${mode.displayName}")
    }

    fun toggleVisualParticles() {
        val next = !uiState.visualFx.particlesEnabled
        commitVisualFx(uiState.visualFx.copy(particlesEnabled = next), toast = if (next) "氛围粒子 · 开" else "氛围粒子 · 关")
    }

    fun toggleVisualBloom() {
        val next = !uiState.visualFx.bloomEnabled
        commitVisualFx(uiState.visualFx.copy(bloomEnabled = next), toast = if (next) "Bloom · 开" else "Bloom · 关")
    }

    fun toggleVisualLyricGlow() {
        val next = !uiState.visualFx.lyricGlowEnabled
        commitVisualFx(uiState.visualFx.copy(lyricGlowEnabled = next), toast = if (next) "歌词溢光 · 开" else "歌词溢光 · 关")
    }

    fun toggleVisualCinema() {
        val next = !uiState.visualFx.cinemaShake
        commitVisualFx(uiState.visualFx.copy(cinemaShake = next), toast = if (next) "电影镜头 · 开" else "电影镜头 · 关")
    }

    fun toggleVisualEdge() {
        val next = !uiState.visualFx.edgeHighlight
        commitVisualFx(uiState.visualFx.copy(edgeHighlight = next), toast = if (next) "边缘高光 · 开" else "边缘高光 · 关")
    }

    /**
     * Enable/disable portrait front-camera hand gestures for the cover lattice.
     * Caller must ensure CAMERA permission before turning on.
     */
    fun setCameraGestureEnabled(enabled: Boolean, lifecycleOwner: androidx.lifecycle.LifecycleOwner? = null) {
        val was = uiState.visualFx.cameraGesture
        val next = uiState.visualFx.copy(cameraGesture = enabled)
        // Avoid toast spam when LaunchedEffect re-binds the same state.
        val toast = when {
            enabled && !was -> "摄像头手势 · 开 · 竖屏伸手进镜头"
            !enabled && was -> "摄像头手势 · 关"
            else -> null
        }
        commitVisualFx(next, toast = toast)
        if (enabled) {
            val owner = lifecycleOwner ?: return
            HandGestureEngine.start(getApplication(), owner)
        } else {
            HandGestureEngine.stop()
            uiState = uiState.copy(handGesture = HandGestureSnapshot.OFF)
        }
    }

    fun toggleCameraGesture(lifecycleOwner: androidx.lifecycle.LifecycleOwner) {
        setCameraGestureEnabled(!uiState.visualFx.cameraGesture, lifecycleOwner)
    }

    fun setVisualIntensity(value: Float) {
        commitVisualFx(uiState.visualFx.copy(intensity = value.coerceIn(0.3f, 1.2f)), toast = null)
    }

    fun resetVisualFx() {
        HandGestureEngine.stop()
        commitVisualFx(VisualFxSettings.DEFAULT, toast = "视觉已重置")
    }

    private fun commitVisualFx(next: VisualFxSettings, toast: String?) {
        visualFxStore.save(next)
        val song = uiState.currentSong
        uiState = uiState.copy(
            visualFx = next,
            palette = resolvePalette(song, next),
            statusMessage = toast ?: uiState.statusMessage,
        )
    }

    /** Show the discover overlay again while music may keep playing underneath. */
    fun openDiscover() {
        uiState = uiState.copy(
            page = AppPage.HOME,
            discoverOpen = true,
            libraryOpen = false,
            results = emptyList(),
            error = null,
        )
        if (uiState.loginStatus.loggedIn) loadHomeDiscover(force = false)
    }

    /** Hide discover so the lyric stage is fully visible (playback continues). */
    fun closeDiscover() {
        uiState = uiState.copy(discoverOpen = false, libraryOpen = false, results = emptyList())
    }

    /**
     * Clear search/playlist track list. If the list was opened from the library panel,
     * reopen library so system/UI back feels hierarchical (歌单曲目 → 我的歌单 → 主页).
     */
    fun clearHomeOverlays() {
        val reopenLibrary = uiState.resultsFromLibrary && uiState.playlists.isNotEmpty()
        uiState = uiState.copy(
            libraryOpen = reopenLibrary,
            results = emptyList(),
            query = "",
            resultsFromLibrary = false,
            searching = false,
        )
    }

    /**
     * Unified Android system / gesture back stack.
     * Returns true when the event was consumed (UI should not finish the Activity).
     *
     * Order (deepest first): sub-pages → sheets → visual console → queue →
     * library → track list → cancel in-flight search → discover (while playing).
     */
    fun handleBackPress(): Boolean {
        val state = uiState
        when {
            state.page != AppPage.HOME -> {
                goHome()
                return true
            }
            state.trackDetailSong != null -> {
                closeTrackDetail()
                return true
            }
            state.collectSong != null -> {
                closeCollect()
                return true
            }
            state.visualConsoleOpen -> {
                closeVisualConsole()
                return true
            }
            state.queueOpen -> {
                closeQueuePanel()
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
            state.discoverOpen && state.currentSong != null -> {
                closeDiscover()
                return true
            }
            else -> return false
        }
    }

    fun refreshLoginStatus() {
        viewModelScope.launch {
            runCatching { api().loginStatus() }
                .onSuccess { status ->
                    if (status.loggedIn) {
                        uiState = uiState.copy(loginStatus = status)
                        loadHomeDiscover(force = false)
                        refreshLikedIds()
                    } else {
                        uiState = uiState.copy(
                            loginStatus = status,
                            likedSongIds = emptySet(),
                            currentSongLiked = false,
                            homeDiscover = HomeDiscover(loggedIn = false, loaded = true),
                        )
                    }
                }
                .onFailure { uiState = uiState.copy(error = it.message ?: "登录状态获取失败") }
        }
    }

    fun logout() {
        viewModelScope.launch {
            runCatching { api().logout() }
            loginPollJob?.cancel()
            uiState = uiState.copy(
                loginStatus = LoginStatus(loggedIn = false, message = "已退出登录"),
                loginQr = null,
                likedSongIds = emptySet(),
                currentSongLiked = false,
                playlists = emptyList(),
                libraryOpen = false,
                collectSong = null,
                homeDiscover = HomeDiscover(loggedIn = false, loaded = true),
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
            visualConsoleOpen = false,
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
        uiState = uiState.copy(discoverOpen = false, results = emptyList())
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
            runCatching { api().userPlaylists(80) }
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
                visualConsoleOpen = false,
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
        viewModelScope.launch {
            runCatching { api().likedSongIds() }
                .onSuccess { ids ->
                    uiState = uiState.copy(
                        likedSongIds = ids,
                        currentSongLiked = uiState.currentSong?.id?.let { ids.contains(it) } == true,
                    )
                }
        }
    }

    fun dismissHomeGuide() {
        uiState = uiState.copy(homeGuideVisible = false)
    }

    /** Loads daily recommend + private FM + recommend playlists (login required for content). */
    fun loadHomeDiscover(force: Boolean = false) {
        if (uiState.homeDiscover.loading) return
        if (uiState.homeDiscover.loaded && !force) return
        viewModelScope.launch {
            uiState = uiState.copy(
                homeDiscover = uiState.homeDiscover.copy(loading = true, error = null),
            )
            runCatching { api().loadHomeDiscover() }
                .onSuccess { discover ->
                    uiState = uiState.copy(
                        homeDiscover = discover.copy(loading = false, loaded = true, error = null),
                    )
                }
                .onFailure { err ->
                    uiState = uiState.copy(
                        homeDiscover = uiState.homeDiscover.copy(
                            loading = false,
                            loaded = true,
                            error = err.message ?: "发现页加载失败",
                        ),
                    )
                }
        }
    }

    fun loadWeatherRadio(force: Boolean = false) {
        if (uiState.weatherRadio.loading) return
        if (uiState.weatherRadio.loaded && !force) return
        viewModelScope.launch {
            uiState = uiState.copy(
                weatherRadio = uiState.weatherRadio.copy(loading = true, error = null),
            )
            runCatching {
                weatherClient.buildRadio(
                    search = { q, limit -> api().search(q, limit) },
                )
            }.onSuccess { (weather, songs) ->
                uiState = uiState.copy(
                    weatherRadio = WeatherRadio(
                        weather = weather,
                        songs = songs,
                        loading = false,
                        loaded = true,
                        error = if (songs.isEmpty()) "天气电台暂时没有可用歌曲" else null,
                    ),
                )
            }.onFailure { err ->
                uiState = uiState.copy(
                    weatherRadio = uiState.weatherRadio.copy(
                        loading = false,
                        loaded = true,
                        error = err.message ?: "天气电台加载失败",
                    ),
                )
            }
        }
    }

    /** Play NetEase daily recommendations (今日歌曲). Requires login. */
    fun playDailyRecommend() {
        viewModelScope.launch {
            if (!uiState.loginStatus.loggedIn) {
                openLoginPage()
                return@launch
            }
            uiState = uiState.copy(error = null, searching = true, libraryOpen = false)
            val songs = uiState.homeDiscover.dailySongs.ifEmpty {
                runCatching { api().dailyRecommendSongs(12) }.getOrElse { err ->
                    uiState = uiState.copy(searching = false, error = err.message ?: "每日推荐获取失败")
                    return@launch
                }
            }
            if (songs.isEmpty()) {
                uiState = uiState.copy(searching = false, error = "今日还没有每日推荐，稍后再试")
                return@launch
            }
            uiState = uiState.copy(
                searching = false,
                homeDiscover = uiState.homeDiscover.copy(dailySongs = songs, loaded = true, loggedIn = true),
                results = emptyList(),
            )
            play(songs.first(), songs)
        }
    }

    /**
     * Private radio: prefer NetEase 私人FM batch, then daily songs, then first recommend playlist.
     * Matches Win home private-radio fallbacks with real FM first.
     */
    fun playPrivateRadio() {
        viewModelScope.launch {
            if (!uiState.loginStatus.loggedIn) {
                openLoginPage()
                return@launch
            }
            uiState = uiState.copy(error = null, searching = true, libraryOpen = false)
            var fm = uiState.homeDiscover.privateFmSongs
            if (fm.isEmpty()) {
                fm = runCatching { api().personalFmSongs(12) }.getOrDefault(emptyList())
            }
            if (fm.isNotEmpty()) {
                uiState = uiState.copy(
                    searching = false,
                    homeDiscover = uiState.homeDiscover.copy(privateFmSongs = fm, loaded = true, loggedIn = true),
                    results = emptyList(),
                )
                play(fm.first(), fm)
                return@launch
            }
            val daily = uiState.homeDiscover.dailySongs.ifEmpty {
                runCatching { api().dailyRecommendSongs(12) }.getOrDefault(emptyList())
            }
            if (daily.isNotEmpty()) {
                uiState = uiState.copy(
                    searching = false,
                    homeDiscover = uiState.homeDiscover.copy(dailySongs = daily, loaded = true, loggedIn = true),
                    results = emptyList(),
                )
                play(daily.first(), daily)
                return@launch
            }
            val playlist = uiState.homeDiscover.recommendPlaylists.firstOrNull()
            if (playlist != null) {
                val tracks = runCatching { api().playlistTracks(playlist.id) }.getOrDefault(emptyList())
                if (tracks.isNotEmpty()) {
                    uiState = uiState.copy(searching = false, results = emptyList(), libraryOpen = false)
                    play(tracks.first(), tracks)
                    return@launch
                }
            }
            uiState = uiState.copy(searching = false, error = "私人电台暂无内容，请稍后再试")
        }
    }

    fun playWeatherRadio() {
        viewModelScope.launch {
            uiState = uiState.copy(error = null, searching = true, libraryOpen = false)
            var songs = uiState.weatherRadio.songs
            if (songs.isEmpty() || !uiState.weatherRadio.loaded) {
                runCatching {
                    weatherClient.buildRadio(search = { q, limit -> api().search(q, limit) })
                }.onSuccess { (weather, list) ->
                    songs = list
                    uiState = uiState.copy(
                        weatherRadio = WeatherRadio(
                            weather = weather,
                            songs = list,
                            loading = false,
                            loaded = true,
                            error = if (list.isEmpty()) "天气电台暂时没有可用歌曲" else null,
                        ),
                    )
                }.onFailure { err ->
                    uiState = uiState.copy(searching = false, error = err.message ?: "天气电台加载失败")
                    return@launch
                }
            }
            if (songs.isEmpty()) {
                uiState = uiState.copy(searching = false, error = "天气电台暂时没有可用歌曲")
                return@launch
            }
            uiState = uiState.copy(searching = false, results = emptyList())
            play(songs.first(), songs)
        }
    }

    fun playRecent(record: ListenRecord) {
        val songs = uiState.recentPlays.map { it.toSong() }
        if (songs.isEmpty()) return
        val start = songs.firstOrNull { it.id == record.id && it.provider == record.provider } ?: record.toSong()
        play(start, songs)
    }

    fun openDailyAsList() {
        viewModelScope.launch {
            if (!uiState.loginStatus.loggedIn) {
                openLoginPage()
                return@launch
            }
            uiState = uiState.copy(
                searching = true,
                libraryOpen = false,
                resultsFromLibrary = false,
                error = null,
            )
            val songs = uiState.homeDiscover.dailySongs.ifEmpty {
                runCatching { api().dailyRecommendSongs(20) }.getOrElse { err ->
                    uiState = uiState.copy(searching = false, error = err.message ?: "每日推荐获取失败")
                    return@launch
                }
            }
            uiState = uiState.copy(
                searching = false,
                query = "每日推荐",
                results = songs,
                resultsFromLibrary = false,
                homeDiscover = uiState.homeDiscover.copy(dailySongs = songs, loaded = true, loggedIn = true),
            )
        }
    }

    fun search() {
        val query = uiState.query.trim()
        if (query.isBlank()) return
        viewModelScope.launch {
            uiState = uiState.copy(
                searching = true,
                libraryOpen = false,
                resultsFromLibrary = false,
                error = null,
            )
            runCatching { api().search(query) }
                .onSuccess { songs ->
                    uiState = uiState.copy(
                        searching = false,
                        results = songs,
                        resultsFromLibrary = false,
                        error = null,
                    )
                }
                .onFailure { err ->
                    uiState = uiState.copy(searching = false, error = err.message ?: "搜索失败")
                }
        }
    }

    fun loadPlaylists() {
        viewModelScope.launch {
            uiState = uiState.copy(libraryOpen = true, libraryLoading = true, error = null)
            runCatching { api().userPlaylists() }
                .onSuccess { playlists ->
                    uiState = uiState.copy(libraryLoading = false, playlists = playlists, error = null)
                }
                .onFailure { err ->
                    uiState = uiState.copy(libraryLoading = false, error = err.message ?: "歌单获取失败")
                }
        }
    }

    fun closeLibrary() {
        uiState = uiState.copy(libraryOpen = false)
    }

    fun openPlaylist(playlist: Playlist) {
        viewModelScope.launch {
            val fromLibrary = uiState.libraryOpen
            uiState = uiState.copy(searching = true, error = null, resultsFromLibrary = fromLibrary)
            runCatching { api().playlistTracks(playlist.id) }
                .onSuccess { tracks ->
                    uiState = uiState.copy(
                        searching = false,
                        libraryOpen = false,
                        query = playlist.name,
                        results = tracks,
                        resultsFromLibrary = fromLibrary,
                        error = null,
                    )
                }
                .onFailure { err ->
                    uiState = uiState.copy(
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
        // Hide discover/search so the lyric stage is primary; reopen via openDiscover().
        uiState = uiState.copy(
            results = emptyList(),
            libraryOpen = false,
            resultsFromLibrary = false,
            searching = false,
            discoverOpen = false,
            error = null,
            controlsVisible = true,
        )
        PlaybackEngine.play(song, queueSource, quality)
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

    fun clearAppCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                cacheRoots().forEach { root ->
                    root.listFiles()?.forEach(::deleteRecursivelySafe)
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
            !uiState.visualConsoleOpen &&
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
        uiState = uiState.copy(
            results = emptyList(),
            libraryOpen = false,
            resultsFromLibrary = false,
            searching = false,
            discoverOpen = false,
            error = null,
        )
        PlaybackEngine.playShuffled(songs)
    }

    fun createLoginQr() {
        loginPollJob?.cancel()
        viewModelScope.launch {
            uiState = uiState.copy(error = null)
            runCatching { api().createLoginQr() }
                .onSuccess { qr ->
                    uiState = uiState.copy(loginQr = qr)
                    pollLoginQr(qr.key)
                }
                .onFailure { err -> uiState = uiState.copy(error = err.message ?: "二维码创建失败") }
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
                val seeds = api().likedSongs(500)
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
        uiState = uiState.copy(
            results = emptyList(),
            libraryOpen = false,
            resultsFromLibrary = false,
            searching = false,
            discoverOpen = false,
            error = null,
        )
        PlaybackEngine.playShuffled(songs)
    }

    private fun applyEngineSnapshot(snapshot: PlaybackEngine.Snapshot) {
        val displaySong = snapshot.pendingSong ?: snapshot.currentSong
        val palette = resolvePalette(displaySong, uiState.visualFx)
        val switchingTracks = snapshot.pendingSong != null &&
            snapshot.pendingSong.id != snapshot.currentSong?.id
        val displayedLyrics = if (switchingTracks) emptyList() else snapshot.lyrics
        val lyricsChanged = displayedLyrics != uiState.lyrics
        // Record only committed current songs (not pending URL resolve), for 最近播放.
        val committed = snapshot.currentSong
        if (committed != null && snapshot.pendingSong == null) {
            val key = "${committed.provider}:${committed.id}"
            if (key != lastRecordedPlayKey) {
                lastRecordedPlayKey = key
                listenHistory.record(committed)
                uiState = uiState.copy(recentPlays = listenHistory.load())
            }
        }
        val nextCurrent = displaySong ?: uiState.currentSong
        uiState = uiState.copy(
            queue = snapshot.queue,
            queueIndex = snapshot.queueIndex,
            canSkipNext = snapshot.canSkipNext,
            canSkipPrevious = snapshot.canSkipPrevious || player.currentPosition > 3_000L,
            currentSong = nextCurrent,
            songUrlInfo = snapshot.songUrlInfo ?: uiState.songUrlInfo,
            lyrics = displayedLyrics,
            palette = palette,
            // Engine owns playback errors only — never clobber search/login/AI [error].
            playbackError = snapshot.error,
            playbackMode = snapshot.playbackMode,
            preferredQuality = snapshot.quality,
            sleepTimerEndEpochMs = snapshot.sleepTimerEndEpochMs,
            playbackNotice = snapshot.notice,
            currentSongLiked = nextCurrent?.id?.let { uiState.likedSongIds.contains(it) } == true,
        )
        if (lyricsChanged) {
            lastLyricIndex = -99
        }
        syncPlaybackState()
    }

    private fun pollLoginQr(key: String) {
        loginPollJob?.cancel()
        loginPollJob = viewModelScope.launch {
            while (isActive) {
                delay(1400)
                val status = runCatching { api().checkLoginQr(key) }.getOrNull() ?: continue
                when {
                    status.loggedIn -> {
                        // Land on home immediately so the login CTA is not shown again.
                        uiState = uiState.copy(
                            loginStatus = status,
                            loginQr = null,
                            error = null,
                            page = AppPage.HOME,
                        )
                        loadHomeDiscover(force = true)
                        refreshLikedIds()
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
        val position = (player.currentPosition.coerceAtLeast(0L) / 1000f)
        val durationMs = normalizedDurationMs()
        val duration = durationMs / 1000f
        val lyrics = uiState.lyrics
        val idx = LyricParser.findCurrentIndex(lyrics, position)
        val current = lyrics.getOrNull(idx)
        val next = lyrics.getOrNull(idx + 1)
        val progress = LyricParser.lineProgress(current, next, position, duration)

        if (idx != lastLyricIndex && idx >= 0) {
            beatBurst = 1f
            lastLyricIndex = idx
        }
        beatBurst *= 0.88f
        val analyzed = AudioBeatAnalyzer.snapshot()
        val mapDrive = if (player.isPlaying) BeatMapHub.sample(position) else BeatDrive.IDLE
        val liveActive = player.isPlaying && analyzed.active
        val liveBeat = if (liveActive) {
            max(analyzed.pulse, analyzed.bass * 0.78f + analyzed.energy * 0.28f)
        } else 0f
        // Prefer the stronger of offline beatmap vs live PCM so covers always kick with the track.
        val visualBeat = max(
            beatBurst * 0.45f,
            max(liveBeat, mapDrive.pulse),
        )
        val visualEnergy = if (liveActive || mapDrive.fromMap) {
            max(if (liveActive) analyzed.energy else 0f, mapDrive.energy)
        } else 0f
        val visualBass = if (liveActive || mapDrive.fromMap) {
            max(if (liveActive) analyzed.bass else 0f, mapDrive.bass)
        } else 0f

        val info = uiState.songUrlInfo
        val engineSnap = PlaybackEngine.snapshot()
        uiState = uiState.copy(
            currentLyric = current,
            nextLyric = next,
            lyricIndex = idx,
            lyricProgress = progress,
            beatPulse = visualBeat.coerceIn(0f, 1.35f),
            audioEnergy = visualEnergy.coerceIn(0f, 1.1f),
            audioBass = visualBass.coerceIn(0f, 1.1f),
            canSkipNext = engineSnap.canSkipNext,
            canSkipPrevious = engineSnap.canSkipPrevious || player.currentPosition > 3_000L,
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

    private fun resolvePalette(song: Song?, fx: VisualFxSettings): VisualPalette {
        fixedPalette(fx.colorMode)?.let { return it }
        return song?.let { paletteForSong(it) } ?: uiState.palette
    }

    private fun paletteForSong(song: Song): VisualPalette {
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
        HandGestureEngine.stop()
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
