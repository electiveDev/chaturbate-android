package io.github.electivedev.chaturbateandroid.security

import android.content.Context

/**
 * Process-wide holder for the app lock.
 *
 * The first activity that is created initialises it; every later activity of
 * the same process reuses the same controller, so a configuration change keeps
 * the current lock state instead of silently unlocking the app.
 */
object AppLock {

    private var instance: LockController? = null

    @Volatile
    private var storeRef: AppLockStore? = null

    @Volatile
    private var biometricRef: BiometricUnlock? = null

    val store: AppLockStore get() = requireNotNull(storeRef) { "AppLock.init was not called" }

    val biometric: BiometricUnlock
        get() = requireNotNull(biometricRef) { "AppLock.init was not called" }

    /** Starts the lock once per process and returns the shared controller. */
    fun init(context: Context): LockController {
        instance?.let { return it }
        synchronized(this) {
            instance?.let { return it }
            val app = context.applicationContext
            val store = AppLockStore(app)
            store.reconcileLockoutClock()
            storeRef = store
            biometricRef = BiometricUnlock(app)
            return LockController(store).also { controller ->
                controller.onProcessStart()
                instance = controller
            }
        }
    }

    val controller: LockController get() = requireNotNull(instance) { "AppLock.init was not called" }
}
