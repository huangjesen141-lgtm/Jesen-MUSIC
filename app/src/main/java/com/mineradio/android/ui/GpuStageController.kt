package com.mineradio.android.ui

import com.mineradio.android.data.RhythmMode

/** Main-thread scheduling. A paused stage only needs a single neutral frame. */
internal class GpuStageController {
    enum class Action { START, STOP, STILL, NONE }

    var running = false
        private set
    private var nextNs = 0L

    fun update(visible: Boolean, playing: Boolean, mode: RhythmMode): Action {
        val animate = visible && playing && mode != RhythmMode.OFF
        if (animate == running) return Action.NONE
        running = animate
        nextNs = 0L
        return when {
            animate -> Action.START
            visible -> Action.STILL
            else -> Action.STOP
        }
    }

    fun frameDue(frameNs: Long): Boolean {
        if (!running || frameNs < nextNs) return false
        // Advance from the deadline, not from a rounded vsync. Never replay missed frames.
        val period = 1_000_000_000L / 30
        nextNs = if (nextNs == 0L || frameNs - nextNs >= period) frameNs + period else nextNs + period
        return true
    }
}

/** An old request must never replace the artwork of a newer track, even for A → B → A. */
internal class CoverRequests {
    private var sequence = 0L
    fun begin(): Long = ++sequence
    fun accepts(token: Long): Boolean = token == sequence
}

internal fun stagePositionUs(anchorUs: Long, anchorNs: Long, speed: Float, frameNs: Long): Long {
    val elapsedNs = (frameNs - anchorNs).coerceAtLeast(0L)
    if (anchorNs == 0L || elapsedNs > 500_000_000L) return -1L
    return anchorUs + (elapsedNs * speed / 1_000f).toLong()
}
