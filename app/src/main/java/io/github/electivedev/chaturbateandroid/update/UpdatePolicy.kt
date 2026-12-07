package io.github.electivedev.chaturbateandroid.update

/** Timing rules for the automatic update check. */
object UpdatePolicy {

    /** How long a successful check suppresses the next automatic one. */
    const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

    /** Cool-down after a failed automatic check, so a broken network is not retried on every unlock. */
    const val FAILURE_RETRY_MS = 60L * 60L * 1000L

    /**
     * True when an automatic check may run: no success yet, the last success is
     * older than [CHECK_INTERVAL_MS], and no failure cool-down is still active.
     *
     * Manual checks never consult this: they stay available at any time.
     */
    fun isCheckDue(lastCheck: Long, retryAt: Long, now: Long): Boolean {
        if (retryAt > now) return false
        return lastCheck <= 0L || now - lastCheck > CHECK_INTERVAL_MS
    }
}
