package io.github.electivedev.chaturbateandroid.security

/**
 * Asks the operating system to authenticate the device owner before the
 * destructive forgotten-PIN recovery may run.
 *
 * Implemented by the activity: on a secure device it shows the system
 * credential prompt (screen lock PIN/pattern or strong biometrics). On a device
 * without any configured screen lock there is nothing to ask for, and
 * [authenticate] reports failure so the caller falls back to the typed
 * confirmation in [RecoveryPolicy].
 */
interface RecoveryAuthenticator {

    /** True when the device has a screen lock PIN/pattern or enrolled biometrics. */
    val isDeviceSecure: Boolean

    /**
     * Starts the device-credential prompt. [onResult] is called exactly once with
     * true only after a successful authentication; cancellation and every error
     * report false and must leave all data untouched.
     */
    fun authenticate(onResult: (Boolean) -> Unit)
}
