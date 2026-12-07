package io.github.electivedev.chaturbateandroid.security

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
 *
 * Keystore work is deliberately never done on the main thread: the encrypted
 * verifier is read once by [preload] on a background dispatcher and cached in
 * memory, and the composables read the cached [pinLength] instead of decrypting
 * on every recomposition. The cache is only an in-memory copy of data this
 * process may already read; invalidating the Keystore key still makes the
 * verifier unreadable on the next load.
 */
class AppLockStore(
    context: Context,
    prefsName: String = PREFS_NAME,
) {

    private val appContext = context.applicationContext

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    private val verifierLock = Any()
    private var verifier: PinVerifier? = null
    private var verifierLoaded: Boolean = false

    var mode: AppLockMode by mutableStateOf(AppLockMode.fromName(prefs.getString(KEY_MODE, null)))
        private set

    var autoLock: AutoLockInterval by mutableStateOf(
        AutoLockInterval.fromName(prefs.getString(KEY_AUTO_LOCK, null)),
    )
        private set

    /** True when a PIN was configured but its verifier can no longer be read. */
    var verifierUnreadable: Boolean by mutableStateOf(false)
        private set

    /** Number of digits of the stored PIN, known once the verifier is loaded. */
    var pinLength: Int by mutableIntStateOf(0)
        private set

    /** True when a verifier is stored, loaded or not. */
    var hasPinConfigured: Boolean by mutableStateOf(prefs.contains(KEY_PIN))
        private set

    /** Persisted failure counter, observable so the countdown can react to it. */
    var failures: Int by mutableIntStateOf(prefs.getInt(KEY_FAILURES, 0))
        private set

    /** Persisted timestamp of the last failed attempt. */
    var lastFailureAt: Long by mutableLongStateOf(prefs.getLong(KEY_LAST_FAILURE, 0L))
        private set

    /** Monotonic time of the last failed attempt, valid within its boot. */
    private var lastFailureElapsed: Long = prefs.getLong(KEY_LAST_FAILURE_ELAPSED, 0L)

    /** Boot counter the failure belongs to, -1 when unknown. */
    private var failureBoot: Int = prefs.getInt(KEY_FAILURE_BOOT, -1)

    /** The boot never changes while this process lives; read it once. */
    private val processBootCount: Int by lazy {
        runCatching {
            Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT)
        }.getOrDefault(-1)
    }

    val isEnabled: Boolean get() = mode != AppLockMode.DISABLED

    val hasPin: Boolean get() = hasPinConfigured

    fun remainingLockoutMs(
        now: Long = System.currentTimeMillis(),
        elapsedNow: Long = SystemClock.elapsedRealtime(),
        bootNow: Int = processBootCount,
    ): Long = LockoutClock.remainingMs(
        anchor = anchor(),
        delayMs = LockoutPolicy.delayFor(failures),
        nowWall = now,
        nowElapsed = elapsedNow,
        bootNow = bootNow,
    )

    /**
     * A failure recorded in an earlier boot cannot be measured monotonically any
     * more. Restart the wait once at the current boot instead of trusting a wall
     * clock the user can set, so the lockout can neither be skipped nor last forever.
     */
    fun reconcileLockoutClock(
        now: Long = System.currentTimeMillis(),
        elapsedNow: Long = SystemClock.elapsedRealtime(),
        bootNow: Int = processBootCount,
    ) {
        if (lastFailureAt <= 0L) return
        if (LockoutPolicy.delayFor(failures) <= 0L) return
        val current = anchor()
        if (!LockoutClock.needsReanchor(current, bootNow)) return
        val updated = LockoutClock.reanchor(current, now, elapsedNow, bootNow)
        lastFailureAt = updated.wallAt
        lastFailureElapsed = updated.elapsedAt
        failureBoot = updated.boot
        prefs.edit {
            putLong(KEY_LAST_FAILURE, updated.wallAt)
            putLong(KEY_LAST_FAILURE_ELAPSED, updated.elapsedAt)
            putInt(KEY_FAILURE_BOOT, updated.boot)
        }
    }

    private fun anchor(): LockoutAnchor =
        LockoutAnchor(failures, lastFailureAt, lastFailureElapsed, failureBoot)


    /**
     * Reads and caches the encrypted verifier once, off the main thread. Safe to
     * call repeatedly; later calls return immediately.
     */
    suspend fun preload() {
        withContext(Dispatchers.IO) { ensureVerifier() }
    }

    /** Stores a new PIN verifier. Hashing and encryption run off the main thread. */
    suspend fun setPin(pin: String) {
        val salt = PinHasher.newSalt()
        val created = withContext(Dispatchers.IO) {
            val digest = PinHasher.hash(pin, salt)
            val payload = ByteBuffer.allocate(4 + 1 + salt.size + digest.size)
                .putInt(PinHasher.ITERATIONS)
                .put(pin.length.toByte())
                .put(salt)
                .put(digest)
                .array()
            val encrypted = KeystoreVault.encrypt(payload)
            Pair(encrypted, digest)
        }
        val encrypted = created.first

        prefs.edit {
            if (encrypted == null) {
                remove(KEY_PIN)
            } else {
                putString(KEY_PIN, Base64.getEncoder().encodeToString(encrypted))
            }
        }
        synchronized(verifierLock) {
            verifier = if (encrypted == null) {
                null
            } else {
                PinVerifier(PinHasher.ITERATIONS, pin.length, salt, created.second)
            }
            verifierLoaded = true
        }
        pinLength = if (encrypted == null) 0 else pin.length
        hasPinConfigured = encrypted != null
        verifierUnreadable = encrypted == null
        resetFailures()
    }

    suspend fun verifyPin(pin: String): Boolean {
        // Enforced here as well, so no caller can bypass the persisted lockout.
        if (remainingLockoutMs() > 0L) return false
        val current = withContext(Dispatchers.IO) { ensureVerifier() } ?: return false
        if (pin.length != current.pinLength) return false
        return withContext(Dispatchers.Default) {
            PinHasher.verify(pin, current.salt, current.digest, current.iterations)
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
            remove(KEY_LAST_FAILURE_ELAPSED)
            remove(KEY_FAILURE_BOOT)
        }
        synchronized(verifierLock) {
            verifier = null
            verifierLoaded = true
        }
        pinLength = 0
        hasPinConfigured = false
        verifierUnreadable = false
        mode = AppLockMode.DISABLED
        KeystoreVault.deleteKey()
    }

    fun recordFailure(
        now: Long = System.currentTimeMillis(),
        elapsedNow: Long = SystemClock.elapsedRealtime(),
        bootNow: Int = processBootCount,
    ) {
        val next = failures + 1
        prefs.edit {
            putInt(KEY_FAILURES, next)
            putLong(KEY_LAST_FAILURE, now)
            putLong(KEY_LAST_FAILURE_ELAPSED, elapsedNow)
            putInt(KEY_FAILURE_BOOT, bootNow)
        }
        failures = next
        lastFailureAt = now
        lastFailureElapsed = elapsedNow
        failureBoot = bootNow
    }

    fun resetFailures() {
        prefs.edit {
            remove(KEY_FAILURES)
            remove(KEY_LAST_FAILURE)
            remove(KEY_LAST_FAILURE_ELAPSED)
            remove(KEY_FAILURE_BOOT)
        }
        failures = 0
        lastFailureAt = 0L
        lastFailureElapsed = 0L
        failureBoot = -1
    }

    /** Removes every trace of the lock, including the keystore key. */
    fun wipe() {
        prefs.edit { clear() }
        synchronized(verifierLock) {
            verifier = null
            verifierLoaded = true
        }
        mode = AppLockMode.DISABLED
        autoLock = AutoLockInterval.DEFAULT
        verifierUnreadable = false
        pinLength = 0
        hasPinConfigured = false
        failures = 0
        lastFailureAt = 0L
        lastFailureElapsed = 0L
        failureBoot = -1
    }

    /** Reads the sealed verifier once. Callers must be off the main thread. */
    private fun ensureVerifier(): PinVerifier? {
        synchronized(verifierLock) {
            if (verifierLoaded) return verifier
            val loaded = if (prefs.contains(KEY_PIN)) readVerifier() else null
            verifier = loaded
            verifierLoaded = true
            pinLength = loaded?.pinLength ?: 0
            hasPinConfigured = prefs.contains(KEY_PIN)
            return loaded
        }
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
        val digits = buffer.get().toInt() and 0xFF
        val salt = ByteArray(PinHasher.SALT_BYTES).also(buffer::get)
        val digest = ByteArray(buffer.remaining()).also(buffer::get)
        if (iterations <= 0 || digest.isEmpty()) return null
        return PinVerifier(iterations, digits, salt, digest)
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
        private const val KEY_LAST_FAILURE_ELAPSED = "last_failure_elapsed"
        private const val KEY_FAILURE_BOOT = "failure_boot"
    }
}
