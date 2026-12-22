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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import coil.request.ImageRequest
import coil.size.Precision
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.mineradio.android.player.showStage
import com.mineradio.android.data.MineradioApi.Companion.normalizeImageUrl
import com.mineradio.android.data.Playlist
import com.mineradio.android.data.Song
import com.mineradio.android.player.AudioQuality
import com.mineradio.android.player.MineradioUiState
import com.mineradio.android.player.MineradioViewModel
import com.mineradio.android.player.AppPage
import com.mineradio.android.player.PlaybackMode
import com.mineradio.android.data.RhythmMode
import com.mineradio.android.ui.LyricsStage
import com.mineradio.android.ui.MineradioTheme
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
    val context = LocalContext.current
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

    // Android system / side-swipe back: every secondary layer is handled in ViewModel.handleBackPress.
    val systemBackEnabled = state.page != AppPage.HOME ||
        state.trackDetailSong != null ||
        state.collectSong != null ||
        state.queueOpen ||
        state.libraryOpen ||
        state.results.isNotEmpty() ||
        state.searching ||
        state.discoverOpen
    BackHandler(enabled = systemBackEnabled) { viewModel.handleBackPress() }

    // Auto-dismiss short status toasts.
    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) {
            delay(2400)
            viewModel.dismissStatusMessage()
        }
    }

    // Immersive: soft-hide chrome after idle while on pure main stage + playing.
    val pureStage = state.showStage &&
        !state.queueOpen &&
        state.collectSong == null &&
        state.trackDetailSong == null
    LaunchedEffect(
        state.immersiveMode,
        state.controlsVisible,
        state.playback.playing,
        pureStage,
        state.currentSong?.id,
        state.queueOpen,
        state.collectSong,
        state.trackDetailSong,
    ) {
        if (state.immersiveMode && state.controlsVisible && state.playback.playing && pureStage) {
            delay(3_600)
            viewModel.hideControlsIfImmersive()
        }
    }

    val showChrome = state.controlsVisible || !state.immersiveMode || !pureStage || state.playbackError != null

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (state.showStage) LyricsStage(state = state, modifier = Modifier.fillMaxSize())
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
            AppPage.HOME -> when {
                state.discoverOpen -> DiscoverPage(state, viewModel)
                state.currentSong == null -> ListeningHome(state, viewModel)
                else -> AnimatedVisibility(
                    visible = showChrome,
                    enter = fadeIn() + slideInVertically { -it / 3 },
                    exit = fadeOut() + slideOutVertically { -it / 3 },
                    modifier = Modifier.align(Alignment.TopCenter),
                ) { StageToolbar(state, viewModel) }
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
                    onRhythmMode = viewModel::setRhythmMode,
                    onAiKeyChange = viewModel::setAiApiKeyDraft,
                    onAiModelChange = viewModel::setAiModel,
                    onSaveAi = viewModel::saveAiConfig,
                    onClearAi = viewModel::clearAiConfig,
                    onClearCache = viewModel::clearAppCache,
                )
            }
        }
        // Trial / restriction / quality-downgrade banner (Win trial-banner equivalent).
        if (showChrome && state.playbackNotice != null && state.showStage) {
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
        if (showChrome && state.queueOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = viewModel::closeQueuePanel,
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
        AnimatedVisibility(
            visible = state.showStage && showChrome &&
                state.collectSong == null && state.trackDetailSong == null,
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
                onCloseQueue = viewModel::closeQueuePanel,
                compact = state.immersiveMode && pureStage,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(14.dp),
            )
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

@Composable
private fun coverRequest(url: String?, side: Dp): ImageRequest {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { side.roundToPx().coerceAtLeast(1) }
    return remember(context, url, pixels) {
        ImageRequest.Builder(context)
            .data(normalizeImageUrl(url).ifBlank { null })
            .size(pixels)
            .precision(Precision.EXACT)
            .build()
    }
}

@Composable
private fun ListeningHome(state: MineradioUiState, viewModel: MineradioViewModel) {
    Column(
        Modifier.fillMaxSize().background(Color(0xFF090D12))
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = viewModel::openLoginPage) {
                Icon(Icons.Rounded.AccountCircle, null, Modifier.size(21.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (state.loginStatus.loggedIn) "账号" else "登录")
            }
            IconButton(onClick = viewModel::openSettingsPage) {
                Icon(Icons.Rounded.Settings, "设置", tint = Color.White)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            item {
                Text(
                    "Jesen'MUSIC", color = Color.White, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            item { RadioCards(state, viewModel) }
            item {
                Surface(
                    color = AccentCyan,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = viewModel::openDiscover),
                ) {
                    Row(
                        Modifier.padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Explore, null, tint = Color.Black)
                        Spacer(Modifier.width(10.dp))
                        Text("发现音乐", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioCards(state: MineradioUiState, viewModel: MineradioViewModel) {
    val busy = state.homeDiscover.fmLoading || state.weatherRadio.loading
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RadioCard(
            Icons.Rounded.Radio, Color(0xFF9CFFDF), "私人电台",
            when {
                state.homeDiscover.fmLoading -> "选曲中…"
                !state.accountChecked -> "验证账号中…"
                state.loginStatus.loggedIn -> "为你选曲"
                else -> "登录后收听"
            },
            Modifier.weight(1f), !busy && state.accountChecked, viewModel::playPrivateRadio,
        )
        RadioCard(
            Icons.Rounded.Cloud, Color(0xFFADC9FF), "天气电台",
            when {
                state.weatherRadio.loading -> "选曲中…"
                state.weatherRadio.loaded -> state.weatherRadio.weather.moodTitle
                else -> "听此刻的天气"
            },
            Modifier.weight(1f), !busy, viewModel::playWeatherRadio,
        )
    }
}

@Composable
private fun RadioCard(
    icon: ImageVector, tint: Color, title: String, caption: String,
    modifier: Modifier, enabled: Boolean, onClick: () -> Unit,
) {
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(tint.copy(alpha = 0.10f))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        Icon(icon, null, Modifier.size(32.dp), tint = tint)
        Spacer(Modifier.height(24.dp))
        Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(caption, color = tint, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun StageToolbar(state: MineradioUiState, viewModel: MineradioViewModel) {
    Row(
        Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = viewModel::openDiscover) {
            Icon(Icons.Rounded.Explore, null, tint = AccentCyan)
            Spacer(Modifier.width(6.dp))
            Text("发现", color = Color.White)
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = viewModel::toggleImmersiveMode) {
            Icon(
                if (state.immersiveMode) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                if (state.immersiveMode) "退出沉浸" else "沉浸模式", tint = Color.White,
            )
        }
        IconButton(onClick = viewModel::openSettingsPage) {
            Icon(Icons.Rounded.Settings, "设置", tint = Color.White)
        }
    }
}

@Composable
private fun DiscoverPage(state: MineradioUiState, viewModel: MineradioViewModel) {
    val focus = LocalFocusManager.current
    val search = {
        focus.clearFocus(force = true)
        viewModel.search()
    }
    val panel = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(12.dp)
    when {
        state.libraryOpen -> PlaylistPanel(
            state = state, onOpen = viewModel::openPlaylist, onBack = viewModel::closeLibrary, modifier = panel,
        )
        state.searching || state.results.isNotEmpty() -> SearchResults(
            state = state,
            onPlay = { viewModel.play(it, state.results) },
            onPlayAll = viewModel::playAllResults,
            onShufflePlay = viewModel::shufflePlayResults,
            onPlayNext = viewModel::queuePlayNext,
            onAppend = viewModel::queueAppend,
            onCollect = viewModel::openCollect,
            onLike = viewModel::toggleLike,
            onDetail = viewModel::openTrackDetail,
            onBack = viewModel::clearHomeOverlays,
            modifier = panel,
        )
        else -> SubPageScaffold(
            title = "发现音乐",
            subtitle = "",
            onBack = viewModel::closeDiscover,
            actions = {
                IconButton(onClick = viewModel::openLoginPage) {
                    Icon(Icons.Rounded.AccountCircle, "网易云账号", tint = Color.White)
                }
            },
        ) {
            val home = state.homeDiscover
            LazyColumn(
                modifier = Modifier.fillMaxSize().navigationBarsPadding().imePadding(),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        placeholder = { Text("搜索歌曲或歌手") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search() }),
                        trailingIcon = {
                            IconButton(onClick = search) { Icon(Icons.Rounded.Search, "搜索") }
                        },
                    )
                }
                state.error?.let { message -> item { Text(message, color = Color(0xFFFFA3AD)) } }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        DiscoverLink(
                            Icons.Rounded.Today,
                            when {
                                home.dailyLoading -> "同步中…"
                                state.loginStatus.loggedIn && !home.dailyLoaded -> "重试每日推荐"
                                else -> "每日推荐"
                            },
                            viewModel::openDailyAsList,
                        )
                        DiscoverLink(Icons.AutoMirrored.Rounded.PlaylistPlay, "我的歌单", viewModel::loadPlaylists)
                        DiscoverLink(Icons.Rounded.AutoAwesome, "AI 推荐", viewModel::openAiPage)
                    }
                }
                if (state.currentSong != null) item { RadioCards(state, viewModel) }
                item { SectionTitle(Icons.AutoMirrored.Rounded.QueueMusic, "推荐歌单") }
                when {
                    !state.accountChecked || home.playlistsLoading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    !state.loginStatus.loggedIn -> item {
                        TextButton(onClick = viewModel::openLoginPage) { Text("登录网易云查看推荐歌单") }
                    }
                    !home.playlistsLoaded -> item {
                        TextButton(onClick = viewModel::retryDiscovery) { Text("重新加载推荐歌单") }
                    }
                    home.recommendPlaylists.isEmpty() -> item { Text("暂无推荐歌单", color = Color.Gray) }
                    else -> item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(home.recommendPlaylists, key = { it.id }) { playlist ->
                                Column(Modifier.width(112.dp).clickable { viewModel.openPlaylist(playlist) }) {
                                    AsyncImage(
                                        model = coverRequest(playlist.cover, 112.dp),
                                        contentDescription = null,
                                        modifier = Modifier.size(112.dp).clip(RoundedCornerShape(14.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        playlist.name, color = Color.White, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }
                item { SectionTitle(Icons.Rounded.History, "最近播放") }
                if (state.recentPlays.isEmpty()) item { Text("暂无播放记录", color = Color.Gray) }
                items(state.recentPlays, key = { it.provider + ":" + it.id }) { record ->
                    Row(
                        Modifier.fillMaxWidth().clickable { viewModel.playRecent(record) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = coverRequest(record.cover, 46.dp),
                            contentDescription = null,
                            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(record.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                record.artist, color = Color.LightGray, maxLines = 1,
                                style = MaterialTheme.typography.bodySmall, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(Icons.Rounded.PlayArrow, "播放", tint = AccentCyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverLink(icon: ImageVector, label: String, action: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = action).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = AccentCyan)
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun SectionTitle(icon: ImageVector, title: String) {
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = AccentCyan)
        Spacer(Modifier.width(8.dp))
        Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
        modifier = modifier,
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
                        Text("正在加载曲目…", color = Color.White.copy(alpha = 0.6f))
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
            model = coverRequest(song.cover, 46.dp),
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
        modifier = modifier,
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
                OverlayBackButton(onBack = onBack, contentDescription = "返回发现")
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
            state.error?.let { Text(it, color = Color(0xFFFFA3AD)) }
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
                            model = coverRequest(playlist.cover, 46.dp),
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
                            model = coverRequest(song?.cover, 54.dp),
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
                    IconButton(onClick = onPlayPause, enabled = song != null && !state.resolvingSong) {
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
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "音量", tint = Color.White.copy(alpha = 0.9f))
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
                            model = coverRequest(song.cover, 40.dp),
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
                            model = coverRequest(playlist.cover, 42.dp),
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
                    model = coverRequest(song.cover, 88.dp),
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
                            model = coverRequest(track.cover, 40.dp),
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
    onRhythmMode: (RhythmMode) -> Unit,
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
                                model = coverRequest(state.loginStatus.avatar, 54.dp),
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
                                if (state.loginStatus.loggedIn) "可同步歌单、红心与每日推荐" else "登录后同步网易云音乐资料",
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
                SettingsSection(Icons.Rounded.GraphicEq, "节拍律动") {
                    ChoiceStrip(
                        options = RhythmMode.entries.map { it.id to it.label },
                        selected = state.rhythmMode.id,
                        onSelect = { onRhythmMode(RhythmMode.fromId(it)) },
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
                    model = coverRequest(state.loginStatus.avatar, 92.dp),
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
            } else if (!state.accountChecked) {
                CircularProgressIndicator(color = AccentCyan)
                Text("正在验证网易云账号…", color = Color.LightGray)
            } else {
                DataUriImage(state.loginQr?.imageDataUri.orEmpty(), Modifier.size(230.dp))
                Text("使用网易云音乐扫码并确认", color = Color.White.copy(alpha = 0.72f))
                TextButton(onClick = onRefreshQr) { Text("刷新二维码") }
            }
            state.error?.let { Text(it, color = Color(0xFFFFA3AD)) }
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
