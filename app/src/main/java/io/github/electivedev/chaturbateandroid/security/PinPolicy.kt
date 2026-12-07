package io.github.electivedev.chaturbateandroid.security

/** Rules for the app-lock PIN: digits only, four to eight of them. */
object PinPolicy {

    const val MIN_LENGTH: Int = 4
    const val MAX_LENGTH: Int = 8

    fun isValid(pin: String): Boolean =
        pin.length in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }

    /** True once no further digit may be appended. */
    fun isComplete(pin: String): Boolean = pin.length >= MAX_LENGTH
}
