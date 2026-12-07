package io.github.electivedev.chaturbateandroid

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityLeavePolicyTest {

    @Test
    fun normalHomeOrRecentsQuits() {
        assertTrue(
            ActivityLeavePolicy.shouldQuitOnUserLeaveHint(
                externalActivityStarted = false,
                isFinishing = false,
                runtimePermissionRequestInFlight = false,
            ),
        )
    }

    @Test
    fun externalActivityDoesNotQuit() {
        assertFalse(
            ActivityLeavePolicy.shouldQuitOnUserLeaveHint(
                externalActivityStarted = true,
                isFinishing = false,
                runtimePermissionRequestInFlight = false,
            ),
        )
    }

    @Test
    fun finishingActivityDoesNotQuitAgain() {
        assertFalse(
            ActivityLeavePolicy.shouldQuitOnUserLeaveHint(
                externalActivityStarted = false,
                isFinishing = true,
                runtimePermissionRequestInFlight = false,
            ),
        )
    }

    @Test
    fun systemPermissionControllerDoesNotQuit() {
        assertFalse(
            ActivityLeavePolicy.shouldQuitOnUserLeaveHint(
                externalActivityStarted = false,
                isFinishing = false,
                runtimePermissionRequestInFlight = true,
            ),
        )
    }
}
