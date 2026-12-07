package io.github.electivedev.chaturbateandroid.security

/** How long the app may stay in the background before it locks itself again. */
enum class AutoLockInterval(val millis: Long) {
    IMMEDIATELY(0L),
    THIRTY_SECONDS(30_000L),
    ONE_MINUTE(60_000L),
    FIVE_MINUTES(300_000L),
    FIFTEEN_MINUTES(900_000L),
    ;

    companion object {
        val DEFAULT: AutoLockInterval = IMMEDIATELY

        fun fromName(name: String?): AutoLockInterval =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** Decides whether a return to the app has to be authenticated. Pure logic. */
object LockTiming {

    fun shouldLockOnReturn(
        backgroundedAt: Long?,
        now: Long,
        interval: AutoLockInterval,
    ): Boolean {
        if (backgroundedAt == null) return false
        if (interval == AutoLockInterval.IMMEDIATELY) return true
        // A clock that jumped backwards must never shorten the wait.
        if (now < backgroundedAt) return true
        return now - backgroundedAt >= interval.millis
    }
}
