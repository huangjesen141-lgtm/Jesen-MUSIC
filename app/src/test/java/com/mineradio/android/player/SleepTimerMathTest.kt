package com.mineradio.android.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTimerMathTest {
    @Test
    fun deadlineUsesRequestedMinutes() {
        assertEquals(1_900_000L, SleepTimerMath.deadline(100_000L, 30))
    }

    @Test
    fun remainingMinutesRoundsUpAndExpiresAtDeadline() {
        assertEquals(2, SleepTimerMath.remainingMinutes(120_001L, 60_000L))
        assertEquals(1, SleepTimerMath.remainingMinutes(120_000L, 60_000L))
        assertEquals(0, SleepTimerMath.remainingMinutes(120_000L, 120_000L))
    }

    @Test
    fun durationIsClampedToOneDay() {
        assertEquals(86_400_000L, SleepTimerMath.deadline(0L, 5_000))
        assertEquals(60_000L, SleepTimerMath.deadline(0L, 0))
    }
}
