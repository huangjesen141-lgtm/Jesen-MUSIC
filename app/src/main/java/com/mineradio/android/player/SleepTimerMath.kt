package com.mineradio.android.player

internal object SleepTimerMath {
    fun deadline(nowEpochMs: Long, minutes: Int): Long =
        nowEpochMs + minutes.coerceIn(1, 24 * 60) * 60_000L

    fun remainingMinutes(deadlineEpochMs: Long, nowEpochMs: Long): Int {
        if (deadlineEpochMs <= nowEpochMs) return 0
        return ((deadlineEpochMs - nowEpochMs + 59_999L) / 60_000L).toInt()
    }
}
