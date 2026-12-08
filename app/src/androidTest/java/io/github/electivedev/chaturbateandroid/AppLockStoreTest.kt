package io.github.electivedev.chaturbateandroid

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.electivedev.chaturbateandroid.security.AppLockMode
import io.github.electivedev.chaturbateandroid.security.AppLockStore
import io.github.electivedev.chaturbateandroid.security.AutoLockInterval
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises the real on-device storage: Android Keystore, encrypted verifier
 * and persisted rate-limit counters.
 */
@RunWith(AndroidJUnit4::class)
class AppLockStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var store: AppLockStore

    @Before
    fun setUp() {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        store = AppLockStore(context, PREFS)
    }

    @After
    fun tearDown() {
        store.wipe()
    }

    @Test
    fun pinIsStoredHashedAndVerifies() = runBlocking {
        store.setPin("4821")

        assertTrue(store.verifyPin("4821"))
        assertFalse(store.verifyPin("4822"))
        assertFalse(store.verifyPin("48210"))
        assertEquals(4, store.pinLength)
    }

    @Test
    fun pinNeverAppearsInPlaintext() = runBlocking {
        store.setPin("739104")

        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(AppLockStore.KEY_PIN, null)

        assertTrue(raw != null && raw.isNotEmpty())
        assertFalse(raw!!.contains("739104"))
    }

    @Test
    fun eightDigitPinIsSupported() = runBlocking {
        store.setPin("12345678")

        assertEquals(8, store.pinLength)
        assertTrue(store.verifyPin("12345678"))
        assertFalse(store.verifyPin("1234567"))
    }

    @Test
    fun modeAndIntervalSurviveANewInstance() = runBlocking {
        store.setPin("4821")
        store.enable(AppLockMode.PIN)
        store.selectAutoLock(AutoLockInterval.FIVE_MINUTES)

        val reopened = AppLockStore(context, PREFS)

        assertEquals(AppLockMode.PIN, reopened.mode)
        assertEquals(AutoLockInterval.FIVE_MINUTES, reopened.autoLock)
        assertTrue(reopened.isEnabled)
    }

    @Test
    fun failureCounterSurvivesANewInstance() = runBlocking {
        store.setPin("4821")
        repeat(5) { store.recordFailure(elapsedNow = 1_000L, bootNow = 1) }

        val reopened = AppLockStore(context, PREFS)

        assertEquals(5, reopened.failures)
        assertEquals(
            30_000L,
            reopened.remainingLockoutMs(elapsedNow = 1_000L, bootNow = 1),
        )
    }

    @Test
    fun rebootRestartsWithAFullWaitAndThenCountsDownMonotonically() = runBlocking {
        store.setPin("4821")
        repeat(5) {
            store.recordFailure(elapsedNow = 5_000L, bootNow = 1)
        }
        val reopened = AppLockStore(context, PREFS)

        // New boot: the persisted anchor belongs to another boot, so the bounded wait
        // restarts in full. No wall clock is involved at any point.
        assertEquals(
            30_000L,
            reopened.remainingLockoutMs(elapsedNow = 1_000L, bootNow = 2),
        )

        reopened.reconcileLockoutClock(elapsedNow = 1_000L, bootNow = 2)
        assertEquals(
            30_000L,
            reopened.remainingLockoutMs(elapsedNow = 1_000L, bootNow = 2),
        )
        // From the re-anchor on, the wait ends monotonically like within any boot.
        assertEquals(
            20_000L,
            reopened.remainingLockoutMs(elapsedNow = 11_000L, bootNow = 2),
        )
    }

    @Test
    fun unknownBootIdentityRestartsTheBoundedWaitOnAProcessLocalAnchor() = runBlocking {
        store.setPin("4821")
        repeat(5) { store.recordFailure(elapsedNow = 5_000L, bootNow = -1) }
        val reopened = AppLockStore(context, PREFS)

        // Boot counter unavailable: an anchor persisted by another process cannot be
        // measured monotonically, so a fresh process restarts the full bounded wait.
        assertEquals(
            30_000L,
            reopened.remainingLockoutMs(elapsedNow = 60_000L, bootNow = -1),
        )

        reopened.reconcileLockoutClock(elapsedNow = 60_000L, bootNow = -1)
        // Inside the running process the countdown then completes normally.
        assertEquals(30_000L, reopened.remainingLockoutMs(elapsedNow = 60_000L, bootNow = -1))
        assertEquals(20_000L, reopened.remainingLockoutMs(elapsedNow = 70_000L, bootNow = -1))
        assertEquals(0L, reopened.remainingLockoutMs(elapsedNow = 90_000L, bootNow = -1))
    }

    @Test
    fun successResetsTheFailureCounter() = runBlocking {
        store.setPin("4821")
        repeat(6) { store.recordFailure(elapsedNow = 1_000L, bootNow = 1) }

        store.verifyPin("4821")
        store.resetFailures()

        assertEquals(0, store.failures)
        assertEquals(0L, store.remainingLockoutMs(elapsedNow = 1_000L, bootNow = 1))
    }

    @Test
    fun disablingRemovesThePinAndTheLock() = runBlocking {
        store.setPin("4821")
        store.enable(AppLockMode.PIN)

        store.disable()

        assertEquals(AppLockMode.DISABLED, store.mode)
        assertFalse(store.isEnabled)
        assertEquals(0, store.pinLength)
        assertFalse(store.verifyPin("4821"))
    }

    @Test
    fun aNewPinReplacesTheOldOne() = runBlocking {
        store.setPin("4821")
        store.setPin("907513")

        assertEquals(6, store.pinLength)
        assertTrue(store.verifyPin("907513"))
        assertFalse(store.verifyPin("4821"))
    }

    @Test
    fun legacyWallClockAnchorIsMigratedPersistentlyAndSurvivesARestart() = runBlocking {
        store.setPin("4821")
        store.enable(AppLockMode.PIN)

        // The state the previous app version leaves behind: a wall-clock anchor and
        // a failure counter, but no monotonic keys. The key names are the private
        // constants of AppLockStore.
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("last_failure_at", 1_700_000_000_000L)
            .putInt("failures", 6)
            .remove("last_failure_elapsed")
            .remove("failure_boot")
            .commit()

        val migrated = AppLockStore(context, PREFS)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        // The migration is persisted, not just remembered in memory.
        assertTrue(prefs.getLong("last_failure_elapsed", 0L) > 0L)
        assertEquals(-1, prefs.getInt("failure_boot", Int.MIN_VALUE))
        assertFalse(prefs.contains("last_failure_at"))
        assertEquals(6, migrated.failures)

        // A process restart (a new instance) must still be locked out in full, and
        // the correct PIN must not be accepted while that wait runs.
        val restarted = AppLockStore(context, PREFS)
        assertTrue(restarted.remainingLockoutMs() > 0L)
        assertFalse(restarted.verifyPin("4821"))
    }

    private companion object {
        const val PREFS = "app_lock_test"
    }
}
