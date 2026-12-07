package io.github.electivedev.chaturbateandroid.security

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.util.Base64

/** Which authentication the app asks for when it is locked. */
enum class AppLockMode {
    DISABLED,
    PIN,
    BIOMETRIC,
    ;

    companion object {
        fun fromName(name: String?): AppLockMode =
            entries.firstOrNull { it.name == name } ?: DISABLED
    }
}

/**
 * Local, app-private storage for the app lock.
 *
 * The PIN is stored only as a PBKDF2 verifier (salt, iteration count and
 * digest), and that verifier is encrypted with a key that never leaves the
 * Android Keystore. Failure counters are stored in the clear on purpose: they
 * contain no secret, and keeping them persisted is what makes the rate limit
 * survive a restart.
 */
class AppLockStore(
    context: Context,
    prefsName: String = PREFS_NAME,
) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    var mode: AppLockMode by mutableStateOf(AppLockMode.fromName(prefs.getString(KEY_MODE, null)))
        private set

    var autoLock: AutoLockInterval by mutableStateOf(
        AutoLockInterval.fromName(prefs.getString(KEY_AUTO_LOCK, null)),
    )
        private set

    /** True when a PIN was configured but its verifier can no longer be read. */
    var verifierUnreadable: Boolean = false
        private set

    val isEnabled: Boolean get() = mode != AppLockMode.DISABLED

    /** Number of digits the stored PIN has; zero when no PIN is configured. */
    val pinLength: Int
        get() = readVerifier()?.pinLength ?: 0

    val hasPin: Boolean get() = prefs.contains(KEY_PIN) && (verifierUnreadable || readVerifier() != null)

    val failures: Int get() = prefs.getInt(KEY_FAILURES, 0)

    val lastFailureAt: Long get() = prefs.getLong(KEY_LAST_FAILURE, 0L)

    fun remainingLockoutMs(now: Long = System.currentTimeMillis()): Long =
        LockoutPolicy.remainingMs(failures, lastFailureAt, now)

    /** Stores a new PIN verifier. Hashing runs off the main thread. */
    suspend fun setPin(pin: String) {
        val salt = PinHasher.newSalt()
        val digest = withContext(Dispatchers.Default) { PinHasher.hash(pin, salt) }
        val payload = ByteBuffer.allocate(4 + 1 + salt.size + digest.size)
            .putInt(PinHasher.ITERATIONS)
            .put(pin.length.toByte())
            .put(salt)
            .put(digest)
            .array()
        val sealed = KeystoreVault.encrypt(payload)
        prefs.edit {
            if (sealed == null) {
                remove(KEY_PIN)
            } else {
                putString(KEY_PIN, Base64.getEncoder().encodeToString(sealed))
            }
        }
        verifierUnreadable = sealed == null
        resetFailures()
    }

    suspend fun verifyPin(pin: String): Boolean {
        val verifier = readVerifier() ?: return false
        if (pin.length != verifier.pinLength) return false
        return withContext(Dispatchers.Default) {
            PinHasher.verify(pin, verifier.salt, verifier.digest, verifier.iterations)
        }
    }

    fun enable(mode: AppLockMode) {
        this.mode = mode
        prefs.edit { putString(KEY_MODE, mode.name) }
    }

    fun selectAutoLock(interval: AutoLockInterval) {
        autoLock = interval
        prefs.edit { putString(KEY_AUTO_LOCK, interval.name) }
    }

    /** Turns the lock off and forgets the PIN and the failure history. */
    fun disable() {
        prefs.edit {
            putString(KEY_MODE, AppLockMode.DISABLED.name)
            remove(KEY_PIN)
            remove(KEY_FAILURES)
            remove(KEY_LAST_FAILURE)
        }
        mode = AppLockMode.DISABLED
        verifierUnreadable = false
        KeystoreVault.deleteKey()
    }

    fun recordFailure(now: Long = System.currentTimeMillis()) {
        prefs.edit {
            putInt(KEY_FAILURES, failures + 1)
            putLong(KEY_LAST_FAILURE, now)
        }
    }

    fun resetFailures() {
        prefs.edit {
            remove(KEY_FAILURES)
            remove(KEY_LAST_FAILURE)
        }
    }

    /** Removes every trace of the lock, including the keystore key. */
    fun wipe() {
        prefs.edit { clear() }
        mode = AppLockMode.DISABLED
        autoLock = AutoLockInterval.DEFAULT
        verifierUnreadable = false
    }

    private fun readVerifier(): PinVerifier? {
        val stored = prefs.getString(KEY_PIN, null) ?: return null
        val sealed = runCatching { Base64.getDecoder().decode(stored) }.getOrNull() ?: return null
        val payload = KeystoreVault.decrypt(sealed)
        if (payload == null) {
            verifierUnreadable = true
            return null
        }
        if (payload.size < 5 + PinHasher.SALT_BYTES) return null
        val buffer = ByteBuffer.wrap(payload)
        val iterations = buffer.int
        val pinLength = buffer.get().toInt() and 0xFF
        val salt = ByteArray(PinHasher.SALT_BYTES).also(buffer::get)
        val digest = ByteArray(buffer.remaining()).also(buffer::get)
        if (iterations <= 0 || digest.isEmpty()) return null
        return PinVerifier(iterations, pinLength, salt, digest)
    }

    private data class PinVerifier(
        val iterations: Int,
        val pinLength: Int,
        val salt: ByteArray,
        val digest: ByteArray,
    )

    companion object {
        const val PREFS_NAME = "app_lock"
        const val KEY_MODE = "mode"
        const val KEY_AUTO_LOCK = "auto_lock"
        const val KEY_PIN = "pin_verifier"
        private const val KEY_FAILURES = "failures"
        private const val KEY_LAST_FAILURE = "last_failure_at"
    }
}
