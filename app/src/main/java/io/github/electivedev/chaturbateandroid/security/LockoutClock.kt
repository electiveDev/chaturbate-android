package io.github.electivedev.chaturbateandroid.security

/**
 * Persisted anchor of the last failed PIN attempt.
 *
 * [wallAt] is the device wall clock, [elapsedAt] the monotonic time since boot and
 * [boot] the boot counter. All three together let the lockout survive restarts
 * while ignoring a clock the user can set.
 */
data class LockoutAnchor(
    val failures: Int,
    val wallAt: Long,
    val elapsedAt: Long,
    val boot: Int,
)

/**
 * Decides how long a PIN lockout still lasts, independent of clock manipulation.
 *
 * Within one boot the monotonic [android.os.SystemClock.elapsedRealtime] is the only
 * measure, so neither a forward nor a backward change of the device date and time
 * shortens the wait. After a reboot the monotonic value starts over; the wait is
 * then applied in full and re-anchored once, which is conservative and still ends
 * after at most the configured maximum delay.
 */
object LockoutClock {

    /**
     * Milliseconds the user still has to wait. A backwards wall clock, a reboot or a
     * monotonic value that went backwards all mean "wait in full" rather than "free".
     */
    fun remainingMs(
        anchor: LockoutAnchor,
        delayMs: Long,
        nowWall: Long,
        nowElapsed: Long,
        bootNow: Int,
    ): Long {
        if (anchor.wallAt <= 0L || delayMs <= 0L) return 0L

        if (anchor.boot >= 0 && bootNow >= 0) {
            if (anchor.boot != bootNow) return delayMs
            // Same boot: monotonic time is authoritative. It never goes backwards;
            // if it appears to, fail closed instead of guessing.
            if (nowElapsed < anchor.elapsedAt) return delayMs
            return (delayMs - (nowElapsed - anchor.elapsedAt)).coerceIn(0L, delayMs)
        }

        // Boot counter unavailable (rare): fall back to the wall clock, but a jump
        // back still means the full wait instead of an early release.
        if (nowWall < anchor.wallAt) return delayMs
        return (delayMs - (nowWall - anchor.wallAt)).coerceIn(0L, delayMs)
    }

    /** True when a stored anchor belongs to another boot and must be re-anchored once. */
    fun needsReanchor(anchor: LockoutAnchor, bootNow: Int): Boolean =
        anchor.wallAt > 0L && bootNow >= 0 && anchor.boot != bootNow

    /** Restarts the wait at the current boot, keeping the failure count unchanged. */
    fun reanchor(anchor: LockoutAnchor, wallNow: Long, elapsedNow: Long, bootNow: Int): LockoutAnchor =
        anchor.copy(wallAt = wallNow, elapsedAt = elapsedNow, boot = bootNow)
}
