package com.mineradio.android.player

import kotlin.random.Random

enum class PlaybackMode(val label: String) {
    /** List loop — matches Win `playMode=loop` (队尾回到开头). */
    SEQUENTIAL("顺序循环"),
    SHUFFLE("随机播放"),
    REPEAT_ONE("单曲循环");

    fun next(): PlaybackMode = entries[(ordinal + 1) % entries.size]
}

/** Pure helper: choose a start index for shuffle-play entry points. */
object ShuffleStart {
    fun pickIndex(queueSize: Int, random: Random = Random.Default): Int {
        require(queueSize > 0) { "queue must not be empty" }
        return random.nextInt(queueSize)
    }
}

/** Keeps shuffle order/history separate from the committed queue playhead. */
class ShuffleNavigator(private val random: Random = Random.Default) {
    private var size = 0
    private val history = mutableListOf<Int>()
    private var historyPosition = -1
    private val remaining = mutableListOf<Int>()

    fun reset(queueSize: Int, currentIndex: Int) {
        size = queueSize
        history.clear()
        remaining.clear()
        if (currentIndex in 0 until size) {
            history += currentIndex
            historyPosition = 0
        } else {
            historyPosition = -1
        }
        refill(currentIndex)
    }

    fun peekNext(currentIndex: Int): Int? {
        if (size <= 1) return null
        if (historyPosition in 0 until history.lastIndex) return history[historyPosition + 1]
        if (remaining.isEmpty()) refill(currentIndex)
        return remaining.firstOrNull()
    }

    fun commitNext(index: Int) {
        if (historyPosition < history.lastIndex) {
            historyPosition++
            return
        }
        remaining.remove(index)
        history += index
        historyPosition = history.lastIndex
    }

    fun peekPrevious(): Int? = if (historyPosition > 0) history[historyPosition - 1] else null

    fun canPrevious(): Boolean = historyPosition > 0

    fun commitPrevious() {
        if (historyPosition > 0) historyPosition--
    }

    private fun refill(exclude: Int) {
        remaining.clear()
        remaining += (0 until size).filter { it != exclude }.shuffled(random)
    }
}
