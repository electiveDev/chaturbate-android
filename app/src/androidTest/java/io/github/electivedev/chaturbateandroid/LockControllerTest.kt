package io.github.electivedev.chaturbateandroid

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.electivedev.chaturbateandroid.security.AppLockMode
import io.github.electivedev.chaturbateandroid.security.AppLockStore
import io.github.electivedev.chaturbateandroid.security.AutoLockInterval
import io.github.electivedev.chaturbateandroid.security.LockController
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Lifecycle rules of the app lock: cold start, background, rotation and the
 * configured interval, with a controllable clock.
 */
@RunWith(AndroidJUnit4::class)
class LockControllerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var store: AppLockStore
    private var now = 1_000_000L

    @Before
    fun setUp() {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        store = AppLockStore(context, PREFS)
    }

    @After
    fun tearDown() {
        store.wipe()
    }

    private fun controller(): LockController = LockController(store) { now }

    private fun enableLock(interval: AutoLockInterval = AutoLockInterval.IMMEDIATELY) {
        runBlocking { store.setPin("4821") }
        store.enable(AppLockMode.PIN)
        store.selectAutoLock(interval)
    }

    @Test
    fun coldStartWithLockEnabledLocksTheApp() {
        enableLock()
        val controller = controller()

        controller.onProcessStart()

        assertTrue(controller.locked)
        assertFalse(controller.canShowContent)
    }

    @Test
    fun coldStartWithoutLockShowsContent() {
        val controller = controller()

        controller.onProcessStart()

        assertFalse(controller.locked)
        assertTrue(controller.canShowContent)
    }

    @Test
    fun unlockAllowsContentUntilTheNextLock() {
        enableLock()
        val controller = controller()
        controller.onProcessStart()

        controller.unlock()

        assertFalse(controller.locked)
        assertTrue(controller.canShowContent)
    }

    @Test
    fun immediatelyLocksOnBackground() {
        enableLock(AutoLockInterval.IMMEDIATELY)
        val controller = controller()
        controller.onProcessStart()
        controller.unlock()

        controller.onBackground()

        assertTrue(controller.locked)
        // The page stays alive once it was unlocked, but it is covered.
        assertTrue(controller.canShowContent)
    }

    @Test
    fun thirtySecondIntervalLocksOnlyAfterTheWait() {
        enableLock(AutoLockInterval.THIRTY_SECONDS)
        val controller = controller()
        controller.onProcessStart()
        controller.unlock()

        controller.onBackground()
        now += 29_000
        controller.onForeground()
        assertFalse(controller.locked)

        controller.onBackground()
        now += 31_000
        controller.onForeground()
        assertTrue(controller.locked)
    }

    @Test
    fun aRecreatedActivityKeepsTheLockedState() {
        enableLock()
        val controller = controller()
        controller.onProcessStart()

        // Rotation calls onStart again without a preceding onBackground and
        // without a new process start: the lock must survive it.
        controller.onForeground()

        assertTrue(controller.locked)
        assertFalse(controller.canShowContent)
    }

    @Test
    fun disablingTheLockClearsTheState() {
        enableLock()
        val controller = controller()
        controller.onProcessStart()

        store.disable()
        controller.onLockDisabled()
        controller.onForeground()

        assertFalse(controller.locked)
        assertFalse(controller.isEnabled)
    }

    @Test
    fun lockNowLocksAnUnlockedApp() {
        enableLock(AutoLockInterval.FIFTEEN_MINUTES)
        val controller = controller()
        controller.onProcessStart()
        controller.unlock()

        controller.lockNow()

        assertTrue(controller.locked)
    }

    private companion object {
        const val PREFS = "lock_controller_test"
    }
}
