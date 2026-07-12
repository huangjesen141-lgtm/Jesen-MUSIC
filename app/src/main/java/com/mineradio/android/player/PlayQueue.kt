package com.mineradio.android.player

import com.mineradio.android.data.Song

/**
 * Pure sequential play queue: set a source list + index, step next/prev, auto-advance on end.
 * No I/O — unit-testable without a device or player.
 *
 * Callers that resolve a network URL before switching transport should use [peekNext]/
 * [peekPrevious]/[nextIndex]/[previousIndex] and only [commitIndex] after media is ready.
 */
class PlayQueue {
    private var items: List<Song> = emptyList()
    private var currentIndex: Int = -1

    val songs: List<Song>
        get() = items

    val index: Int
        get() = currentIndex

    val size: Int
        get() = items.size

    fun current(): Song? = items.getOrNull(currentIndex)

    fun canNext(): Boolean = currentIndex >= 0 && currentIndex < items.lastIndex

    /** True when list-loop next would change track (size ≥ 2). */
    fun canNextLooping(): Boolean = items.size > 1 && currentIndex >= 0

    fun canPrevious(): Boolean = currentIndex > 0

    fun nextIndex(): Int? = if (canNext()) currentIndex + 1 else null

    /**
     * Next index with wrap-around (Win 顺序循环).
     * Returns null only when the queue is empty / has no playhead.
     * Size-1 queues return [currentIndex] so callers may restart in place.
     */
    fun nextIndexLooping(): Int? {
        if (items.isEmpty() || currentIndex < 0) return null
        if (items.size == 1) return currentIndex
        return (currentIndex + 1) % items.size
    }

    fun previousIndex(): Int? = if (canPrevious()) currentIndex - 1 else null

    fun peekNext(): Song? = nextIndex()?.let { items[it] }

    fun peekPrevious(): Song? = previousIndex()?.let { items[it] }

    fun songAt(index: Int): Song? = items.getOrNull(index)

    /**
     * Replace the queue and select [startIndex] (clamped). Returns the selected song, or null if empty.
     */
    fun setQueue(songs: List<Song>, startIndex: Int = 0): Song? {
        items = songs.toList()
        if (items.isEmpty()) {
            currentIndex = -1
            return null
        }
        currentIndex = startIndex.coerceIn(0, items.lastIndex)
        return items[currentIndex]
    }

    /**
     * Commit the committed playhead to [index] only after media is ready for that track.
     * Returns the song, or null if index is out of bounds (queue unchanged).
     */
    fun commitIndex(index: Int): Song? {
        if (index !in items.indices) return null
        currentIndex = index
        return items[currentIndex]
    }

    /**
     * If [song] is already in the queue, jump to that index and keep the full list.
     * Otherwise replace with a single-item queue (caller should prefer [setQueue] from search/playlist).
     */
    fun selectOrReplaceSingle(song: Song): Song {
        val existing = items.indexOfFirst { sameTrack(it, song) }
        if (existing >= 0) {
            currentIndex = existing
            return items[existing]
        }
        items = listOf(song)
        currentIndex = 0
        return song
    }

    /** Move to next track if possible. Returns the new current song, or null if already at end. */
    fun next(): Song? {
        val i = nextIndex() ?: return null
        return commitIndex(i)
    }

    /** Move to previous track if possible. Returns the new current song, or null if already at start. */
    fun previous(): Song? {
        val i = previousIndex() ?: return null
        return commitIndex(i)
    }

    /**
     * End-of-track advance: same as [next]. Prefer peek + [commitIndex] when URL must succeed first.
     */
    fun advanceOnTrackEnd(): Song? = next()

    /**
     * Insert [song] immediately after the current track (or become the only track if empty).
     * Other occurrences of the same track are removed. Playhead stays on the current song.
     */
    fun insertNext(song: Song) {
        if (items.isEmpty() || currentIndex < 0) {
            items = listOf(song)
            currentIndex = 0
            return
        }
        val current = items[currentIndex]
        if (sameTrack(current, song)) return
        val before = items.take(currentIndex).filterNot { sameTrack(it, song) }
        val after = items.drop(currentIndex + 1).filterNot { sameTrack(it, song) }
        items = before + current + song + after
        currentIndex = before.size
    }

    /** Append [song] to the end if not already present. Returns false if already queued. */
    fun append(song: Song): Boolean {
        if (items.any { sameTrack(it, song) }) return false
        if (items.isEmpty()) {
            items = listOf(song)
            currentIndex = 0
            return true
        }
        items = items + song
        return true
    }

    /**
     * Remove the song at [index]. If the current track is removed, the playhead moves to the
     * next item (or previous when at end). Returns the new current song, or null if queue emptied.
     */
    fun removeAt(index: Int): Song? {
        if (index !in items.indices) return current()
        val mutable = items.toMutableList()
        mutable.removeAt(index)
        if (mutable.isEmpty()) {
            items = emptyList()
            currentIndex = -1
            return null
        }
        when {
            index < currentIndex -> currentIndex -= 1
            index == currentIndex -> currentIndex = currentIndex.coerceIn(0, mutable.lastIndex)
            // index > currentIndex: playhead unchanged
        }
        items = mutable
        currentIndex = currentIndex.coerceIn(0, items.lastIndex)
        return items[currentIndex]
    }

    fun clear() {
        items = emptyList()
        currentIndex = -1
    }

    companion object {
        fun sameTrack(a: Song, b: Song): Boolean =
            a.id == b.id && a.provider.equals(b.provider, ignoreCase = true)

        fun indexOfSong(songs: List<Song>, song: Song): Int =
            songs.indexOfFirst { sameTrack(it, song) }
    }
}

/**
 * Pure resolution of backend song-url outcomes into playable URI vs user-visible error.
 * Drives success and error branches without a real network layer.
 */
sealed class PlayUrlOutcome {
    data class Ready(val url: String, val quality: String, val trial: Boolean) : PlayUrlOutcome()
    data class Failed(val message: String) : PlayUrlOutcome()

    companion object {
        fun fromFetchError(errorMessage: String?): Failed =
            Failed(errorMessage?.takeIf { it.isNotBlank() } ?: "播放地址获取失败")

        fun fromSongUrl(
            playable: Boolean,
            url: String?,
            quality: String = "",
            trial: Boolean = false,
            restrictionMessage: String? = null,
        ): PlayUrlOutcome {
            if (!playable || url.isNullOrBlank()) {
                val message = restrictionMessage?.takeIf { it.isNotBlank() } ?: "当前歌曲无法播放"
                return Failed(message)
            }
            return Ready(url = url, quality = quality, trial = trial)
        }
    }
}

/**
 * Pure skip-target rules used by next / previous / end-of-track before any network call.
 * [committedIndex] stays put until the caller successfully resolves media and commits.
 */
object QueueSkipLogic {
    data class Target(val index: Int, val song: Song)

    fun targetForNext(queue: PlayQueue): Target? {
        val index = queue.nextIndex() ?: return null
        val song = queue.songAt(index) ?: return null
        return Target(index, song)
    }

    /** List-loop next: wraps to 0 after the last track (size ≥ 2). */
    fun targetForNextLooping(queue: PlayQueue): Target? {
        if (!queue.canNextLooping()) return null
        val index = queue.nextIndexLooping() ?: return null
        val song = queue.songAt(index) ?: return null
        return Target(index, song)
    }

    fun targetForPrevious(queue: PlayQueue): Target? {
        val index = queue.previousIndex() ?: return null
        val song = queue.songAt(index) ?: return null
        return Target(index, song)
    }

    /** Linear end-of-track (stop at tail). Prefer [targetForTrackEndLooping] for 顺序循环. */
    fun targetForTrackEnd(queue: PlayQueue): Target? = targetForNext(queue)

    /**
     * End-of-track under list loop.
     * Size 1: returns current index (caller should seekTo(0) + play without re-resolve).
     * Size ≥ 2: next or wrap to 0.
     */
    fun targetForTrackEndLooping(queue: PlayQueue): Target? {
        val index = queue.nextIndexLooping() ?: return null
        val song = queue.songAt(index) ?: return null
        return Target(index, song)
    }

    /**
     * After a failed URL for [attemptedIndex], the committed playhead must remain [committedBefore].
     */
    fun committedIndexAfterFailedResolve(committedBefore: Int, attemptedIndex: Int): Int {
        // Explicit: failure never moves the committed index.
        return committedBefore
    }
}

/**
 * Builds user-facing copy for trial / copyright / unplayable outcomes.
 * Pure strings — unit-testable without Android.
 */
object PlaybackRestrictionCopy {
    fun unplayable(
        loggedIn: Boolean = true,
        providerSupported: Boolean = true,
        messageFromApi: String? = null,
    ): String {
        messageFromApi?.takeIf { it.isNotBlank() }?.let { return it }
        if (!providerSupported) return "移动版暂不支持该音乐来源"
        if (!loggedIn) return "需要登录网易云后才能播放完整音源 · 请先扫码登录"
        return "歌曲无可用播放地址，可能需要会员或存在版权限制"
    }

    fun trialOnly(loggedIn: Boolean = true): String =
        if (loggedIn) {
            "当前账号仅可播放试听片段 · 完整播放可能需要会员"
        } else {
            "未登录仅可播放试听片段 · 登录后可尝试完整音源"
        }

    fun trialBanner(message: String?): String =
        message?.takeIf { it.isNotBlank() } ?: "试听片段 · 完整版可能需会员或登录"

    fun qualityDowngraded(requestedLabel: String, resolvedLabel: String): String =
        "已降到 $resolvedLabel（请求 $requestedLabel 不可用）"
}
