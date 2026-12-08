package io.github.electivedev.chaturbateandroid.security

/**
 * Pure decision logic for the forgotten-PIN recovery, kept separate from the
 * Android framework so it is unit-testable on the JVM.
 */
object RecoveryPolicy {

    /** The exact text a user without a device screen lock must type to confirm. */
    const val DELETE_CONFIRMATION = "DELETE"

    /**
     * Destructive recovery always needs a second factor. On a device with a
     * configured screen lock that is the device credential itself; without one the
     * only available confirmation is typing [DELETE_CONFIRMATION].
     */
    fun requiresDeviceCredential(deviceSecure: Boolean): Boolean = deviceSecure

    /** The typed confirmation must match exactly; anything else cancels the reset. */
    fun isDeleteConfirmationValid(input: String): Boolean = input == DELETE_CONFIRMATION
}
