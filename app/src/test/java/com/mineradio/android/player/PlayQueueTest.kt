package com.mineradio.android.player

import com.mineradio.android.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayQueueTest {
    private fun song(id: String, name: String = "S$id") =
        Song(id = id, name = name, artist = "A$id", cover = "", provider = "netease")

    @Test
    fun setQueueSelectsIndexAndRetainsFullList() {
        val queue = PlayQueue()
        val list = listOf(song("1"), song("2"), song("3"))
        val current = queue.setQueue(list, startIndex = 1)

        assertEquals("2", current?.id)
        assertEquals(3, queue.size)
        assertEquals(1, queue.index)
        assertEquals(list.map { it.id }, queue.songs.map { it.id })
    }

    @Test
    fun nextAndPreviousMoveWithinBoundsWithoutDroppingQueue() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("a"), song("b"), song("c")), startIndex = 0)

        assertTrue(queue.canNext())
        assertFalse(queue.canPrevious())
        assertEquals("b", queue.next()?.id)
        assertEquals(1, queue.index)
        assertEquals(3, queue.size)

        assertEquals("c", queue.next()?.id)
        assertFalse(queue.canNext())
        assertNull(queue.next())
        assertEquals(2, queue.index)
        assertEquals(3, queue.size)

        assertEquals("b", queue.previous()?.id)
        assertEquals("a", queue.previous()?.id)
        assertNull(queue.previous())
        assertEquals(0, queue.index)
        assertEquals(listOf("a", "b", "c"), queue.songs.map { it.id })
    }

    @Test
    fun advanceOnTrackEndWalksThenStopsAtEnd() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("1"), song("2"), song("3")), startIndex = 0)

        assertEquals("2", queue.advanceOnTrackEnd()?.id)
        assertEquals("3", queue.advanceOnTrackEnd()?.id)
        assertNull(queue.advanceOnTrackEnd())
        assertEquals(2, queue.index)
        assertEquals(3, queue.songs.size)
    }

    @Test
    fun nextIndexLoopingWrapsFromTailToHead() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("a"), song("b"), song("c")), startIndex = 2)
        assertFalse(queue.canNext())
        assertTrue(queue.canNextLooping())
        assertEquals(0, queue.nextIndexLooping())
        assertEquals("a", QueueSkipLogic.targetForNextLooping(queue)?.song?.id)

        queue.commitIndex(0)
        assertEquals(1, queue.nextIndexLooping())
    }

    @Test
    fun trackEndLoopingRestartsSingleTrackInPlace() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("solo")), startIndex = 0)
        val target = QueueSkipLogic.targetForTrackEndLooping(queue)
        assertNotNull(target)
        assertEquals(0, target!!.index)
        assertEquals("solo", target.song.id)
        // Manual skip next disabled for size-1
        assertNull(QueueSkipLogic.targetForNextLooping(queue))
    }

    @Test
    fun restrictionCopyCoversLoginTrialAndDowngrade() {
        assertTrue(PlaybackRestrictionCopy.unplayable(loggedIn = false).contains("登录"))
        assertTrue(PlaybackRestrictionCopy.trialOnly(loggedIn = true).contains("试听"))
        assertTrue(PlaybackRestrictionCopy.qualityDowngraded("臻音", "HQ").contains("HQ"))
    }

    @Test
    fun selectOrReplaceSingleJumpsInsideExistingQueue() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("1"), song("2"), song("3")), startIndex = 0)
        val jumped = queue.selectOrReplaceSingle(song("3", name = "third"))

        assertEquals("3", jumped.id)
        assertEquals(2, queue.index)
        assertEquals(3, queue.size)
    }

    @Test
    fun selectOrReplaceSingleWhenUnknownBecomesSingleItemQueue() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("1"), song("2")), startIndex = 0)
        queue.selectOrReplaceSingle(song("x"))

        assertEquals(1, queue.size)
        assertEquals("x", queue.current()?.id)
    }

    @Test
    fun playUrlOutcomeSuccessAndErrorBranches() {
        val ready = PlayUrlOutcome.fromSongUrl(
            playable = true,
            url = "https://example.com/a.mp3",
            quality = "hires",
            trial = false,
        )
        assertTrue(ready is PlayUrlOutcome.Ready)
        assertEquals("https://example.com/a.mp3", (ready as PlayUrlOutcome.Ready).url)

        val missing = PlayUrlOutcome.fromSongUrl(
            playable = false,
            url = null,
            restrictionMessage = "版权限制",
        )
        assertTrue(missing is PlayUrlOutcome.Failed)
        assertEquals("版权限制", (missing as PlayUrlOutcome.Failed).message)

        val blankUrl = PlayUrlOutcome.fromSongUrl(playable = true, url = "   ")
        assertTrue(blankUrl is PlayUrlOutcome.Failed)
        assertTrue((blankUrl as PlayUrlOutcome.Failed).message.isNotBlank())

        val fetchFail = PlayUrlOutcome.fromFetchError(null)
        assertEquals("播放地址获取失败", fetchFail.message)
        assertTrue(fetchFail.message.isNotBlank())
    }

    @Test
    fun peekNextDoesNotMutateIndex_commitOnlyAfterSuccessPath() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("1"), song("2"), song("3")), startIndex = 0)
        val committedBefore = queue.index

        val target = QueueSkipLogic.targetForNext(queue)
        assertNotNull(target)
        assertEquals(1, target!!.index)
        assertEquals("2", target.song.id)
        // Peek must not move committed playhead (failed URL would leave player on track 1).
        assertEquals(0, queue.index)
        assertEquals(committedBefore, queue.index)

        // Simulate URL failure: index stays
        val afterFail = QueueSkipLogic.committedIndexAfterFailedResolve(committedBefore, target.index)
        assertEquals(0, afterFail)
        assertEquals(0, queue.index)
        assertEquals("1", queue.current()?.id)

        // Simulate URL success then commit
        val committed = queue.commitIndex(target.index)
        assertEquals("2", committed?.id)
        assertEquals(1, queue.index)
        assertEquals(3, queue.size)
    }

    @Test
    fun targetForTrackEndAndPreviousPeekWithoutMutation() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("a"), song("b"), song("c")), startIndex = 1)

        val endTarget = QueueSkipLogic.targetForTrackEnd(queue)
        assertEquals(2, endTarget?.index)
        assertEquals(1, queue.index)

        val prevTarget = QueueSkipLogic.targetForPrevious(queue)
        assertEquals(0, prevTarget?.index)
        assertEquals(1, queue.index)

        queue.commitIndex(2)
        assertNull(QueueSkipLogic.targetForNext(queue))
        assertEquals(2, queue.index)
    }

    @Test
    fun failedResolveNeverMovesCommittedIndexEvenIfAttemptedAhead() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("1"), song("2")), startIndex = 0)
        val attempted = requireNotNull(QueueSkipLogic.targetForNext(queue)).index
        assertEquals(1, attempted)
        assertEquals(
            0,
            QueueSkipLogic.committedIndexAfterFailedResolve(queue.index, attempted),
        )
        assertEquals("1", queue.current()?.id)
    }

    @Test
    fun insertNextPlacesSongAfterCurrentAndDedupes() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("a"), song("b"), song("c")), startIndex = 0)
        queue.insertNext(song("c"))
        assertEquals(listOf("a", "c", "b"), queue.songs.map { it.id })
        assertEquals(0, queue.index)
        assertEquals("a", queue.current()?.id)

        queue.insertNext(song("x"))
        assertEquals(listOf("a", "x", "c", "b"), queue.songs.map { it.id })
        assertEquals(0, queue.index)
    }

    @Test
    fun appendSkipsDuplicatesAndGrowsQueue() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("1")), startIndex = 0)
        assertTrue(queue.append(song("2")))
        assertFalse(queue.append(song("1")))
        assertEquals(listOf("1", "2"), queue.songs.map { it.id })
        assertEquals(0, queue.index)
    }

    @Test
    fun removeAtAdjustsPlayheadWhenCurrentRemoved() {
        val queue = PlayQueue()
        queue.setQueue(listOf(song("a"), song("b"), song("c")), startIndex = 1)
        val next = queue.removeAt(1)
        assertEquals("c", next?.id)
        assertEquals(listOf("a", "c"), queue.songs.map { it.id })
        assertEquals(1, queue.index)

        queue.removeAt(1)
        assertEquals("a", queue.current()?.id)
        assertEquals(0, queue.index)

        queue.removeAt(0)
        assertNull(queue.current())
        assertEquals(0, queue.size)
    }
}
