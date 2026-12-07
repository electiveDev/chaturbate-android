package io.github.electivedev.chaturbateandroid.security

import android.util.Log
import io.github.electivedev.chaturbateandroid.BuildConfig

/**
 * Debug-only diagnostics for the biometric flow.
 *
 * Real devices fail in ways an emulator never shows (keystore quirks, vendor
 * prompt behaviour, cancellation ordering), so every stage reports what it was
 * doing and which exception or error code came back. Nothing secret is logged:
 * no PIN, no token, no IV, no ciphertext. Release builds do not log at all and
 * do not put the detail into the UI.
 */
object BiometricDiagnostics {

    private const val TAG = "BiometricDiag"
    private const val MAX_DETAIL = 160

    val enabled: Boolean get() = BuildConfig.DEBUG

    fun log(stage: String, error: Throwable? = null, detail: String? = null) {
        if (!enabled) return
        val line = buildString {
            append(stage)
            if (detail != null) append(" | ").append(detail)
            if (error != null) append(" | ").append(describe(error))
        }
        Log.d(TAG, line)
    }

    /** Short, secret-free description: class name plus a trimmed message. */
    fun describe(error: Throwable): String = buildString {
        append(error.javaClass.simpleName)
        val message = error.message?.replace('\n', ' ')?.trim()
        if (!message.isNullOrEmpty()) {
            append(": ")
            append(message.take(MAX_DETAIL))
        }
    }

    /** The string the UI may show in debug builds, null in release builds. */
    fun detail(error: Throwable? = null, extra: String? = null): String? {
        if (!enabled) return null
        return when {
            error != null -> describe(error)
            extra != null -> extra
            else -> null
        }
    }

    /** Human-readable name for a `BiometricPrompt` error code, for logcat only. */
    fun errorName(code: Int): String = when (code) {
        1 -> "ERROR_HW_UNAVAILABLE"
        2 -> "ERROR_UNABLE_TO_PROCESS"
        3 -> "ERROR_TIMEOUT"
        4 -> "ERROR_NO_SPACE"
        5 -> "ERROR_CANCELED"
        7 -> "ERROR_LOCKOUT"
        9 -> "ERROR_LOCKOUT_PERMANENT"
        10 -> "ERROR_USER_CANCELED"
        11 -> "ERROR_NO_BIOMETRICS"
        12 -> "ERROR_HW_NOT_PRESENT"
        13 -> "ERROR_NEGATIVE_BUTTON"
        14 -> "ERROR_NO_DEVICE_CREDENTIAL"
        15 -> "ERROR_SECURITY_UPDATE_REQUIRED"
        else -> "ERROR_$code"
    }
}
