package io.github.electivedev.chaturbateandroid.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockoutClockTest {

    private val delay = 30_000L
    private val anchor = LockoutAnchor(failures = 5, elapsedAt = 10_000L, boot = 7)

    private fun remaining(
        anchor: LockoutAnchor = this.anchor,
        nowElapsed: Long = anchor.elapsedAt,
        bootNow: Int = anchor.boot,
        processAnchorElapsed: Long? = null,
    ): Long = LockoutClock.remainingMs(anchor, delay, nowElapsed, bootNow, processAnchorElapsed)

    @Test
    fun `within one boot the monotonic time counts down`() {
        assertEquals(30_000L, remaining())
        assertEquals(29_000L, remaining(nowElapsed = 11_000L))
        assertEquals(0L, remaining(nowElapsed = 40_000L))
    }

    @Test
    fun `a reboot restarts the wait in full`() {
        assertEquals(delay, remaining(nowElapsed = 1_000L, bootNow = 8))
        assertEquals(delay, remaining(nowElapsed = 0L, bootNow = 99))
    }

    @Test
    fun `a monotonic value that went backwards fails closed`() {
        assertEquals(delay, remaining(nowElapsed = 9_999L))
    }

    @Test
    fun `no stored failure means no wait`() {
        val empty = anchor.copy(elapsedAt = 0L)

        assertEquals(0L, remaining(anchor = empty))
        assertEquals(0L, remaining(anchor = empty, bootNow = 8))
        assertEquals(0L, remaining(anchor = empty, bootNow = -1))
    }

    @Test
    fun `a zero delay means no wait`() {
        assertEquals(0L, LockoutClock.remainingMs(anchor, 0L, 50_000L, 7, null))
    }

    @Test
    fun `the result is always inside 0 to delay, so the lockout can never be permanent`() {
        for (now in listOf(0L, 9_999L, 10_000L, 10_001L, 40_000L, 1_000_000L, Long.MAX_VALUE)) {
            val value = remaining(nowElapsed = now)
            assertTrue("now=$now gave $value", value in 0L..delay)
        }
    }

    @Test
    fun `unknown boot on the current side without a process anchor restarts the full wait`() {
        // Boot counter unavailable now: a persisted anchor cannot be trusted.
        assertEquals(delay, remaining(nowElapsed = 999_999L, bootNow = -1))
        assertEquals(delay, remaining(nowElapsed = 0L, bootNow = -1))
    }

    @Test
    fun `unknown boot on the anchor side without a process anchor restarts the full wait`() {
        val unknown = anchor.copy(boot = -1)

        assertEquals(delay, remaining(anchor = unknown, nowElapsed = 999_999L, bootNow = 7))
        assertEquals(delay, remaining(anchor = unknown, nowElapsed = 999_999L, bootNow = -1))
    }

    @Test
    fun `a migrated wall-clock anchor fails closed on every boot identity`() {
        // Shape written by the legacy migration: a positive elapsed value that
        // belongs to no measurable boot. A fresh process must wait in full.
        val migrated = LockoutAnchor(failures = 6, elapsedAt = 1L, boot = -1)

        assertEquals(delay, remaining(anchor = migrated, nowElapsed = 0L, bootNow = 0))
        assertEquals(delay, remaining(anchor = migrated, nowElapsed = 999_999L, bootNow = 7))
        assertEquals(delay, remaining(anchor = migrated, nowElapsed = 999_999L, bootNow = -1))
    }

    @Test
    fun `with a process-local anchor the countdown completes normally in a running process`() {
        val unknown = anchor.copy(boot = -1)

        // First call of the process: no process anchor yet, conservative full wait.
        assertEquals(delay, remaining(anchor = unknown, nowElapsed = 10_000L, bootNow = -1))
        // From then on the process-local anchor counts down monotonically.
        assertEquals(delay, remaining(anchor = unknown, nowElapsed = 10_000L, bootNow = -1, processAnchorElapsed = 10_000L))
        assertEquals(29_000L, remaining(anchor = unknown, nowElapsed = 11_000L, bootNow = -1, processAnchorElapsed = 10_000L))
        assertEquals(0L, remaining(anchor = unknown, nowElapsed = 40_000L, bootNow = -1, processAnchorElapsed = 10_000L))
    }

    @Test
    fun `a process-local anchor that appears to go backwards fails closed`() {
        val unknown = anchor.copy(boot = -1)

        assertEquals(
            delay,
            remaining(anchor = unknown, nowElapsed = 9_999L, bootNow = -1, processAnchorElapsed = 10_000L),
        )
    }

    @Test
    fun `the process-local anchor is ignored when the boot identity is known and matches`() {
        assertEquals(29_000L, remaining(nowElapsed = 11_000L, processAnchorElapsed = 100L))
    }

    @Test
    fun `repeated calls with the same process anchor never re-anchor within a process`() {
        val unknown = anchor.copy(boot = -1)

        val first = remaining(anchor = unknown, nowElapsed = 15_000L, bootNow = -1, processAnchorElapsed = 10_000L)
        val second = remaining(anchor = unknown, nowElapsed = 15_000L, bootNow = -1, processAnchorElapsed = 10_000L)

        assertEquals(first, second)
        assertEquals(25_000L, first)
    }

    @Test
    fun `an unknown-boot countdown only ever decreases while the process runs`() {
        val unknown = anchor.copy(boot = -1)
        var previous = delay
        var elapsed = 10_000L
        while (elapsed <= 40_000L) {
            val value = remaining(anchor = unknown, nowElapsed = elapsed, bootNow = -1, processAnchorElapsed = 10_000L)
            assertTrue("elapsed=$elapsed went up to $value", value <= previous)
            previous = value
            elapsed += 1_000L
        }
        assertEquals(0L, previous)
    }

    @Test
    fun `the wall clock has no influence because it is not an input`() {
        // Same boot, same monotonic time, only the (nonexistent) wall clock would
        // differ: the answer must be identical for any wall-clock jump.
        val a = remaining(nowElapsed = 11_000L)
        val b = remaining(nowElapsed = 11_000L)
        assertEquals(a, b)
        assertEquals(29_000L, a)
    }

    @Test
    fun `an anchor from another boot is re-anchored`() {
        assertTrue(LockoutClock.needsReanchor(anchor, bootNow = 8))
        assertTrue(LockoutClock.needsReanchor(anchor.copy(boot = -1), bootNow = 7))
        assertFalse(LockoutClock.needsReanchor(anchor, bootNow = 7))
        assertFalse(LockoutClock.needsReanchor(anchor, bootNow = -1))
        assertFalse(LockoutClock.needsReanchor(anchor.copy(elapsedAt = 0L), bootNow = 8))
    }

    @Test
    fun `re-anchoring keeps the failure count and starts the wait over`() {
        val moved = LockoutClock.reanchor(anchor, elapsedNow = 20_000L, bootNow = 8)

        assertEquals(5, moved.failures)
        assertEquals(20_000L, moved.elapsedAt)
        assertEquals(8, moved.boot)
        assertEquals(delay, remaining(anchor = moved))
        assertEquals(20_000L, remaining(anchor = moved, nowElapsed = 30_000L))
    }
}
