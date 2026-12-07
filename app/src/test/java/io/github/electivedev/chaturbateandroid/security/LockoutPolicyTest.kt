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
    fun `delays grow with every further failure`() {
        val delays = (5..9).map(LockoutPolicy::delayFor)

        assertEquals(30_000L, delays[0])
        assertEquals(60_000L, delays[1])
        assertEquals(300_000L, delays[2])
        assertEquals(900_000L, delays[3])
        assertEquals(900_000L, delays[4])
        assertTrue(delays.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun `remaining time counts down and never goes negative`() {
        val now = 1_000_000L

        assertEquals(30_000L, LockoutPolicy.remainingMs(5, now, now))
        assertEquals(15_000L, LockoutPolicy.remainingMs(5, now, now + 15_000))
        assertEquals(0L, LockoutPolicy.remainingMs(5, now, now + 30_001))
        assertEquals(0L, LockoutPolicy.remainingMs(9, now, now + 900_000))
    }

    @Test
    fun `no stored failure means no wait`() {
        assertEquals(0L, LockoutPolicy.remainingMs(0, 0L, 1L))
        assertEquals(0L, LockoutPolicy.remainingMs(8, 0L, 1L))
    }
}
