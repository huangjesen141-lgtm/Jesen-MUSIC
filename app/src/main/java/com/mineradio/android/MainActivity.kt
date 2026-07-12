package com.mineradio.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.media.AudioManager
import coil.compose.AsyncImage
import com.mineradio.android.data.ListenRecord
import com.mineradio.android.data.Playlist
import com.mineradio.android.data.Song
import com.mineradio.android.player.AudioQuality
import com.mineradio.android.player.MineradioUiState
import com.mineradio.android.player.MineradioViewModel
import com.mineradio.android.player.AppPage
import com.mineradio.android.player.PlaybackMode
import com.mineradio.android.data.VisualPreset
import com.mineradio.android.data.VisualQuality
import com.mineradio.android.ui.LyricsStage
import com.mineradio.android.ui.MineradioTheme
import com.mineradio.android.ui.VisualConsolePanel
import kotlinx.coroutines.delay

private val AccentCyan = Color(0xFF00F5D4)
private val SubPageScrim = Color(0xF207090C)

class MainActivity : ComponentActivity() {
    private val viewModel: MineradioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MineradioTheme {
                MineradioApp(viewModel)
            }
        }
    }
}

@Composable
private fun MineradioApp(viewModel: MineradioViewModel) {
    val state = viewModel.uiState
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    fun clearInputFocus() {
        focusManager.clearFocus(force = true)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.setCameraGestureEnabled(true, lifecycleOwner)
        } else {
            viewModel.setCameraGestureEnabled(false)
        }
    }
    var notificationsGranted by remember { mutableStateOf(notificationPermissionGranted(context)) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> notificationsGranted = granted }
    fun requestNotifications() {
        if (Build.VERSION.SDK_INT < 33) {
            notificationsGranted = true
        } else {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(state.page) {
        if (state.page == AppPage.SETTINGS) {
            notificationsGranted = notificationPermissionGranted(context)
        }
    }
    fun requestCameraForGesture() {
        when {
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED -> {
                viewModel.setCameraGestureEnabled(true, lifecycleOwner)
            }
            else -> cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
    // Resume camera pipeline if user left gesture on (after process death prefs restore).
    LaunchedEffect(state.visualFx.cameraGesture, lifecycleOwner) {
        if (state.visualFx.cameraGesture &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.setCameraGestureEnabled(true, lifecycleOwner)
        }
    }

    // Android system / side-swipe back: every secondary layer is handled in ViewModel.handleBackPress.
    // Sub-pages (login/AI/settings), sheets, queue, visual console, library, playlist/search lists, discover.
    val systemBackEnabled = state.page != AppPage.HOME ||
        state.trackDetailSong != null ||
        state.collectSong != null ||
        state.queueOpen ||
        state.visualConsoleOpen ||
        state.libraryOpen ||
        state.results.isNotEmpty() ||
        state.searching ||
        (state.discoverOpen && state.currentSong != null)
    BackHandler(enabled = systemBackEnabled) {
        if (!viewModel.handleBackPress()) {
            // No overlay left — allow Activity default (finish / exit).
        }
    }

    // Auto-dismiss short status toasts.
    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) {
            delay(2400)
            viewModel.dismissStatusMessage()
        }
    }

    // Immersive: soft-hide chrome after idle while on pure main stage + playing.
    val pureStage = state.page == AppPage.HOME &&
        !state.discoverOpen &&
        !state.libraryOpen &&
        state.results.isEmpty() &&
        !state.searching &&
        !state.queueOpen &&
        !state.visualConsoleOpen &&
        state.collectSong == null &&
        state.trackDetailSong == null
    LaunchedEffect(
        state.immersiveMode,
        state.controlsVisible,
        state.playback.playing,
        pureStage,
        state.currentSong?.id,
        state.queueOpen,
        state.visualConsoleOpen,
        state.collectSong,
        state.trackDetailSong,
    ) {
        if (state.immersiveMode && state.controlsVisible && state.playback.playing && pureStage) {
            delay(3_600)
            viewModel.hideControlsIfImmersive()
        }
    }

    val showChrome = state.controlsVisible || !state.immersiveMode || !pureStage

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LyricsStage(
            state = state,
            modifier = Modifier.fillMaxSize(),
        )
        // Stage tap toggles chrome in immersive mode (does not steal panel clicks — full-size under chrome).
        if (state.immersiveMode && pureStage) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = viewModel::onStageTapped,
                    ),
            )
        }
        when (state.page) {
            AppPage.HOME -> {
                // Discover can stay open while music plays; top "发现" reopens it after a track starts.
                // Hide discover while library / playlist tracks / in-flight list load are showing.
                val showDiscover = state.discoverOpen &&
                    !state.libraryOpen &&
                    state.results.isEmpty() &&
                    !state.searching
                // Search lives on discover / results only — pure main stage keeps chrome minimal.
                val showSearch = showDiscover || state.results.isNotEmpty() || state.searching
                val topChrome = if (showSearch) 132.dp else 64.dp
                val overlayTop = if (showDiscover) 220.dp else topChrome
                AnimatedVisibility(
                    visible = showChrome,
                    enter = fadeIn() + slideInVertically { -it / 3 },
                    exit = fadeOut() + slideOutVertically { -it / 3 },
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    TopPanel(
                        state = state,
                        showSearch = showSearch,
                        onQueryChange = viewModel::setQuery,
                        onSearch = { clearInputFocus(); viewModel.search() },
                        onLogin = { clearInputFocus(); viewModel.openLoginPage() },
                        onLibrary = { clearInputFocus(); viewModel.loadPlaylists() },
                        onAi = { clearInputFocus(); viewModel.openAiPage() },
                        onDiscover = { clearInputFocus(); viewModel.openDiscover() },
                        onToggleImmersive = viewModel::toggleImmersiveMode,
                        onVisual = { clearInputFocus(); viewModel.openVisualConsole() },
                        onSettings = { clearInputFocus(); viewModel.openSettingsPage() },
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
                if (showDiscover) {
                    HomeDiscoverSection(
                        state = state,
                        onAi = { clearInputFocus(); viewModel.openAiPage() },
                        onDailyPlay = { clearInputFocus(); viewModel.playDailyRecommend() },
                        onDailyList = { clearInputFocus(); viewModel.openDailyAsList() },
                        onPrivateRadio = { clearInputFocus(); viewModel.playPrivateRadio() },
                        onWeatherRadio = { clearInputFocus(); viewModel.playWeatherRadio() },
                        onRefreshDiscover = { clearInputFocus(); viewModel.loadHomeDiscover(force = true) },
                        onRefreshWeather = { clearInputFocus(); viewModel.loadWeatherRadio(force = true) },
                        onOpenPlaylist = { clearInputFocus(); viewModel.openPlaylist(it) },
                        onPlayRecent = { clearInputFocus(); viewModel.playRecent(it) },
                        onDismissGuide = viewModel::dismissHomeGuide,
                        onClose = if (state.currentSong != null) {
                            { clearInputFocus(); viewModel.closeDiscover() }
                        } else {
                            null
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = topChrome, start = 14.dp, end = 14.dp, bottom = 110.dp)
                            .fillMaxWidth(),
                    )
                }
                if (state.libraryOpen) PlaylistPanel(
                    state = state,
                    onOpen = { clearInputFocus(); viewModel.openPlaylist(it) },
                    onBack = { clearInputFocus(); viewModel.closeLibrary() },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = overlayTop, start = 14.dp, end = 14.dp)
                        .fillMaxWidth(),
                ) else if (state.results.isNotEmpty() || state.searching) SearchResults(
                    state = state,
                    onPlay = { song -> clearInputFocus(); viewModel.play(song, sourceQueue = state.results) },
                    onPlayAll = { clearInputFocus(); viewModel.playAllResults() },
                    onShufflePlay = { clearInputFocus(); viewModel.shufflePlayResults() },
                    onPlayNext = { song -> clearInputFocus(); viewModel.queuePlayNext(song) },
                    onAppend = { song -> clearInputFocus(); viewModel.queueAppend(song) },
                    onCollect = { song -> clearInputFocus(); viewModel.openCollect(song) },
                    onLike = { song -> clearInputFocus(); viewModel.toggleLike(song) },
                    onDetail = { song -> clearInputFocus(); viewModel.openTrackDetail(song) },
                    onBack = { clearInputFocus(); viewModel.clearHomeOverlays() },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = overlayTop, start = 14.dp, end = 14.dp)
                        .fillMaxWidth(),
                )
            }
            AppPage.LOGIN -> {
                LoginPage(
                    state = state,
                    onBack = viewModel::goHome,
                    onRefreshQr = viewModel::createLoginQr,
                    onLogout = viewModel::logout,
                )
            }
            AppPage.AI_RECOMMENDATIONS -> {
                AiRecommendationsPage(
                    state = state,
                    onBack = viewModel::goHome,
                    onGenerate = viewModel::generateAiRecommendations,
                    onPlayAll = viewModel::playAllAiRecommendations,
                    onShufflePlay = viewModel::shufflePlayAiRecommendations,
                    onPlay = { viewModel.play(it, state.aiRecommendations) },
                    onPlayNext = viewModel::queuePlayNext,
                    onAppend = viewModel::queueAppend,
                    onCollect = viewModel::openCollect,
                    onLike = viewModel::toggleLike,
                )
            }
            AppPage.SETTINGS -> {
                SettingsPage(
                    state = state,
                    notificationsGranted = notificationsGranted,
                    onBack = viewModel::goHome,
                    onAccount = viewModel::openLoginPage,
                    onLogout = viewModel::logout,
                    onRequestNotifications = ::requestNotifications,
                    onQuality = viewModel::setPreferredQuality,
                    onSleepTimer = viewModel::setSleepTimer,
                    onCancelSleepTimer = viewModel::cancelSleepTimer,
                    onVisualPreset = viewModel::setVisualPreset,
                    onVisualQuality = viewModel::setVisualQuality,
                    onAiKeyChange = viewModel::setAiApiKeyDraft,
                    onAiModelChange = viewModel::setAiModel,
                    onSaveAi = viewModel::saveAiConfig,
                    onClearAi = viewModel::clearAiConfig,
                    onClearCache = viewModel::clearAppCache,
                )
            }
        }
        // Trial / restriction / quality-downgrade banner (Win trial-banner equivalent).
        if (showChrome && state.playbackNotice != null && state.page == AppPage.HOME) {
            TrialNoticeBanner(
                message = state.playbackNotice.orEmpty(),
                trial = state.playback.trial,
                onDismiss = viewModel::dismissPlaybackNotice,
                onLogin = if (!state.loginStatus.loggedIn) {
                    { viewModel.openLoginPage() }
                } else {
                    null
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 72.dp, start = 16.dp, end = 16.dp),
            )
        }
        // Dim stage while dock drawer / visual console / sheets are open.
        if (showChrome && (state.queueOpen || state.visualConsoleOpen)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (state.visualConsoleOpen) viewModel.closeVisualConsole()
                            else viewModel.closeQueuePanel()
                        },
                    ),
            )
        }
        state.collectSong?.let { song ->
            CollectSheet(
                state = state,
                song = song,
                onClose = viewModel::closeCollect,
                onSelect = viewModel::collectToPlaylist,
                onNewNameChange = viewModel::setCollectNewName,
                onCreate = viewModel::createPlaylistAndCollect,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(14.dp)
                    .fillMaxWidth(),
            )
        }
        state.trackDetailSong?.let { song ->
            TrackDetailSheet(
                state = state,
                song = song,
                onClose = viewModel::closeTrackDetail,
                onPlay = { viewModel.play(it); viewModel.closeTrackDetail() },
                onPlayNext = { viewModel.queuePlayNext(it); viewModel.closeTrackDetail() },
                onAppend = { viewModel.queueAppend(it) },
                onLike = viewModel::toggleLike,
                onCollect = viewModel::openCollect,
                onPlayArtistTrack = { viewModel.play(it, state.artistTracks) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(14.dp)
                    .fillMaxWidth(),
            )
        }
        // Dock first (under visual console). Queue drawer is part of the dock surface.
        AnimatedVisibility(
            visible = showChrome && !state.visualConsoleOpen,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            PlayerDock(
                state = state,
                onPlayPause = viewModel::playPause,
                onSeek = viewModel::seekTo,
                onPrevious = viewModel::playPrevious,
                onNext = viewModel::playNext,
                onMode = viewModel::cyclePlaybackMode,
                onLike = viewModel::toggleLikeCurrent,
                onCollect = viewModel::openCollectForCurrent,
                onQueue = viewModel::toggleQueuePanel,
                onCoverClick = viewModel::toggleQueuePanel,
                onDetail = { viewModel.openTrackDetail() },
                onDetailSong = viewModel::openTrackDetail,
                onPlayIndex = viewModel::playQueueIndex,
                onRemoveFromQueue = viewModel::removeFromQueue,
                onLikeSong = viewModel::toggleLike,
                onCollectSong = viewModel::openCollect,
                onQuality = viewModel::setPreferredQuality,
                onToggleImmersive = viewModel::toggleImmersiveMode,
                onVisual = viewModel::openVisualConsole,
                onCloseQueue = viewModel::closeQueuePanel,
                compact = (state.page != AppPage.HOME || state.immersiveMode && pureStage) && !state.queueOpen,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(14.dp),
            )
        }
        // Visual console MUST paint after the dock so it is not covered / unclickable.
        if (state.visualConsoleOpen) {
            val screenH = LocalConfiguration.current.screenHeightDp.dp
            VisualConsolePanel(
                settings = state.visualFx,
                onClose = viewModel::closeVisualConsole,
                onPreset = viewModel::setVisualPreset,
                onQuality = viewModel::setVisualQuality,
                onColorMode = viewModel::setVisualColorMode,
                onToggleParticles = viewModel::toggleVisualParticles,
                onToggleBloom = viewModel::toggleVisualBloom,
                onToggleLyricGlow = viewModel::toggleVisualLyricGlow,
                onToggleCinema = viewModel::toggleVisualCinema,
                onToggleEdge = viewModel::toggleVisualEdge,
                onToggleCameraGesture = {
                    if (state.visualFx.cameraGesture) {
                        viewModel.setCameraGestureEnabled(false)
                    } else {
                        requestCameraForGesture()
                    }
                },
                onIntensity = viewModel::setVisualIntensity,
                onReset = viewModel::resetVisualFx,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(14.dp)
                    .fillMaxWidth()
                    .heightIn(min = 320.dp, max = screenH * 0.72f),
            )
        }
        // Gesture HUD — shown when camera hand control is on (portrait stage).
        if (state.visualFx.cameraGesture && state.page == AppPage.HOME) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 72.dp, start = 28.dp, end = 28.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCC0A0E14),
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        "摄像头手势",
                        color = AccentCyan,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        state.handGesture.label.ifBlank { "将手移入镜头" },
                        color = Color.White.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "手掌推开 · 握拳收束 · 捏合旋转",
                        color = Color.White.copy(alpha = 0.45f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        state.statusMessage?.let { msg ->
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 108.dp, start = 28.dp, end = 28.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xE012161C),
            ) {
                Text(
                    msg,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** Full-screen secondary page shell: opaque scrim + status-bar safe top chrome. */
@Composable
private fun SubPageScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    // Scrim layer swallows taps so home/lyrics underneath never receive them; content sits above.
    val swallowClicks = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(SubPageScrim)
                .clickable(
                    interactionSource = swallowClicks,
                    indication = null,
                    onClick = {},
                ),
        )
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            SubPageTopBar(
                title = title,
                subtitle = subtitle,
                onBack = onBack,
                actions = actions,
            )
            content()
        }
    }
}

@Composable
private fun SubPageTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Labeled back control — large cyan hit target, clear even under FPS overlays.
        TextButton(
            onClick = onBack,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = AccentCyan,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text("返回", color = AccentCyan, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f).padding(end = 4.dp)) {
            Text(
                title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.58f),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopPanel(
    state: MineradioUiState,
    showSearch: Boolean,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onLogin: () -> Unit,
    onLibrary: () -> Unit,
    onAi: () -> Unit,
    onDiscover: () -> Unit,
    onToggleImmersive: () -> Unit,
    onVisual: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        // Main stage: lighter chrome so the enlarged cover particle field reads first.
        color = if (showSearch) Color(0xA6080A0D) else Color(0x66080A0D),
        tonalElevation = 0.dp,
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = if (showSearch) 10.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Always-visible entry back to discover (works while a track is playing).
                TextButton(onClick = onDiscover) {
                    Icon(
                        if (state.discoverOpen && state.results.isEmpty() && !state.libraryOpen && !state.searching) {
                            Icons.Rounded.Home
                        } else {
                            Icons.Rounded.Explore
                        },
                        contentDescription = "发现页",
                        tint = AccentCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("发现", color = AccentCyan)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onVisual) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = "视觉控制台",
                        tint = if (state.visualConsoleOpen) AccentCyan else Color.White.copy(alpha = 0.85f),
                    )
                }
                IconButton(onClick = onSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "设置与账号",
                        tint = Color.White.copy(alpha = 0.85f),
                    )
                }
                IconButton(onClick = onToggleImmersive) {
                    Icon(
                        imageVector = if (state.immersiveMode) {
                            Icons.Rounded.FullscreenExit
                        } else {
                            Icons.Rounded.Fullscreen
                        },
                        contentDescription = if (state.immersiveMode) "退出沉浸" else "沉浸模式",
                        tint = if (state.immersiveMode) AccentCyan else Color.White.copy(alpha = 0.85f),
                    )
                }
                // Compact AI entry always available; large promo card is hidden while playing.
                TextButton(onClick = onAi) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFFFFF0B8),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("AI")
                }
                // Hide login CTA once the session is active — only show when not logged in.
                if (!state.loginStatus.loggedIn) {
                    Button(
                        onClick = onLogin,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("登录")
                    }
                }
                TextButton(onClick = onLibrary, enabled = state.loginStatus.loggedIn) {
                    Text("歌单")
                }
            }
            if (showSearch) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = {
                            Text("搜索网易云歌曲", color = Color.White.copy(alpha = 0.42f))
                        },
                    )
                    Button(onClick = onSearch, shape = RoundedCornerShape(8.dp)) {
                        if (state.searching) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("搜索")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeDiscoverSection(
    state: MineradioUiState,
    onAi: () -> Unit,
    onDailyPlay: () -> Unit,
    onDailyList: () -> Unit,
    onPrivateRadio: () -> Unit,
    onWeatherRadio: () -> Unit,
    onRefreshDiscover: () -> Unit,
    onRefreshWeather: () -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onPlayRecent: (ListenRecord) -> Unit,
    onDismissGuide: () -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val weather = state.weatherRadio.weather
    val weatherSub = buildString {
        if (weather.locationName.isNotBlank()) append(weather.locationName)
        weather.temperature?.let {
            if (isNotEmpty()) append(" · ")
            append("${it.toInt()}°")
        }
        if (weather.label.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append(weather.label)
        }
        if (isEmpty()) append(weather.moodTagline.ifBlank { "根据天气挑几首合适的歌" })
    }
    val dailyCover = state.homeDiscover.dailySongs.firstOrNull()?.cover.orEmpty()
    val privateCover = state.homeDiscover.privateFmSongs.firstOrNull()?.cover
        ?: state.homeDiscover.dailySongs.getOrNull(1)?.cover
        ?: dailyCover
    val weatherCover = state.weatherRadio.songs.firstOrNull()?.cover.orEmpty()
    val dailySub = when {
        !state.loginStatus.loggedIn -> "登录后同步你的今日歌曲"
        state.homeDiscover.loading -> "正在同步今日推荐…"
        state.homeDiscover.dailySongs.isNotEmpty() -> {
            val first = state.homeDiscover.dailySongs.first()
            "${first.name} · ${state.homeDiscover.dailySongs.size} 首"
        }
        else -> "点击播放今日队列"
    }
    val privateSub = when {
        !state.loginStatus.loggedIn -> "登录后从推荐里开播"
        state.homeDiscover.privateFmSongs.isNotEmpty() -> "私人 FM · ${state.homeDiscover.privateFmSongs.size} 首"
        state.homeDiscover.dailySongs.isNotEmpty() -> "用今日推荐继续听"
        else -> "从你的推荐和歌单里开播"
    }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (onClose != null || state.currentSong != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xC51B2024),
            ) {
                Row(
                    Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("发现页", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            if (state.currentSong != null) {
                                "后台播放中 · 点右上角收起可看歌词舞台"
                            } else {
                                "选一张卡片开播"
                            },
                            color = Color.White.copy(alpha = 0.55f),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    if (onClose != null) {
                        TextButton(onClick = onClose) {
                            Text("收起", color = AccentCyan)
                        }
                    }
                }
            }
        }

        if (state.homeGuideVisible) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xC51B2024),
            ) {
                Row(
                    Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("使用提示", color = Color(0xFFFFF0B8), fontWeight = FontWeight.Bold)
                        Text(
                            "每日推荐与私人电台需登录；天气电台无需登录。播放后点左上角「发现」可随时回来。",
                            color = Color.White.copy(alpha = 0.58f),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    IconButton(onClick = onDismissGuide) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭提示", tint = Color.White.copy(alpha = 0.7f))
                    }
                }
            }
        }

        AiRecommendationCard(onClick = onAi)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            DiscoverActionCard(
                title = "每日推荐",
                subtitle = dailySub,
                cover = dailyCover,
                icon = Icons.Rounded.Today,
                accent = Color(0xFFFFF0B8),
                onClick = onDailyPlay,
                onLongClick = onDailyList,
                loading = state.homeDiscover.loading,
                modifier = Modifier.weight(1f),
            )
            DiscoverActionCard(
                title = "私人电台",
                subtitle = privateSub,
                cover = privateCover,
                icon = Icons.Rounded.Radio,
                accent = Color(0xFF9CFFDF),
                onClick = onPrivateRadio,
                loading = state.homeDiscover.loading,
                modifier = Modifier.weight(1f),
            )
        }

        DiscoverActionCard(
            title = weather.moodTitle.ifBlank { "天气电台" },
            subtitle = weatherSub,
            cover = weatherCover,
            icon = Icons.Rounded.Cloud,
            accent = Color(0xFF7FD8FF),
            onClick = onWeatherRadio,
            loading = state.weatherRadio.loading,
            modifier = Modifier.fillMaxWidth(),
        )

        if (state.loginStatus.loggedIn) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("发现", color = Color.White.copy(alpha = 0.72f), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onRefreshDiscover) {
                    Text(if (state.homeDiscover.loading) "同步中" else "刷新", color = AccentCyan)
                }
            }
            state.homeDiscover.error?.let {
                Text(it, color = Color(0xFFFFA3AD), style = MaterialTheme.typography.labelMedium)
            }
        } else {
            Text(
                "登录后可同步每日推荐、私人电台与推荐歌单",
                color = Color.White.copy(alpha = 0.48f),
                style = MaterialTheme.typography.labelMedium,
            )
        }

        if (state.homeDiscover.recommendPlaylists.isNotEmpty()) {
            Text("推荐歌单", color = Color.White, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                state.homeDiscover.recommendPlaylists.forEach { playlist ->
                    Surface(
                        modifier = Modifier
                            .width(112.dp)
                            .clickable { onOpenPlaylist(playlist) },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xB01B2024),
                    ) {
                        Column(Modifier.padding(8.dp)) {
                            AsyncImage(
                                model = playlist.cover,
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(96.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                playlist.name,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }

        if (state.recentPlays.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("最近播放", color = Color.White, fontWeight = FontWeight.Bold)
            }
            state.recentPlays.take(8).forEach { record ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onPlayRecent(record) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = record.cover,
                        contentDescription = null,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(record.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(record.artist, color = Color.White.copy(alpha = 0.52f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "播放", tint = Color(0xFF9CFFDF))
                }
            }
        }

        if (state.weatherRadio.error != null && state.weatherRadio.songs.isEmpty()) {
            TextButton(onClick = onRefreshWeather) {
                Text("重试天气电台", color = AccentCyan)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DiscoverActionCard(
    title: String,
    subtitle: String,
    cover: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    loading: Boolean = false,
) {
    Surface(
        modifier = modifier
            .height(112.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xC51B2024),
    ) {
        Box(Modifier.fillMaxSize()) {
            if (cover.isNotBlank()) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(96.dp)
                        .padding(end = 4.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop,
                    alpha = 0.42f,
                )
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (loading) {
                        Spacer(Modifier.width(8.dp))
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = accent)
                    }
                }
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.62f),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onLongClick != null) {
                    Text("长按查看列表", color = accent.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun AiRecommendationCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xC51B2024),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFFFFF0B8), modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("DeepSeek 推荐", color = Color.White, fontWeight = FontWeight.Bold)
                Text("读取红心歌单，生成你的私人新歌", color = Color.White.copy(alpha = 0.58f), style = MaterialTheme.typography.labelMedium)
            }
            Text("进入", color = Color(0xFF9CFFDF), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun OverlayBackButton(
    onBack: () -> Unit,
    label: String = "返回",
    contentDescription: String = "返回",
) {
    TextButton(
        onClick = onBack,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Icon(
            Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = contentDescription,
            tint = AccentCyan,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(2.dp))
        Text(label, color = AccentCyan, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SearchResults(
    state: MineradioUiState,
    onPlay: (Song) -> Unit,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onPlayNext: (Song) -> Unit,
    onAppend: (Song) -> Unit,
    onCollect: (Song) -> Unit,
    onLike: (Song) -> Unit,
    onDetail: (Song) -> Unit,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val title = state.query.trim().ifBlank {
        if (state.searching) "加载中…" else "歌曲列表"
    }
    val subtitle = when {
        state.searching && state.results.isEmpty() -> "正在拉取曲目…"
        state.resultsFromLibrary -> "我的歌单 · ${state.results.size} 首"
        state.results.isNotEmpty() -> "${state.results.size} 首 · 点返回可回到上一层"
        else -> ""
    }
    Surface(
        modifier = modifier.height(320.dp),
        shape = RoundedCornerShape(8.dp),
        color = Color(0xB006080C),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 4.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OverlayBackButton(onBack = onBack, contentDescription = "返回上一层")
                Column(Modifier.weight(1f).padding(end = 4.dp)) {
                    Text(
                        title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            subtitle,
                            color = Color.White.copy(alpha = 0.52f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                if (state.searching) {
                    CircularProgressIndicator(
                        Modifier
                            .padding(end = 8.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                        color = AccentCyan,
                    )
                }
            }
            if (state.results.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onPlayAll) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("播放全部")
                    }
                    TextButton(onClick = onShufflePlay) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("随机播放")
                    }
                }
            }
            if (state.results.isEmpty() && state.searching) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp, color = AccentCyan)
                        Spacer(Modifier.height(10.dp))
                        Text("正在加载歌单…", color = Color.White.copy(alpha = 0.6f))
                    }
                }
            } else {
                LazyColumn(Modifier.padding(vertical = 2.dp).weight(1f, fill = false)) {
                    items(state.results, key = { it.provider + it.id }) { song ->
                        SongActionRow(
                            song = song,
                            liked = state.likedSongIds.contains(song.id),
                            onPlay = { onPlay(song) },
                            onPlayNext = { onPlayNext(song) },
                            onAppend = { onAppend(song) },
                            onCollect = { onCollect(song) },
                            onLike = { onLike(song) },
                            onDetail = { onDetail(song) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SongActionRow(
    song: Song,
    liked: Boolean,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAppend: () -> Unit,
    onCollect: () -> Unit,
    onLike: () -> Unit,
    onDetail: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = song.cover,
            contentDescription = null,
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(song.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Text(song.artist, color = Color.White.copy(alpha = 0.52f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) {
            trailing()
        } else {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = Color.White.copy(alpha = 0.75f))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("下一首播放") }, onClick = { menuOpen = false; onPlayNext() })
                    DropdownMenuItem(text = { Text("加入队列") }, onClick = { menuOpen = false; onAppend() })
                    DropdownMenuItem(text = { Text(if (liked) "取消红心" else "红心喜欢") }, onClick = { menuOpen = false; onLike() })
                    DropdownMenuItem(text = { Text("收藏到歌单") }, onClick = { menuOpen = false; onCollect() })
                    DropdownMenuItem(text = { Text("歌曲详情") }, onClick = { menuOpen = false; onDetail() })
                }
            }
        }
    }
}

@Composable
private fun PlaylistPanel(
    state: MineradioUiState,
    onOpen: (Playlist) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.height(280.dp),
        shape = RoundedCornerShape(8.dp),
        color = Color(0xB006080C),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 2.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OverlayBackButton(onBack = onBack, contentDescription = "返回主页")
                Column(Modifier.weight(1f)) {
                    Text("我的歌单", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(
                        if (state.libraryLoading) "同步中…" else "${state.playlists.size} 个歌单",
                        color = Color.White.copy(alpha = 0.52f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                if (state.libraryLoading) {
                    CircularProgressIndicator(
                        Modifier
                            .padding(end = 8.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                        color = AccentCyan,
                    )
                }
            }
            LazyColumn(Modifier.padding(vertical = 2.dp)) {
                items(state.playlists, key = { it.id }) { playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(playlist) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = playlist.cover,
                            contentDescription = null,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(playlist.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            Text("${playlist.trackCount} 首", color = Color.White.copy(alpha = 0.52f), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerDock(
    state: MineradioUiState,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onMode: () -> Unit,
    onLike: () -> Unit,
    onCollect: () -> Unit,
    onQueue: () -> Unit,
    onCoverClick: () -> Unit,
    onDetail: () -> Unit,
    onDetailSong: (Song) -> Unit,
    onPlayIndex: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onLikeSong: (Song) -> Unit,
    onCollectSong: (Song) -> Unit,
    onQuality: (String) -> Unit,
    onToggleImmersive: () -> Unit,
    onVisual: () -> Unit,
    onCloseQueue: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val song = state.currentSong
    var qualityMenuOpen by remember { mutableStateOf(false) }
    var volumeOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val drawerMaxHeight = (configuration.screenHeightDp * 0.46f).dp.coerceIn(220.dp, 420.dp)
    val audioManager = remember(context) {
        context.getSystemService(AudioManager::class.java)
    }
    var volume by remember {
        mutableStateOf(
            audioManager?.let { am ->
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
            } ?: 0.5f,
        )
    }
    val preferred = AudioQuality.fromApiLevel(state.preferredQuality)
    val resolvedLabel = state.playback.quality.takeIf { it.isNotBlank() }?.let {
        AudioQuality.shortLabelOf(it)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(state.queueOpen, state.queueIndex) {
        if (state.queueOpen && state.queueIndex >= 0) {
            runCatching { listState.animateScrollToItem(state.queueIndex.coerceAtMost(state.queue.lastIndex)) }
        }
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (compact && !state.queueOpen) 18.dp else 16.dp),
        color = if (compact && !state.queueOpen) Color(0xD00A0E14) else Color(0xF20A0E14),
    ) {
        Column {
            // Queue drawer grows upward from the dock (parent is bottom-aligned).
            AnimatedVisibility(
                visible = state.queueOpen,
                enter = expandVertically(
                    expandFrom = Alignment.Bottom,
                    animationSpec = tween(260),
                ) + fadeIn(tween(180)),
                exit = shrinkVertically(
                    shrinkTowards = Alignment.Bottom,
                    animationSpec = tween(220),
                ) + fadeOut(tween(140)),
            ) {
                QueueDrawerContent(
                    state = state,
                    listState = listState,
                    maxHeight = drawerMaxHeight,
                    onClose = onCloseQueue,
                    onPlayIndex = onPlayIndex,
                    onRemove = onRemoveFromQueue,
                    onLike = onLikeSong,
                    onDetail = onDetailSong,
                )
            }
            Column(
                Modifier.padding(horizontal = 12.dp, vertical = if (compact && !state.queueOpen) 10.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!compact || state.queueOpen) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = song?.cover,
                            contentDescription = "打开播放队列",
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .combinedClickable(
                                    enabled = song != null,
                                    onClick = onCoverClick,
                                    onLongClick = onDetail,
                                ),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(
                            Modifier
                                .weight(1f)
                                .combinedClickable(
                                    enabled = song != null,
                                    onClick = onCoverClick,
                                    onLongClick = onDetail,
                                ),
                        ) {
                            Text(song?.name ?: "Jesen'MUSIC", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                            Text(song?.artist ?: "搜索一首歌开始", color = Color.White.copy(alpha = 0.58f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val detail = buildString {
                                val qShow = resolvedLabel ?: preferred.shortLabel
                                if (qShow.isNotBlank()) append(qShow)
                                if (state.playback.trial) append(if (isBlank()) "试听片段" else " · 试听片段")
                                if (state.queue.isNotEmpty() && state.queueIndex >= 0) {
                                    val pos = "队列 ${state.queueIndex + 1}/${state.queue.size}"
                                    append(if (isBlank()) pos else " · $pos")
                                }
                                if (state.queue.isNotEmpty()) {
                                    append(if (isBlank()) "轻触展开" else " · 轻触展开")
                                }
                            }
                            if (detail.isNotBlank()) {
                                Text(
                                    detail,
                                    color = if (state.playback.trial) Color(0xFFF4D28A) else Color(0xFFFFF0B8),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        IconButton(onClick = onLike, enabled = song != null && !state.likeBusy) {
                            Icon(
                                imageVector = if (state.currentSongLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (state.currentSongLiked) "取消红心" else "红心喜欢",
                                tint = if (state.currentSongLiked) Color(0xFFFF5367) else Color.White,
                            )
                        }
                        IconButton(onClick = onCollect, enabled = song != null) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "收藏到歌单", tint = Color.White)
                        }
                        IconButton(onClick = onQueue) {
                            Icon(
                                if (state.queueOpen) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = if (state.queueOpen) "收起队列" else "播放队列",
                                tint = if (state.queueOpen) AccentCyan else Color.White,
                            )
                        }
                    }
                } else {
                    Text(
                        song?.name ?: "Jesen'MUSIC",
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = song != null, onClick = onCoverClick),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMode) {
                        val icon = when (state.playbackMode) {
                            PlaybackMode.SEQUENTIAL -> Icons.Rounded.Repeat
                            PlaybackMode.SHUFFLE -> Icons.Rounded.Shuffle
                            PlaybackMode.REPEAT_ONE -> Icons.Rounded.RepeatOne
                        }
                        Icon(icon, contentDescription = state.playbackMode.label, tint = Color(0xFF9CFFDF))
                    }
                    Box {
                        TextButton(
                            onClick = { qualityMenuOpen = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                preferred.shortLabel,
                                color = Color(0xFFEAF2FF),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        DropdownMenu(
                            expanded = qualityMenuOpen,
                            onDismissRequest = { qualityMenuOpen = false },
                        ) {
                            AudioQuality.entries.forEach { q ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                q.fullLabel,
                                                color = if (q == preferred) AccentCyan else Color.White,
                                                fontWeight = if (q == preferred) FontWeight.Bold else FontWeight.Normal,
                                            )
                                            Text(q.hint, color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall)
                                        }
                                    },
                                    onClick = {
                                        qualityMenuOpen = false
                                        onQuality(q.apiLevel)
                                    },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onPrevious, enabled = song != null) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = Color.White)
                    }
                    IconButton(onClick = onPlayPause, enabled = song != null) {
                        Icon(
                            imageVector = if (state.playback.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "播放",
                            tint = Color.White,
                        )
                    }
                    IconButton(onClick = onNext, enabled = song != null && state.canSkipNext) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    if (!compact || state.queueOpen) {
                        Box {
                            IconButton(onClick = { volumeOpen = !volumeOpen }) {
                                Icon(Icons.Rounded.VolumeUp, contentDescription = "音量", tint = Color.White.copy(alpha = 0.9f))
                            }
                            DropdownMenu(
                                expanded = volumeOpen,
                                onDismissRequest = { volumeOpen = false },
                            ) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).width(180.dp)) {
                                    Text("媒体音量", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                                    Slider(
                                        value = volume,
                                        onValueChange = { v ->
                                            volume = v
                                            audioManager?.let { am ->
                                                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                                am.setStreamVolume(
                                                    AudioManager.STREAM_MUSIC,
                                                    (v * max).toInt().coerceIn(0, max),
                                                    0,
                                                )
                                            }
                                        },
                                    )
                                    Text(
                                        "与系统媒体音量同步",
                                        color = Color.White.copy(alpha = 0.45f),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                        IconButton(onClick = onVisual) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = "视觉控制台",
                                tint = if (state.visualConsoleOpen) AccentCyan else Color.White,
                            )
                        }
                        IconButton(onClick = onToggleImmersive) {
                            Icon(
                                imageVector = if (state.immersiveMode) {
                                    Icons.Rounded.FullscreenExit
                                } else {
                                    Icons.Rounded.Fullscreen
                                },
                                contentDescription = if (state.immersiveMode) "退出沉浸" else "沉浸模式",
                                tint = if (state.immersiveMode) AccentCyan else Color.White,
                            )
                        }
                    } else {
                        IconButton(onClick = onVisual) {
                            Icon(
                                Icons.Rounded.Palette,
                                contentDescription = "视觉控制台",
                                tint = if (state.visualConsoleOpen) AccentCyan else Color.White.copy(alpha = 0.9f),
                            )
                        }
                    }
                }
                val progress = if (state.playback.duration > 0f) {
                    (state.playback.time / state.playback.duration).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Slider(
                    value = progress,
                    onValueChange = onSeek,
                    enabled = state.playback.duration > 0f,
                )
                if (!compact || state.queueOpen) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(state.playback.time), color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall)
                        Text(formatTime(state.playback.duration), color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.labelSmall)
                    }
                }
                (state.playbackError ?: state.error)?.let {
                    LinearProgressIndicator(
                        progress = { 1f },
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFFFF5367),
                        trackColor = Color.Transparent,
                    )
                    Text(it, color = Color(0xFFFFA3AD), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun TrialNoticeBanner(
    message: String,
    trial: Boolean,
    onDismiss: () -> Unit,
    onLogin: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xE01C1610),
        border = BorderStroke(1.dp, Color(0x66F4D28A)),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Info,
                contentDescription = null,
                tint = Color(0xFFF4D28A),
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (trial) "试听限制" else "播放提示",
                    color = Color(0xFFF4D28A),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    message,
                    color = Color.White.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onLogin != null) {
                TextButton(onClick = onLogin, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("登录", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "关闭提示", tint = Color.White.copy(alpha = 0.55f))
            }
        }
    }
}

@Composable
private fun QueueDrawerContent(
    state: MineradioUiState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    maxHeight: androidx.compose.ui.unit.Dp,
    onClose: () -> Unit,
    onPlayIndex: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onLike: (Song) -> Unit,
    onDetail: (Song) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight),
    ) {
        // Drawer handle
        Box(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClose)
                .padding(top = 10.dp, bottom = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.28f)),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, end = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OverlayBackButton(onBack = onClose, contentDescription = "收起队列")
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                "播放队列 ${if (state.queueIndex >= 0) "${state.queueIndex + 1}/" else ""}${state.queue.size}",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "收起队列", tint = Color.White.copy(alpha = 0.85f))
            }
        }
        if (state.queue.isEmpty()) {
            Text(
                "队列为空，从搜索或歌单点播后会显示在这里",
                color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.padding(16.dp),
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = maxHeight - 56.dp),
            ) {
                items(state.queue.size, key = { i -> "${state.queue[i].provider}-${state.queue[i].id}-$i" }) { index ->
                    val song = state.queue[index]
                    val current = index == state.queueIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (current) Color(0x3322E0C0) else Color.Transparent)
                            .clickable { onPlayIndex(index) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = song.cover,
                            contentDescription = null,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                song.name,
                                color = if (current) AccentCyan else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold,
                            )
                            Text(song.artist, color = Color.White.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onLike(song) }) {
                            Icon(
                                if (state.likedSongIds.contains(song.id)) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "红心",
                                tint = if (state.likedSongIds.contains(song.id)) Color(0xFFFF5367) else Color.White.copy(alpha = 0.7f),
                            )
                        }
                        IconButton(onClick = { onDetail(song) }) {
                            Icon(Icons.Rounded.Info, contentDescription = "详情", tint = Color.White.copy(alpha = 0.7f))
                        }
                        IconButton(onClick = { onRemove(index) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "移除", tint = Color.White.copy(alpha = 0.7f))
                        }
                    }
                }
            }
        }
        // Divider between drawer list and dock controls
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.08f)),
        )
    }
}

@Composable
private fun CollectSheet(
    state: MineradioUiState,
    song: Song,
    onClose: () -> Unit,
    onSelect: (Playlist) -> Unit,
    onNewNameChange: (String) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.height(360.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xF60A0E14),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OverlayBackButton(onBack = onClose, contentDescription = "关闭收藏")
                Column(Modifier.weight(1f)) {
                    Text("收藏到歌单", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("${song.name} · ${song.artist}", color = Color.White.copy(alpha = 0.55f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.collectNewName,
                    onValueChange = onNewNameChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("新建歌单名称") },
                )
                Button(onClick = onCreate, enabled = !state.collectLoading) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("新建")
                }
            }
            if (state.collectLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            LazyColumn(Modifier.weight(1f, fill = true)) {
                items(state.collectPlaylists, key = { it.id }) { playlist ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !state.collectLoading) { onSelect(playlist) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = playlist.cover,
                            contentDescription = null,
                            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(playlist.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${playlist.trackCount} 首", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackDetailSheet(
    state: MineradioUiState,
    song: Song,
    onClose: () -> Unit,
    onPlay: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAppend: (Song) -> Unit,
    onLike: (Song) -> Unit,
    onCollect: (Song) -> Unit,
    onPlayArtistTrack: (Song) -> Unit,
    modifier: Modifier = Modifier,
) {
    val liked = state.likedSongIds.contains(song.id)
    Surface(
        modifier = modifier.height(420.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xF60A0E14),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                OverlayBackButton(onBack = onClose, contentDescription = "关闭歌曲详情")
            }
            Row(verticalAlignment = Alignment.Top) {
                AsyncImage(
                    model = song.cover,
                    contentDescription = null,
                    modifier = Modifier.size(88.dp).clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = Color.White.copy(alpha = 0.65f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { onLike(song) }) {
                            Icon(
                                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "红心",
                                tint = if (liked) Color(0xFFFF5367) else Color.White,
                            )
                        }
                        IconButton(onClick = { onCollect(song) }) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "收藏", tint = Color.White)
                        }
                        IconButton(onClick = { onPlayNext(song) }) {
                            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = "下一首播放", tint = Color.White)
                        }
                        IconButton(onClick = { onAppend(song) }) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = "加入队列", tint = Color.White)
                        }
                    }
                }
            }
            Button(onClick = { onPlay(song) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("立即播放")
            }
            Text("歌手相关曲目", color = Color.White.copy(alpha = 0.75f), fontWeight = FontWeight.SemiBold)
            if (state.detailLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            LazyColumn(Modifier.weight(1f, fill = true)) {
                items(state.artistTracks, key = { it.provider + it.id }) { track ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPlayArtistTrack(track) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = track.cover,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = Color.White.copy(alpha = 0.5f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsPage(
    state: MineradioUiState,
    notificationsGranted: Boolean,
    onBack: () -> Unit,
    onAccount: () -> Unit,
    onLogout: () -> Unit,
    onRequestNotifications: () -> Unit,
    onQuality: (String) -> Unit,
    onSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onVisualPreset: (VisualPreset) -> Unit,
    onVisualQuality: (VisualQuality) -> Unit,
    onAiKeyChange: (String) -> Unit,
    onAiModelChange: (String) -> Unit,
    onSaveAi: () -> Unit,
    onClearAi: () -> Unit,
    onClearCache: () -> Unit,
) {
    var nowEpochMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.sleepTimerEndEpochMs) {
        while (state.sleepTimerEndEpochMs > System.currentTimeMillis()) {
            nowEpochMs = System.currentTimeMillis()
            delay(1_000)
        }
        nowEpochMs = System.currentTimeMillis()
    }
    val sleepMinutes = if (state.sleepTimerEndEpochMs > nowEpochMs) {
        ((state.sleepTimerEndEpochMs - nowEpochMs + 59_999L) / 60_000L).toInt()
    } else 0

    SubPageScaffold(
        title = "设置与账号",
        subtitle = "系统能力、播放偏好与隐私配置",
        onBack = onBack,
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 190.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingsSection(Icons.Rounded.AccountCircle, "账号") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.loginStatus.avatar.isNotBlank()) {
                            AsyncImage(
                                model = state.loginStatus.avatar,
                                contentDescription = null,
                                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(27.dp)),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Icon(
                                Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.size(54.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (state.loginStatus.loggedIn) state.loginStatus.nickname.ifBlank { "网易云账号" }
                                else "尚未登录",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (state.loginStatus.loggedIn) "歌单、红心与每日推荐已同步" else "登录后同步网易云音乐资料",
                                color = Color.White.copy(alpha = 0.5f),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onAccount) {
                            Text(if (state.loginStatus.loggedIn) "管理账号" else "扫码登录")
                        }
                        if (state.loginStatus.loggedIn) TextButton(onClick = onLogout) { Text("退出登录") }
                    }
                }
            }

            item {
                SettingsSection(Icons.Rounded.Notifications, "通知与系统媒体") {
                    SettingsStatusRow(
                        title = "播放通知与锁屏控制",
                        detail = if (notificationsGranted) "已允许；可在锁屏、耳机和蓝牙设备控制播放" else "未授权；Android 13+ 可能不显示媒体通知",
                        active = notificationsGranted,
                    )
                    if (!notificationsGranted) Button(onClick = onRequestNotifications) { Text("允许通知") }
                    Text(
                        "音频焦点和拔出耳机自动暂停已启用。",
                        color = Color.White.copy(alpha = 0.45f),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            item {
                SettingsSection(Icons.Rounded.Timer, "播放与睡眠") {
                    Text("默认音质", color = Color.White.copy(alpha = 0.72f), fontWeight = FontWeight.SemiBold)
                    ChoiceStrip(
                        options = AudioQuality.entries.map { it.apiLevel to it.shortLabel },
                        selected = state.preferredQuality,
                        onSelect = onQuality,
                    )
                    Text(
                        if (sleepMinutes > 0) "睡眠定时：约 $sleepMinutes 分钟后暂停" else "睡眠定时器未开启",
                        color = if (sleepMinutes > 0) AccentCyan else Color.White.copy(alpha = 0.55f),
                    )
                    ChoiceStrip(
                        options = listOf("15" to "15 分钟", "30" to "30 分钟", "60" to "60 分钟", "90" to "90 分钟"),
                        selected = "",
                        onSelect = { onSleepTimer(it.toInt()) },
                    )
                    if (sleepMinutes > 0) TextButton(onClick = onCancelSleepTimer) { Text("关闭睡眠定时") }
                }
            }

            item {
                SettingsSection(Icons.Rounded.Palette, "视觉舞台") {
                    Text("视觉预设", color = Color.White.copy(alpha = 0.72f), fontWeight = FontWeight.SemiBold)
                    ChoiceStrip(
                        options = VisualPreset.entries.map { it.id to it.displayName },
                        selected = state.visualFx.preset.id,
                        onSelect = { id -> VisualPreset.fromId(id).let(onVisualPreset) },
                    )
                    Text("性能档位", color = Color.White.copy(alpha = 0.72f), fontWeight = FontWeight.SemiBold)
                    ChoiceStrip(
                        options = VisualQuality.entries.map { it.id to it.displayName },
                        selected = state.visualFx.quality.id,
                        onSelect = { id -> VisualQuality.fromId(id).let(onVisualQuality) },
                    )
                    Text(
                        "摄像头手势及更细的颜色、强度开关仍保留在首页视觉控制台。",
                        color = Color.White.copy(alpha = 0.45f),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            item {
                SettingsSection(Icons.Rounded.Security, "DeepSeek AI") {
                    SettingsStatusRow(
                        title = if (state.aiConfigured) "密钥已安全保存" else "尚未配置密钥",
                        detail = "密钥由 Android Keystore 加密，不会写入 APK",
                        active = state.aiConfigured,
                    )
                    OutlinedTextField(
                        value = state.aiApiKeyDraft,
                        onValueChange = onAiKeyChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("DeepSeek API Key") },
                        placeholder = { Text(if (state.aiConfigured) "留空可保留现有密钥" else "sk-…") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    OutlinedTextField(
                        value = state.aiModel,
                        onValueChange = onAiModelChange,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("模型") },
                        placeholder = { Text("deepseek-chat") },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onSaveAi) { Text("安全保存") }
                        if (state.aiConfigured) TextButton(onClick = onClearAi) { Text("清除") }
                    }
                }
            }

            item {
                SettingsSection(Icons.Rounded.Storage, "存储") {
                    SettingsStatusRow(
                        title = "临时缓存 ${formatBytes(state.cacheBytes)}",
                        detail = "仅清理图片、网络与分析临时文件，不会删除登录、歌单或设置",
                        active = state.cacheBytes > 0L,
                    )
                    Button(onClick = onClearCache, enabled = state.cacheBytes > 0L) { Text("清理缓存") }
                }
            }

            item {
                SettingsSection(Icons.Rounded.Home, "桌面小组件") {
                    Text(
                        "已提供 4×2 播放小组件，长按桌面空白处 → 小组件 → Mineradio，即可添加。支持上一首、播放/暂停和下一首。",
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            state.error?.let { message ->
                item { Text(message, color = Color(0xFFFFA3AD), modifier = Modifier.padding(6.dp)) }
            }
            item {
                Text(
                    "Mineradio v${BuildConfig.VERSION_NAME}",
                    color = Color.White.copy(alpha = 0.32f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSection(icon: ImageVector, title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xCC101419),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f)),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, color = Color.White, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun SettingsStatusRow(title: String, detail: String, active: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Color.White.copy(alpha = 0.48f), style = MaterialTheme.typography.labelMedium)
        }
        Switch(checked = active, onCheckedChange = null)
    }
}

@Composable
private fun ChoiceStrip(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            if (value == selected) Button(onClick = { onSelect(value) }) { Text(label) }
            else TextButton(onClick = { onSelect(value) }) { Text(label) }
        }
    }
}

@Composable
private fun LoginPage(
    state: MineradioUiState,
    onBack: () -> Unit,
    onRefreshQr: () -> Unit,
    onLogout: () -> Unit,
) {
    SubPageScaffold(
        title = "网易云登录",
        subtitle = if (state.loginStatus.loggedIn) "账号已连接" else "扫码登录网易云",
        onBack = onBack,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            if (state.loginStatus.loggedIn) {
                AsyncImage(
                    model = state.loginStatus.avatar,
                    contentDescription = null,
                    modifier = Modifier.size(92.dp).clip(RoundedCornerShape(46.dp)),
                    contentScale = ContentScale.Crop,
                )
                Text(
                    state.loginStatus.nickname.ifBlank { "已登录" },
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text("网易云账号已连接", color = AccentCyan)
                Text(
                    "移动端目前仅支持网易云账号（无 QQ 双账号胶囊）",
                    color = Color.White.copy(alpha = 0.45f),
                    style = MaterialTheme.typography.labelMedium,
                )
                Button(onClick = onLogout) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("退出登录")
                }
            } else {
                DataUriImage(state.loginQr?.imageDataUri.orEmpty(), Modifier.size(230.dp))
                Text("使用网易云音乐扫码并确认", color = Color.White.copy(alpha = 0.72f))
                TextButton(onClick = onRefreshQr) { Text("刷新二维码") }
            }
            state.error?.let { Text(it, color = Color(0xFFFFA3AD)) }
            state.statusMessage?.let { Text(it, color = AccentCyan) }
        }
    }
}

@Composable
private fun AiRecommendationsPage(
    state: MineradioUiState,
    onBack: () -> Unit,
    onGenerate: () -> Unit,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onPlay: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAppend: (Song) -> Unit,
    onCollect: (Song) -> Unit,
    onLike: (Song) -> Unit,
) {
    SubPageScaffold(
        title = "DeepSeek 推荐",
        subtitle = state.aiStage.ifBlank { "根据红心歌曲发现新音乐" },
        onBack = onBack,
        actions = {
            TextButton(onClick = onGenerate, enabled = !state.aiLoading) {
                Text(if (state.aiRecommendations.isEmpty()) "生成" else "重新生成")
            }
        },
    ) {
        if (state.aiLoading) {
            LinearProgressIndicator(
                progress = { state.aiProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
            )
        }
        if (state.aiRecommendations.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = onPlayAll) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("播放全部")
                }
                Button(onClick = onShufflePlay) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("随机播放")
                }
            }
        } else if (!state.aiLoading && state.error == null) {
            Text(
                "点右上角「生成」创建推荐，结果会保留，再次进入不会自动重新生成",
                color = Color.White.copy(alpha = 0.55f),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
            )
        }
        state.error?.let {
            Text(it, color = Color(0xFFFFA3AD), modifier = Modifier.padding(18.dp))
        }
        LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 190.dp)) {
            // Index is part of the key: two AI lines can resolve to the same NetEase id.
            items(
                count = state.aiRecommendations.size,
                key = { index ->
                    val song = state.aiRecommendations[index]
                    "ai-$index-${song.provider}-${song.id}"
                },
            ) { index ->
                val song = state.aiRecommendations[index]
                Column(Modifier.fillMaxWidth()) {
                    SongActionRow(
                        song = song,
                        liked = state.likedSongIds.contains(song.id),
                        onPlay = { onPlay(song) },
                        onPlayNext = { onPlayNext(song) },
                        onAppend = { onAppend(song) },
                        onCollect = { onCollect(song) },
                        onLike = { onLike(song) },
                        onDetail = { onPlay(song) },
                    )
                    if (song.recommendationReason.isNotBlank()) {
                        Text(
                            song.recommendationReason,
                            color = Color(0xFFFFF0B8).copy(alpha = 0.82f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 66.dp, end = 12.dp, bottom = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DataUriImage(dataUri: String, modifier: Modifier = Modifier) {
    val bitmap = androidx.compose.runtime.remember(dataUri) {
        val base64 = dataUri.substringAfter("base64,", "")
        runCatching {
            val bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT)
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), contentDescription = null, modifier = modifier)
    } else {
        Box(modifier.background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

private fun formatTime(seconds: Float): String {
    val total = seconds.toInt().coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

private fun notificationPermissionGranted(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED

private fun formatBytes(bytes: Long): String = when {
    bytes < 1_024L -> "$bytes B"
    bytes < 1_024L * 1_024L -> "%.1f KB".format(bytes / 1_024.0)
    bytes < 1_024L * 1_024L * 1_024L -> "%.1f MB".format(bytes / (1_024.0 * 1_024.0))
    else -> "%.2f GB".format(bytes / (1_024.0 * 1_024.0 * 1_024.0))
}
