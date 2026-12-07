package io.github.electivedev.chaturbateandroid.web

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockTransitionTest {

    @Test
    fun `locking exits an active fullscreen video`() {
        assertTrue(LockTransition.shouldExitFullscreen(locked = true, isVideoFullscreen = true))
    }

    @Test
    fun `fullscreen keeps working while unlocked`() {
        assertFalse(LockTransition.shouldExitFullscreen(locked = false, isVideoFullscreen = true))
        assertFalse(LockTransition.shouldExitFullscreen(locked = false, isVideoFullscreen = false))
        assertFalse(LockTransition.shouldExitFullscreen(locked = true, isVideoFullscreen = false))
    }

    @Test
    fun `locking denies a pending permission prompt`() {
        assertTrue(
            LockTransition.shouldDenyPermissionRequest(locked = true, hasPendingRequest = true),
        )
        assertFalse(
            LockTransition.shouldDenyPermissionRequest(locked = true, hasPendingRequest = false),
        )
        assertFalse(
            LockTransition.shouldDenyPermissionRequest(locked = false, hasPendingRequest = true),
        )
    }
}
