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

    /** Monotonic time of the last failed attempt, valid within its boot. Observable. */
    var lastFailureElapsed: Long by mutableLongStateOf(loadLastFailureElapsed())
        private set

    /** Boot counter the failure belongs to, -1 when unknown. */
    private var failureBoot: Int = loadFailureBoot()

    /**
     * Process-local monotonic anchor used when the boot identity cannot be
     * established across process restarts. Null until the first failure or the
     * first reconcile of this process.
     */
    private var processAnchorElapsed: Long? = null

    /** The boot never changes while this process lives; read it once. */
    private val processBootCount: Int by lazy {
        runCatching {
            Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT)
        }.getOrDefault(-1)
    }

    init {
        // Legacy anchors stored only the wall clock. Their boot identity is unknown,
        // so they are turned into an unknown-boot monotonic anchor (conservative full
        // wait), and the wall-clock key is dropped: it must never drive lockout expiry.
        //
        // The migrated anchor is persisted immediately. Remembering it only in memory
        // would lose it on a force-stop: the next process would then read no anchor
        // at all, and the lockout gate would pass while the persisted failure counter
        // still demands a wait, giving one unthrottled PIN attempt. Persisting
        // (elapsedAt = 1, boot = -1) keeps every LockoutClock branch on "unknown boot",
        // which re-imposes the full bounded delay after any restart.
        if (lastFailureElapsed <= 0L && prefs.getLong(KEY_LAST_FAILURE_LEGACY, 0L) > 0L) {
            lastFailureElapsed = MIGRATED_ANCHOR_ELAPSED
            failureBoot = UNKNOWN_BOOT
            prefs.edit {
                putLong(KEY_LAST_FAILURE_ELAPSED, MIGRATED_ANCHOR_ELAPSED)
                putInt(KEY_FAILURE_BOOT, UNKNOWN_BOOT)
                remove(KEY_LAST_FAILURE_LEGACY)
            }
        }
    }

    private fun loadLastFailureElapsed(): Long = prefs.getLong(KEY_LAST_FAILURE_ELAPSED, 0L)

    private fun loadFailureBoot(): Int = prefs.getInt(KEY_FAILURE_BOOT, -1)

    val isEnabled: Boolean get() = mode != AppLockMode.DISABLED

    val hasPin: Boolean get() = hasPinConfigured

    fun remainingLockoutMs(
        elapsedNow: Long = SystemClock.elapsedRealtime(),
        bootNow: Int = processBootCount,
    ): Long = LockoutClock.remainingMs(
        anchor = anchor(),
        delayMs = LockoutPolicy.delayFor(failures),
        nowElapsed = elapsedNow,
        bootNow = bootNow,
        processAnchorElapsed = processAnchorElapsed,
    )

    /**
     * Called once per process. A failure recorded in an earlier boot cannot be
     * measured monotonically any more, so the bounded wait is restarted once at the
     * current boot. When the boot identity cannot be established at all, the wait is
     * restarted on a process-local monotonic anchor instead; the wall clock is never
     * consulted, so the lockout can neither be skipped nor last forever.
     */
    fun reconcileLockoutClock(
        elapsedNow: Long = SystemClock.elapsedRealtime(),
        bootNow: Int = processBootCount,
    ) {
        if (lastFailureElapsed <= 0L) return
        if (LockoutPolicy.delayFor(failures) <= 0L) return
        val current = anchor()
        if (LockoutClock.needsReanchor(current, bootNow)) {
            val updated = LockoutClock.reanchor(current, elapsedNow, bootNow)
            persistAnchor(updated)
        } else if (current.boot < 0 || bootNow < 0) {
            if (processAnchorElapsed == null) processAnchorElapsed = elapsedNow
        }
    }

    private fun anchor(): LockoutAnchor =
        LockoutAnchor(failures, lastFailureElapsed, failureBoot)

    private fun persistAnchor(anchor: LockoutAnchor) {
        lastFailureElapsed = anchor.elapsedAt
        failureBoot = anchor.boot
        prefs.edit {
            putLong(KEY_LAST_FAILURE_ELAPSED, anchor.elapsedAt)
            putInt(KEY_FAILURE_BOOT, anchor.boot)
            remove(KEY_LAST_FAILURE_LEGACY)
        }
    }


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
            remove(KEY_LAST_FAILURE_ELAPSED)
            remove(KEY_FAILURE_BOOT)
            remove(KEY_LAST_FAILURE_LEGACY)
        }
        synchronized(verifierLock) {
            verifier = null
            verifierLoaded = true
        }
        pinLength = 0
        hasPinConfigured = false
        verifierUnreadable = false
        mode = AppLockMode.DISABLED
        failures = 0
        lastFailureElapsed = 0L
        failureBoot = -1
        processAnchorElapsed = null
        KeystoreVault.deleteKey()
    }

    fun recordFailure(
        elapsedNow: Long = SystemClock.elapsedRealtime(),
        bootNow: Int = processBootCount,
    ) {
        val next = failures + 1
        prefs.edit {
            putInt(KEY_FAILURES, next)
            putLong(KEY_LAST_FAILURE_ELAPSED, elapsedNow)
            putInt(KEY_FAILURE_BOOT, bootNow)
            remove(KEY_LAST_FAILURE_LEGACY)
        }
        failures = next
        lastFailureElapsed = elapsedNow
        failureBoot = bootNow
        // Within this process the wait counts down from this anchor even when the
        // boot identity is unknown.
        processAnchorElapsed = elapsedNow
    }

    fun resetFailures() {
        prefs.edit {
            remove(KEY_FAILURES)
            remove(KEY_LAST_FAILURE_ELAPSED)
            remove(KEY_FAILURE_BOOT)
            remove(KEY_LAST_FAILURE_LEGACY)
        }
        failures = 0
        lastFailureElapsed = 0L
        failureBoot = -1
        processAnchorElapsed = null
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
        lastFailureElapsed = 0L
        failureBoot = -1
        processAnchorElapsed = null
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
        private const val KEY_LAST_FAILURE_ELAPSED = "last_failure_elapsed"
        private const val KEY_FAILURE_BOOT = "failure_boot"

        /** Wall-clock key written by older versions; read once for migration, never used. */
        private const val KEY_LAST_FAILURE_LEGACY = "last_failure_at"

        /** Boot counter value meaning "this anchor's boot is unknown". */
        private const val UNKNOWN_BOOT = -1

        /**
         * Anchor written for a migrated wall-clock failure: a positive value (so the
         * anchor exists and fails closed) that belongs to no measurable boot.
         */
        private const val MIGRATED_ANCHOR_ELAPSED = 1L
    }
}
