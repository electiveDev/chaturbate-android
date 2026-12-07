package io.github.electivedev.chaturbateandroid.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePolicyTest {

    private val now = 1_700_000_000_000L
    private val hour = 60L * 60L * 1000L

    @Test
    fun firstCheckIsDue() {
        assertTrue(UpdatePolicy.isCheckDue(0L, 0L, now))
    }

    @Test
    fun recentSuccessBlocksTheCheck() {
        assertFalse(UpdatePolicy.isCheckDue(now - 23 * hour, 0L, now))
    }

    @Test
    fun dayOldSuccessAllowsTheCheck() {
        assertTrue(UpdatePolicy.isCheckDue(now - UpdatePolicy.CHECK_INTERVAL_MS - 1L, 0L, now))
    }

    @Test
    fun failureCoolDownBlocksTheCheck() {
        assertFalse(UpdatePolicy.isCheckDue(0L, now + UpdatePolicy.FAILURE_RETRY_MS, now))
    }

    @Test
    fun checkResumesAfterTheCoolDown() {
        assertTrue(UpdatePolicy.isCheckDue(0L, now - 1L, now))
    }

    @Test
    fun successWithoutCoolDownOnlyUsesTheDailyInterval() {
        assertFalse(UpdatePolicy.isCheckDue(now - 60_000L, 0L, now))
    }
}
