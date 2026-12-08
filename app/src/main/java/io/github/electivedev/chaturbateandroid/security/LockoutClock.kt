package io.github.electivedev.chaturbateandroid.security

/**
 * Persisted anchor of the last failed PIN attempt.
 *
 * [elapsedAt] is the monotonic time since boot and [boot] the boot counter; both let
 * the lockout survive restarts while ignoring a clock the user can set. The wall
 * clock is deliberately not part of the anchor: it is user-adjustable and must never
 * be able to shorten a lockout.
 */
data class LockoutAnchor(
    val failures: Int,
    val elapsedAt: Long,
    val boot: Int,
)

/**
 * Decides how long a PIN lockout still lasts, without ever consulting the wall clock.
 *
 * Within one boot the monotonic [android.os.SystemClock.elapsedRealtime] is the only
 * measure, so neither a forward nor a backward change of the device date and time
 * shortens the wait. A boot change restarts the bounded wait in full.
 *
 * When the boot identity cannot be established (the counter is unknown on either
 * side), a persisted anchor from another process cannot be measured monotonically,
 * so the bounded wait is restarted conservatively. Inside a running process a
 * process-local monotonic anchor ([processAnchorElapsed]) then counts the wait down
 * normally: the countdown completes, and because the delay is bounded the lockout
 * can never become permanent.
 */
object LockoutClock {

    /**
     * Milliseconds the user still has to wait. A reboot, an unknown boot identity or
     * a monotonic value that went backwards all mean "wait in full" rather than
     * "free"; the result is always inside `0..delayMs`.
     */
    fun remainingMs(
        anchor: LockoutAnchor,
        delayMs: Long,
        nowElapsed: Long,
        bootNow: Int,
        processAnchorElapsed: Long? = null,
    ): Long {
        if (anchor.elapsedAt <= 0L || delayMs <= 0L) return 0L

        if (anchor.boot >= 0 && bootNow >= 0) {
            if (anchor.boot != bootNow) return delayMs
            // Same boot: monotonic time is authoritative. It never goes backwards;
            // if it appears to, fail closed instead of guessing.
            if (nowElapsed < anchor.elapsedAt) return delayMs
            return (delayMs - (nowElapsed - anchor.elapsedAt)).coerceIn(0L, delayMs)
        }

        // Boot identity unknown on at least one side. Without a process-local anchor
        // the wait is restarted in full; with one, the running process counts down.
        val local = processAnchorElapsed ?: return delayMs
        if (nowElapsed < local) return delayMs
        return (delayMs - (nowElapsed - local)).coerceIn(0L, delayMs)
    }

    /** True when a stored anchor belongs to another boot and must be re-anchored once. */
    fun needsReanchor(anchor: LockoutAnchor, bootNow: Int): Boolean =
        anchor.elapsedAt > 0L && bootNow >= 0 && anchor.boot != bootNow

    /** Restarts the wait at the current boot, keeping the failure count unchanged. */
    fun reanchor(anchor: LockoutAnchor, elapsedNow: Long, bootNow: Int): LockoutAnchor =
        anchor.copy(elapsedAt = elapsedNow, boot = bootNow)
}
