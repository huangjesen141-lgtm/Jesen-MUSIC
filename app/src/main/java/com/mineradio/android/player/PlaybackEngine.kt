package com.mineradio.android.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.mineradio.android.data.LyricLine
import com.mineradio.android.data.MineradioApi
import com.mineradio.android.data.Song
import com.mineradio.android.data.SongUrlInfo
import com.mineradio.android.lyrics.LyricParser
import com.mineradio.android.system.MineradioWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Process-scoped playback owner: queue + URL resolve + ExoPlayer media apply + end-of-track
 * auto-advance. Survives Activity/ViewModel [onCleared] so background audio still advances.
 *
 * Queue index is committed only after a playable URL is applied to the player (except explicit
 * [play] which sets the selected track as the intended current before resolve — on failure the
 * index still matches the user-selected song, which is intentional).
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
object PlaybackEngine {
    data class Snapshot(
        val queue: List<Song> = emptyList(),
        val queueIndex: Int = -1,
        val currentSong: Song? = null,
        val pendingSong: Song? = null,
        val songUrlInfo: SongUrlInfo? = null,
        val lyrics: List<LyricLine> = emptyList(),
        val error: String? = null,
        /** Preferred quality (user selection); may differ from resolved stream quality. */
        val quality: String = AudioQuality.DEFAULT.apiLevel,
        val canSkipNext: Boolean = false,
        val canSkipPrevious: Boolean = false,
        val playbackMode: PlaybackMode = PlaybackMode.SEQUENTIAL,
        /** Wall-clock deadline for the sleep timer; 0 means disabled. */
        val sleepTimerEndEpochMs: Long = 0L,
        /** One-shot notice (trial / quality downgrade); UI may surface as banner/toast. */
        val notice: String? = null,
    )

    interface Listener {
        fun onPlaybackSnapshot(snapshot: Snapshot)
        fun onTransportChanged()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val playQueue = PlayQueue()
    private val shuffleNavigator = ShuffleNavigator()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var quality: String = AudioQuality.DEFAULT.apiLevel

    private var playJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var suppressEndedAdvance = false
    private var listenerAttached = false
    private var prefsLoaded = false

    private var songUrlInfo: SongUrlInfo? = null
    private var lyrics: List<LyricLine> = emptyList()
    private var error: String? = null
    private var pendingSong: Song? = null
    private var playbackMode: PlaybackMode = PlaybackMode.SEQUENTIAL
    private var notice: String? = null
    private var sleepTimerEndEpochMs: Long = 0L

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) ensurePlaybackService()
            notifyTransport()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            notifyTransport()
            if (playbackState == Player.STATE_ENDED && !suppressEndedAdvance) {
                onTrackEnded()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            notifyTransport()
        }
    }

    fun player(context: Context): ExoPlayer {
        ensureInitialized(context)
        return PlayerHolder.getOrCreate(context.applicationContext)
    }

    fun ensureInitialized(context: Context) {
        val app = context.applicationContext
        appContext = app
        BeatMapHub.ensureInitialized(app)
        if (!prefsLoaded) {
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val savedMode = prefs.getString(KEY_MODE, PlaybackMode.SEQUENTIAL.name)
            playbackMode = runCatching { PlaybackMode.valueOf(savedMode.orEmpty()) }
                .getOrDefault(PlaybackMode.SEQUENTIAL)
            quality = AudioQuality.fromApiLevel(
                prefs.getString(KEY_QUALITY, AudioQuality.DEFAULT.apiLevel),
            ).apiLevel
            sleepTimerEndEpochMs = prefs.getLong(KEY_SLEEP_TIMER_END, 0L)
                .takeIf { it > System.currentTimeMillis() } ?: 0L
            prefsLoaded = true
            scheduleSleepTimer()
        }
        val p = PlayerHolder.getOrCreate(app)
        if (!listenerAttached) {
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            p.setHandleAudioBecomingNoisy(true)
            p.addListener(playerListener)
            listenerAttached = true
        }
    }

    fun addListener(listener: Listener) {
        listeners.addIfAbsent(listener)
        listener.onPlaybackSnapshot(snapshot())
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun setQuality(value: String) {
        val next = AudioQuality.fromApiLevel(value).apiLevel
        if (next == quality) return
        quality = next
        persistPrefs()
        publishSnapshot()
    }

    /**
     * Persist preferred quality and re-resolve the current track so the new ladder applies immediately.
     */
    fun setQualityAndReload(value: String) {
        val next = AudioQuality.fromApiLevel(value).apiLevel
        val changed = next != quality
        quality = next
        persistPrefs()
        if (!changed) {
            publishSnapshot()
            return
        }
        val index = playQueue.index
        val song = playQueue.current()
        if (index < 0 || song == null) {
            publishSnapshot()
            return
        }
        resolveAndApply(targetIndex = index, commitOnlyOnSuccess = false)
    }

    fun clearNotice() {
        if (notice == null) return
        notice = null
        publishSnapshot()
    }

    fun snapshot(): Snapshot = Snapshot(
        queue = playQueue.songs,
        queueIndex = playQueue.index,
        currentSong = playQueue.current(),
        pendingSong = pendingSong,
        songUrlInfo = songUrlInfo,
        lyrics = lyrics,
        error = error,
        quality = quality,
        canSkipNext = when (playbackMode) {
            PlaybackMode.SHUFFLE -> playQueue.size > 1
            // 顺序循环 / 单曲模式下手动下一首：多曲列表可循环
            PlaybackMode.SEQUENTIAL, PlaybackMode.REPEAT_ONE -> playQueue.canNextLooping()
        },
        canSkipPrevious = if (playbackMode == PlaybackMode.SHUFFLE) {
            shuffleNavigator.canPrevious()
        } else {
            playQueue.canPrevious()
        },
        playbackMode = playbackMode,
        sleepTimerEndEpochMs = sleepTimerEndEpochMs,
        notice = notice,
    )

    fun setSleepTimer(minutes: Int) {
        sleepTimerEndEpochMs = SleepTimerMath.deadline(System.currentTimeMillis(), minutes)
        persistPrefs()
        scheduleSleepTimer()
        publishSnapshot()
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (sleepTimerEndEpochMs == 0L) return
        sleepTimerEndEpochMs = 0L
        persistPrefs()
        publishSnapshot()
    }

    private fun scheduleSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val remaining = sleepTimerEndEpochMs - System.currentTimeMillis()
        if (remaining <= 0L) {
            sleepTimerEndEpochMs = 0L
            persistPrefs()
            return
        }
        sleepTimerJob = scope.launch {
            delay(remaining)
            playerOrNull()?.pause()
            sleepTimerEndEpochMs = 0L
            persistPrefs()
            publishSnapshot()
            notifyTransport()
        }
    }

    fun cyclePlaybackMode() {
        setPlaybackMode(playbackMode.next())
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        playbackMode = mode
        persistPrefs()
        if (playbackMode == PlaybackMode.SHUFFLE) {
            shuffleNavigator.reset(playQueue.size, playQueue.index)
        }
        publishSnapshot()
    }

    private fun persistPrefs() {
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()
            ?.putString(KEY_MODE, playbackMode.name)
            ?.putString(KEY_QUALITY, quality)
            ?.putLong(KEY_SLEEP_TIMER_END, sleepTimerEndEpochMs)
            ?.apply()
    }

    /**
     * User picked [song] from [sourceQueue]. Commits queue + index to the selection, then resolves URL.
     * Failure keeps the selected index (user intent) with a visible error — player media is not switched.
     */
    fun play(song: Song, sourceQueue: List<Song>, quality: String = this.quality) {
        this.quality = AudioQuality.fromApiLevel(quality).apiLevel
        persistPrefs()
        notice = null
        val startIndex = PlayQueue.indexOfSong(sourceQueue, song).let { if (it >= 0) it else 0 }
        playQueue.setQueue(sourceQueue, startIndex)
        shuffleNavigator.reset(playQueue.size, playQueue.index)
        resolveAndApply(targetIndex = playQueue.index, commitOnlyOnSuccess = false)
    }

    /**
     * Play [sourceQueue] in shuffle mode from a random track (or [startIndex] when valid).
     * Switches and persists [PlaybackMode.SHUFFLE] so next/prev/end-of-track stay random.
     */
    fun playShuffled(
        sourceQueue: List<Song>,
        quality: String = this.quality,
        startIndex: Int? = null,
    ) {
        if (sourceQueue.isEmpty()) return
        this.quality = AudioQuality.fromApiLevel(quality).apiLevel
        playbackMode = PlaybackMode.SHUFFLE
        persistPrefs()
        notice = null
        val index = when {
            startIndex != null && startIndex in sourceQueue.indices -> startIndex
            else -> ShuffleStart.pickIndex(sourceQueue.size)
        }
        playQueue.setQueue(sourceQueue, index)
        shuffleNavigator.reset(playQueue.size, playQueue.index)
        resolveAndApply(targetIndex = playQueue.index, commitOnlyOnSuccess = false)
    }

    fun playNext() {
        val index = when (playbackMode) {
            PlaybackMode.SHUFFLE -> shuffleNavigator.peekNext(playQueue.index)
            // 顺序循环 / 单曲模式下手动下一首：多曲列表循环
            PlaybackMode.SEQUENTIAL, PlaybackMode.REPEAT_ONE ->
                QueueSkipLogic.targetForNextLooping(playQueue)?.index
        }
        index ?: return
        resolveAndApply(targetIndex = index, commitOnlyOnSuccess = true, onCommit = {
            if (playbackMode == PlaybackMode.SHUFFLE) shuffleNavigator.commitNext(index)
        })
    }

    fun playPrevious(currentPositionMs: Long) {
        if (currentPositionMs > 3_000L) {
            playerOrNull()?.seekTo(0)
            notifyTransport()
            return
        }
        val index = if (playbackMode == PlaybackMode.SHUFFLE) {
            shuffleNavigator.peekPrevious()
        } else playQueue.previousIndex()
        if (index == null) {
            playerOrNull()?.seekTo(0)
            notifyTransport()
            return
        }
        resolveAndApply(targetIndex = index, commitOnlyOnSuccess = true, onCommit = {
            if (playbackMode == PlaybackMode.SHUFFLE) shuffleNavigator.commitPrevious()
        })
    }

    fun playPause() {
        val p = playerOrNull() ?: return
        if (p.isPlaying) {
            p.pause()
        } else {
            // Media3 stays in STATE_ENDED after the last sample; play() alone does not restart.
            if (p.playbackState == Player.STATE_ENDED) {
                p.seekTo(0)
            }
            if (p.mediaItemCount == 0) {
                notifyTransport()
                return
            }
            p.play()
            ensurePlaybackService()
        }
        notifyTransport()
    }

    fun seekTo(progress: Float) {
        val p = playerOrNull() ?: return
        val duration = p.duration
        if (duration == C.TIME_UNSET || duration <= 0L) return
        p.seekTo((duration * progress.coerceIn(0f, 1f)).toLong())
        notifyTransport()
    }

    /** Queue “下一首播放”: insert after current without interrupting. Empty queue starts playback. */
    fun insertNext(song: Song) {
        if (playQueue.size == 0 || playQueue.index < 0) {
            play(song, listOf(song))
            return
        }
        playQueue.insertNext(song)
        if (playbackMode == PlaybackMode.SHUFFLE) {
            shuffleNavigator.reset(playQueue.size, playQueue.index)
        }
        publishSnapshot()
    }

    /** Append to end if not already queued. Empty queue starts playback. */
    fun appendToQueue(song: Song): Boolean {
        if (playQueue.size == 0 || playQueue.index < 0) {
            play(song, listOf(song))
            return true
        }
        val added = playQueue.append(song)
        if (added && playbackMode == PlaybackMode.SHUFFLE) {
            shuffleNavigator.reset(playQueue.size, playQueue.index)
        }
        if (added) publishSnapshot()
        return added
    }

    /** Jump to queue index and resolve/play. */
    fun playQueueIndex(index: Int) {
        val song = playQueue.songAt(index) ?: return
        playQueue.commitIndex(index)
        if (playbackMode == PlaybackMode.SHUFFLE) {
            shuffleNavigator.reset(playQueue.size, playQueue.index)
        }
        resolveAndApply(targetIndex = index, commitOnlyOnSuccess = false)
    }

    /**
     * Remove queue item. If the removed track was current, start the replacement current (or stop).
     */
    fun removeFromQueue(index: Int) {
        val removedCurrent = index == playQueue.index
        val beforeSong = playQueue.current()
        val after = playQueue.removeAt(index)
        if (playbackMode == PlaybackMode.SHUFFLE) {
            shuffleNavigator.reset(playQueue.size, playQueue.index)
        }
        if (after == null) {
            playJob?.cancel()
            pendingSong = null
            songUrlInfo = null
            lyrics = emptyList()
            error = null
            BeatMapHub.clear()
            playerOrNull()?.let {
                suppressEndedAdvance = true
                try {
                    it.stop()
                    it.clearMediaItems()
                } finally {
                    suppressEndedAdvance = false
                }
            }
            publishSnapshot()
            return
        }
        if (removedCurrent && (beforeSong == null || !PlayQueue.sameTrack(beforeSong, after))) {
            resolveAndApply(targetIndex = playQueue.index, commitOnlyOnSuccess = false)
        } else {
            publishSnapshot()
        }
    }

    private fun onTrackEnded() {
        when (playbackMode) {
            PlaybackMode.REPEAT_ONE -> {
                restartCurrentTrack()
                return
            }
            PlaybackMode.SHUFFLE -> {
                val index = shuffleNavigator.peekNext(playQueue.index)
                if (index == null) {
                    notifyTransport()
                    return
                }
                resolveAndApply(targetIndex = index, commitOnlyOnSuccess = true, onCommit = {
                    shuffleNavigator.commitNext(index)
                })
            }
            PlaybackMode.SEQUENTIAL -> {
                // Win loop: wrap to head; single-track list restarts in place.
                val target = QueueSkipLogic.targetForTrackEndLooping(playQueue)
                if (target == null) {
                    notifyTransport()
                    return
                }
                if (target.index == playQueue.index) {
                    restartCurrentTrack()
                    return
                }
                resolveAndApply(targetIndex = target.index, commitOnlyOnSuccess = true)
            }
        }
    }

    private fun restartCurrentTrack() {
        playerOrNull()?.let {
            it.seekTo(0)
            it.play()
        }
        notifyTransport()
    }

    /**
     * @param commitOnlyOnSuccess when true (next/prev/end), queue index stays until Ready + setMediaItem.
     *        when false (explicit play selection), index is already committed via [PlayQueue.setQueue].
     */
    private fun resolveAndApply(
        targetIndex: Int,
        commitOnlyOnSuccess: Boolean,
        onCommit: () -> Unit = {},
    ) {
        val song = playQueue.songAt(targetIndex) ?: return
        val committedBefore = playQueue.index
        val ctx = appContext ?: return

        playJob?.cancel()
        playJob = scope.launch {
            pendingSong = song
            error = null
            if (!commitOnlyOnSuccess) {
                // already committed by setQueue
                songUrlInfo = null
                lyrics = emptyList()
            }
            publishSnapshot()

            val api = MineradioApi(ctx)
            val songUrl = runCatching { api.songUrl(song, quality) }
                .fold(
                    onSuccess = { it },
                    onFailure = { err ->
                        val failed = PlayUrlOutcome.fromFetchError(err.message)
                        error = failed.message
                        pendingSong = null
                        if (commitOnlyOnSuccess) {
                            // Keep committed index at prior track; do not call commitIndex.
                            val kept = QueueSkipLogic.committedIndexAfterFailedResolve(
                                committedBefore,
                                targetIndex,
                            )
                            check(kept == playQueue.index) {
                                "queue index must not move on URL failure"
                            }
                        } else {
                            // Explicit selection already moved the queue playhead; stop the previous
                            // track so the dock does not show song B while still hearing song A.
                            onExplicitPlayResolveFailed(song)
                        }
                        publishSnapshot()
                        return@launch
                    },
                )

            when (
                val outcome = PlayUrlOutcome.fromSongUrl(
                    playable = songUrl.playable,
                    url = songUrl.url,
                    quality = songUrl.quality,
                    trial = songUrl.trial,
                    restrictionMessage = songUrl.restriction?.message,
                )
            ) {
                is PlayUrlOutcome.Failed -> {
                    songUrlInfo = songUrl
                    error = outcome.message
                    pendingSong = null
                    if (commitOnlyOnSuccess) {
                        val kept = QueueSkipLogic.committedIndexAfterFailedResolve(
                            committedBefore,
                            targetIndex,
                        )
                        check(kept == playQueue.index)
                    } else {
                        onExplicitPlayResolveFailed(song)
                    }
                    publishSnapshot()
                }
                is PlayUrlOutcome.Ready -> {
                    if (commitOnlyOnSuccess) {
                        playQueue.commitIndex(targetIndex)
                        onCommit()
                    }
                    songUrlInfo = songUrl
                    error = null
                    pendingSong = null
                    notice = buildReadyNotice(songUrl)
                    loadLyrics(api, song)
                    applyMediaAndPlay(ctx, song, outcome.url)
                    // Offline beatmap pre-analysis (cache → MediaCodec decode).
                    BeatMapHub.request(
                        context = ctx,
                        key = "${song.provider}:${song.id}",
                        url = outcome.url,
                    )
                    publishSnapshot()
                }
            }
        }
    }

    /**
     * After a user-selected track fails URL resolve, the queue already points at that track.
     * Pause whatever is still decoded so UI metadata and audio cannot disagree, and show a
     * minimal fallback lyric line for the selected song.
     */
    private fun onExplicitPlayResolveFailed(song: Song) {
        playerOrNull()?.pause()
        lyrics = LyricParser.parseBest("", "", fallbackText(song))
        notifyTransport()
    }

    private suspend fun loadLyrics(api: MineradioApi, song: Song) {
        lyrics = runCatching {
            val response = api.lyric(song)
            LyricParser.parseBest(
                yrc = response.yrc,
                lrc = response.lyric,
                fallbackText = fallbackText(song),
            )
        }.getOrElse {
            LyricParser.parseBest("", "", fallbackText(song))
        }
    }

    private fun applyMediaAndPlay(context: Context, song: Song, url: String) {
        val p = PlayerHolder.getOrCreate(context.applicationContext)
        suppressEndedAdvance = true
        try {
            val metadata = MediaMetadata.Builder()
                .setTitle(song.name)
                .setArtist(song.artist)
                .setArtworkUri(song.cover.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                .build()
            val item = MediaItem.Builder()
                .setUri(url)
                .setMediaId("${song.provider}:${song.id}")
                .setMediaMetadata(metadata)
                .build()
            p.setMediaItem(item)
            p.prepare()
            p.playWhenReady = true
            ensurePlaybackService()
        } finally {
            suppressEndedAdvance = false
        }
        notifyTransport()
    }

    private fun ensurePlaybackService() {
        val app = appContext ?: return
        val intent = Intent(app, MineradioPlaybackService::class.java)
        runCatching {
            ContextCompat.startForegroundService(app, intent)
        }
    }

    private fun playerOrNull(): ExoPlayer? = PlayerHolder.get()

    private fun publishSnapshot() {
        val snap = snapshot()
        listeners.forEach { it.onPlaybackSnapshot(snap) }
        appContext?.let { MineradioWidget.publish(it, snap, playerOrNull()?.isPlaying == true) }
    }

    private fun notifyTransport() {
        listeners.forEach { it.onTransportChanged() }
        appContext?.let { MineradioWidget.publish(it, snapshot(), playerOrNull()?.isPlaying == true) }
    }

    private fun fallbackText(song: Song): String {
        return if (song.artist.isBlank()) song.name else "${song.name} - ${song.artist}"
    }

    private fun buildReadyNotice(songUrl: SongUrlInfo): String? {
        if (songUrl.trial) {
            return PlaybackRestrictionCopy.trialBanner(songUrl.restriction?.message)
        }
        val requested = AudioQuality.fromApiLevel(quality)
        val resolved = AudioQuality.fromApiLevel(songUrl.quality)
        if (resolved.ordinal > requested.ordinal) {
            // enum order: HIRES(0) > ... > STANDARD(3); higher ordinal = lower quality
            return PlaybackRestrictionCopy.qualityDowngraded(
                requestedLabel = requested.shortLabel,
                resolvedLabel = resolved.shortLabel,
            )
        }
        return null
    }

    /** Test hook: expose queue without Android player. */
    internal fun queueForTests(): PlayQueue = playQueue

    private const val PREFS = "playback"
    private const val KEY_MODE = "mode"
    private const val KEY_QUALITY = "quality"
    private const val KEY_SLEEP_TIMER_END = "sleep_timer_end_epoch_ms"
}
