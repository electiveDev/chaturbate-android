package io.github.electivedev.chaturbateandroid.security

/**
 * Persistent rate limiting for wrong PINs.
 *
 * The first attempts are free so a typo does not punish the user, then the
 * wait between attempts grows. The failure count and the time of the last
 * failure are persisted, so restarting the app does not reset the penalty.
 */
object LockoutPolicy {

    const val FREE_ATTEMPTS: Int = 4

    fun delayFor(failures: Int): Long = when {
        failures <= FREE_ATTEMPTS -> 0L
        failures == 5 -> 30_000L
        failures == 6 -> 60_000L
        failures == 7 -> 300_000L
        else -> 900_000L
    }

    /** Milliseconds the user still has to wait, zero when an attempt is allowed. */
    fun remainingMs(failures: Int, lastFailureAt: Long, now: Long): Long {
        if (lastFailureAt <= 0L) return 0L
        val unlockAt = lastFailureAt + delayFor(failures)
        return (unlockAt - now).coerceAtLeast(0L)
    }
}
