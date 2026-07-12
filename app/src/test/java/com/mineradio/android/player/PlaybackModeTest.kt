package com.mineradio.android.player

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackModeTest {
    @Test
    fun modesCycleInExpectedOrder() {
        assertEquals(PlaybackMode.SHUFFLE, PlaybackMode.SEQUENTIAL.next())
        assertEquals(PlaybackMode.REPEAT_ONE, PlaybackMode.SHUFFLE.next())
        assertEquals(PlaybackMode.SEQUENTIAL, PlaybackMode.REPEAT_ONE.next())
    }

    @Test
    fun shuffleDoesNotRepeatWithinRoundAndPreviousUsesHistory() {
        val nav = ShuffleNavigator(Random(7))
        nav.reset(queueSize = 4, currentIndex = 0)
        val played = mutableListOf(0)
        repeat(3) {
            val next = requireNotNull(nav.peekNext(played.last()))
            assertTrue(next !in played)
            nav.commitNext(next)
            played += next
        }
        assertEquals(4, played.distinct().size)
        val previous = requireNotNull(nav.peekPrevious())
        assertEquals(played[played.lastIndex - 1], previous)
        nav.commitPrevious()
        assertEquals(played.last(), nav.peekNext(previous))
    }

    @Test
    fun singleItemShuffleHasNoNextOrPrevious() {
        val nav = ShuffleNavigator(Random(1))
        nav.reset(1, 0)
        assertNull(nav.peekNext(0))
        assertNull(nav.peekPrevious())
    }

    @Test
    fun shuffleStartPicksIndexWithinBounds() {
        val random = Random(42)
        repeat(20) {
            val index = ShuffleStart.pickIndex(queueSize = 7, random = random)
            assertTrue(index in 0 until 7)
        }
        assertEquals(0, ShuffleStart.pickIndex(queueSize = 1, random = Random(0)))
    }
}
