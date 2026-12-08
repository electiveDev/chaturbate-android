package io.github.electivedev.chaturbateandroid.web

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the navigation gate that runs while destructive
 * browsing-data deletion is in progress (see [WipeQuiescence]).
 */
class WipeQuiescenceTest {

    @Test
    fun everyNavigationIsBlockedWhileAWipeRuns() {
        assertTrue(WipeQuiescence.blocksNavigation(wipeInProgress = true))
    }

    @Test
    fun navigationIsAllowedWhenNoWipeRuns() {
        assertFalse(WipeQuiescence.blocksNavigation(wipeInProgress = false))
    }
}
