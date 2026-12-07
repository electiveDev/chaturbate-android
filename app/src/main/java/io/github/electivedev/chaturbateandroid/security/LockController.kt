package io.github.electivedev.chaturbateandroid.security

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Process-wide lock state.
 *
 * One instance per process, so rotating the screen, reopening the activity or
 * an in-place configuration change cannot quietly unlock the app: only
 * [unlock] after a successful authentication clears [locked].
 */
class LockController(
    private val store: AppLockStore,
    // Monotonic: changing the device date and time must not skip a re-lock.
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {

    /** True while the app must not show its content. */
    var locked: Boolean by mutableStateOf(store.isEnabled)
        private set

    /** False until the first successful authentication of this process. */
    var hasUnlockedSinceLaunch: Boolean by mutableStateOf(false)
        private set

    private var backgroundedAt: Long? = null

    /** True when the app may compose the browser behind the lock overlay. */
    val canShowContent: Boolean get() = !locked || hasUnlockedSinceLaunch

    val isEnabled: Boolean get() = store.isEnabled

    fun onProcessStart() {
        locked = store.isEnabled
        hasUnlockedSinceLaunch = false
        backgroundedAt = null
    }

    fun onForeground() {
        if (!store.isEnabled) {
            locked = false
            backgroundedAt = null
            return
        }
        if (LockTiming.shouldLockOnReturn(backgroundedAt, clock(), store.autoLock)) {
            locked = true
        }
        backgroundedAt = null
    }

    fun onBackground() {
        if (!store.isEnabled) return
        backgroundedAt = clock()
        if (store.autoLock == AutoLockInterval.IMMEDIATELY) locked = true
    }

    fun unlock() {
        locked = false
        hasUnlockedSinceLaunch = true
        backgroundedAt = null
        store.resetFailures()
    }

    fun lockNow() {
        if (store.isEnabled) locked = true
    }

    /** Called after the lock was disabled or its storage wiped. */
    fun onLockDisabled() {
        locked = false
        hasUnlockedSinceLaunch = false
        backgroundedAt = null
    }
}
