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

    /** Wait after the first failure beyond the free attempts. */
    const val FIRST_DELAY_MS: Long = 30_000L

    /**
     * Ceiling of the escalation. Long enough to stop guessing, short enough that
     * the owner is never permanently locked out of their own device.
     */
    const val MAX_DELAY_MS: Long = 60L * 60L * 1000L

    /** Number of doublings before the ceiling applies (30 s doubled 7 times is over 1 h). */
    private const val MAX_DOUBLINGS: Int = 7

    /**
     * Wait before the next attempt may be made. The delay doubles with every
     * failure and stops at [MAX_DELAY_MS]; the shift is clamped so a tampered or
     * absurd counter cannot overflow or spin the CPU.
     */
    fun delayFor(failures: Int): Long {
        if (failures <= FREE_ATTEMPTS) return 0L
        val step = (failures - FREE_ATTEMPTS - 1).coerceIn(0, MAX_DOUBLINGS)
        return (FIRST_DELAY_MS shl step).coerceAtMost(MAX_DELAY_MS)
    }
}
