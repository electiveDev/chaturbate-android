package io.github.electivedev.chaturbateandroid.web

/**
 * What the app lock must do to page surfaces that are drawn above the Compose tree.
 *
 * HTML5 fullscreen and permission prompts live in their own windows, so they are not
 * covered by the opaque lock screen and have to be closed explicitly.
 */
object LockTransition {

    /** An active fullscreen video view would stay visible above the lock screen. */
    fun shouldExitFullscreen(locked: Boolean, isVideoFullscreen: Boolean): Boolean =
        locked && isVideoFullscreen

    /** A pending camera/microphone prompt would stay tappable above the lock screen. */
    fun shouldDenyPermissionRequest(locked: Boolean, hasPendingRequest: Boolean): Boolean =
        locked && hasPendingRequest
}
