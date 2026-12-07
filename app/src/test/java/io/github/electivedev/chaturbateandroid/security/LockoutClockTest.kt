package io.github.electivedev.chaturbateandroid.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockoutClockTest {

    private val delay = 30_000L
    private val anchor = LockoutAnchor(
        failures = 5,
        wallAt = 1_000_000L,
        elapsedAt = 10_000L,
        boot = 7,
    )

    private fun remaining(
        anchor: LockoutAnchor = this.anchor,
        nowWall: Long = anchor.wallAt,
        nowElapsed: Long = anchor.elapsedAt,
        bootNow: Int = anchor.boot,
    ): Long = LockoutClock.remainingMs(anchor, delay, nowWall, nowElapsed, bootNow)

    @Test
    fun `within one boot the monotonic time counts down`() {
        assertEquals(30_000L, remaining())
        assertEquals(29_000L, remaining(nowElapsed = 11_000L))
        assertEquals(0L, remaining(nowElapsed = 40_000L))
    }

    @Test
    fun `moving the wall clock forward does not shorten a lockout`() {
        val oneDay = 86_400_000L

        assertEquals(29_000L, remaining(nowWall = anchor.wallAt + oneDay, nowElapsed = 11_000L))
    }

    @Test
    fun `moving the wall clock backward does not shorten a lockout`() {
        assertEquals(29_000L, remaining(nowWall = 1L, nowElapsed = 11_000L))
    }

    @Test
    fun `a reboot restarts the wait in full instead of trusting the wall clock`() {
        val oneDay = 86_400_000L

        assertEquals(
            delay,
            remaining(nowWall = anchor.wallAt + oneDay, nowElapsed = 1_000L, bootNow = 8),
        )
        assertEquals(delay, remaining(nowWall = anchor.wallAt, nowElapsed = 0L, bootNow = 99))
    }

    @Test
    fun `a monotonic value that went backwards fails closed`() {
        assertEquals(delay, remaining(nowElapsed = 9_999L))
    }

    @Test
    fun `no stored failure means no wait`() {
        val empty = anchor.copy(wallAt = 0L)

        assertEquals(0L, remaining(anchor = empty))
        assertEquals(0L, remaining(anchor = empty, bootNow = 8))
    }

    @Test
    fun `an anchor without a known boot is re-anchored`() {
        assertTrue(LockoutClock.needsReanchor(anchor, bootNow = 8))
        assertTrue(LockoutClock.needsReanchor(anchor.copy(boot = -1), bootNow = 7))
        assertFalse(LockoutClock.needsReanchor(anchor, bootNow = 7))
        assertFalse(LockoutClock.needsReanchor(anchor, bootNow = -1))
        assertFalse(LockoutClock.needsReanchor(anchor.copy(wallAt = 0L), bootNow = 8))
    }

    @Test
    fun `re-anchoring keeps the failure count and starts the wait over`() {
        val moved = LockoutClock.reanchor(anchor, wallNow = 2_000_000L, elapsedNow = 20_000L, bootNow = 8)

        assertEquals(5, moved.failures)
        assertEquals(2_000_000L, moved.wallAt)
        assertEquals(20_000L, moved.elapsedAt)
        assertEquals(8, moved.boot)
        assertEquals(delay, remaining(anchor = moved))
        assertEquals(20_000L, remaining(anchor = moved, nowElapsed = 30_000L))
    }

    @Test
    fun `an unknown boot counter falls back to the wall clock without a free pass`() {
        assertEquals(delay, remaining(nowWall = 999_999L, nowElapsed = 99_000L, bootNow = -1))
        assertEquals(
            5_000L,
            remaining(nowWall = 1_025_000L, nowElapsed = 99_000L, bootNow = -1),
        )
    }
}
