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
        repeat(5) { store.recordFailure(now = 1_000L, elapsedNow = 1_000L, bootNow = 1) }

        val reopened = AppLockStore(context, PREFS)

        assertEquals(5, reopened.failures)
        assertEquals(
            30_000L,
            reopened.remainingLockoutMs(now = 1_000L, elapsedNow = 1_000L, bootNow = 1),
        )
    }

    @Test
    fun rebootRestartsWithAFullWaitInsteadOfTrustingTheWallClock() = runBlocking {
        store.setPin("4821")
        repeat(5) {
            store.recordFailure(now = 1_000L, elapsedNow = 5_000L, bootNow = 1)
        }
        val reopened = AppLockStore(context, PREFS)

        // A day later, new boot: the wall clock must not shorten the lockout.
        assertEquals(
            30_000L,
            reopened.remainingLockoutMs(now = 86_401_000L, elapsedNow = 1_000L, bootNow = 2),
        )

        reopened.reconcileLockoutClock(now = 86_401_000L, elapsedNow = 1_000L, bootNow = 2)
        assertEquals(
            30_000L,
            reopened.remainingLockoutMs(now = 86_401_000L, elapsedNow = 1_000L, bootNow = 2),
        )
        // From the re-anchor on, the wait ends monotonically like within any boot.
        assertEquals(
            20_000L,
            reopened.remainingLockoutMs(now = 86_401_000L, elapsedNow = 11_000L, bootNow = 2),
        )
    }

    @Test
    fun successResetsTheFailureCounter() = runBlocking {
        store.setPin("4821")
        repeat(6) { store.recordFailure(now = 1_000L, elapsedNow = 1_000L, bootNow = 1) }

        store.verifyPin("4821")
        store.resetFailures()

        assertEquals(0, store.failures)
        assertEquals(0L, store.remainingLockoutMs(now = 1_000L, elapsedNow = 1_000L, bootNow = 1))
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

    private companion object {
        const val PREFS = "app_lock_test"
    }
}
