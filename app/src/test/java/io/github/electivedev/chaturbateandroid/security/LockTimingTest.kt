package io.github.electivedev.chaturbateandroid.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockTimingTest {

    private val backgrounded = 10_000L

    @Test
    fun `immediately means every return is locked`() {
        assertTrue(
            LockTiming.shouldLockOnReturn(backgrounded, backgrounded, AutoLockInterval.IMMEDIATELY),
        )
    }

    @Test
    fun `returns before the interval stay unlocked`() {
        assertFalse(
            LockTiming.shouldLockOnReturn(
                backgrounded,
                backgrounded + 29_999,
                AutoLockInterval.THIRTY_SECONDS,
            ),
        )
    }

    @Test
    fun `returns at or after the interval are locked`() {
        assertTrue(
            LockTiming.shouldLockOnReturn(
                backgrounded,
                backgrounded + 30_000,
                AutoLockInterval.THIRTY_SECONDS,
            ),
        )
        assertTrue(
            LockTiming.shouldLockOnReturn(
                backgrounded,
                backgrounded + 900_001,
                AutoLockInterval.FIFTEEN_MINUTES,
            ),
        )
    }

    @Test
    fun `a clock that moved backwards locks instead of skipping the wait`() {
        assertTrue(
            LockTiming.shouldLockOnReturn(
                backgrounded,
                backgrounded - 1,
                AutoLockInterval.FIFTEEN_MINUTES,
            ),
        )
        assertTrue(LockTiming.shouldLockOnReturn(backgrounded, 0L, AutoLockInterval.THIRTY_SECONDS))
    }

    @Test
    fun `a process that never went to the background is not locked by the interval`() {
        assertFalse(
            LockTiming.shouldLockOnReturn(null, 10_000L, AutoLockInterval.IMMEDIATELY),
        )
    }

    @Test
    fun `intervals match the documented values`() {
        assertEquals(0L, AutoLockInterval.IMMEDIATELY.millis)
        assertEquals(30_000L, AutoLockInterval.THIRTY_SECONDS.millis)
        assertEquals(60_000L, AutoLockInterval.ONE_MINUTE.millis)
        assertEquals(300_000L, AutoLockInterval.FIVE_MINUTES.millis)
        assertEquals(900_000L, AutoLockInterval.FIFTEEN_MINUTES.millis)
    }

    @Test
    fun `stored names survive parsing and unknown values fall back`() {
        assertEquals(AutoLockInterval.ONE_MINUTE, AutoLockInterval.fromName("ONE_MINUTE"))
        assertEquals(AutoLockInterval.DEFAULT, AutoLockInterval.fromName("garbage"))
        assertEquals(AutoLockInterval.DEFAULT, AutoLockInterval.fromName(null))
    }
}
