package io.github.electivedev.chaturbateandroid.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockoutPolicyTest {

    @Test
    fun `first attempts are free`() {
        for (failures in 0..LockoutPolicy.FREE_ATTEMPTS) {
            assertEquals(0L, LockoutPolicy.delayFor(failures))
        }
    }

    @Test
    fun `the delay doubles with every further failure`() {
        val delays = (5..12).map(LockoutPolicy::delayFor)

        assertEquals(
            listOf(30_000L, 60_000L, 120_000L, 240_000L, 480_000L, 960_000L, 1_920_000L, 3_600_000L),
            delays,
        )
        assertTrue(delays.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun `escalation stops at one hour and never becomes permanent`() {
        assertEquals(LockoutPolicy.MAX_DELAY_MS, LockoutPolicy.delayFor(13))
        assertEquals(LockoutPolicy.MAX_DELAY_MS, LockoutPolicy.delayFor(500))
        assertEquals(LockoutPolicy.MAX_DELAY_MS, LockoutPolicy.delayFor(Int.MAX_VALUE))
        assertEquals(3_600_000L, LockoutPolicy.MAX_DELAY_MS)
    }

    @Test
    fun `extreme counters cannot overflow`() {
        assertEquals(0L, LockoutPolicy.delayFor(Int.MIN_VALUE))
        assertEquals(LockoutPolicy.MAX_DELAY_MS, LockoutPolicy.delayFor(Int.MAX_VALUE))
    }
}
