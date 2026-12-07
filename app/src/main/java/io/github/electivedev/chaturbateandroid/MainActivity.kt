package io.github.electivedev.chaturbateandroid

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import io.github.electivedev.chaturbateandroid.data.AppSettings
import io.github.electivedev.chaturbateandroid.data.BrowserDataCleaner
import io.github.electivedev.chaturbateandroid.security.AppLock
import io.github.electivedev.chaturbateandroid.security.AppLockStore
import io.github.electivedev.chaturbateandroid.security.BiometricUnlock
import io.github.electivedev.chaturbateandroid.security.KeystoreVault
import io.github.electivedev.chaturbateandroid.security.LockController
import io.github.electivedev.chaturbateandroid.ui.AppRoot
import io.github.electivedev.chaturbateandroid.ui.MessageBus
import io.github.electivedev.chaturbateandroid.ui.theme.ChaturbateAndroidTheme
import io.github.electivedev.chaturbateandroid.web.BrowserController
import io.github.electivedev.chaturbateandroid.web.BrowserNotice

class MainActivity : FragmentActivity() {

    private lateinit var settings: AppSettings
    private lateinit var controller: BrowserController
    private lateinit var lockStore: AppLockStore
    private lateinit var lockController: LockController
    private lateinit var biometric: BiometricUnlock
    private val messageBus = MessageBus()

    /** Set while an external browser/app is opened, so that is not treated as leaving. */
    private var externalActivityStarted = false

    /** Set while Android's runtime-permission controller is in front of the app. */
    private var runtimePermissionRequestInFlight = false

    /** Set when the user leaves with Home/Recents: the task and process end. */
    private var quitRequested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        settings = AppSettings(applicationContext)
        lockController = AppLock.init(applicationContext)
        lockStore = AppLock.store
        biometric = AppLock.biometric
        applyRecentsPrivacy()

        controller = BrowserController(
            activity = this,
            settings = settings,
            onExternalUrl = { url -> openExternally(url) },
            onNotice = { notice ->
                val text = when (notice) {
                    BrowserNotice.BLOCKED_LINK -> R.string.notice_blocked_link
                    BrowserNotice.SAFE_BROWSING -> R.string.notice_safe_browsing
                }
                messageBus.show(getString(text))
            },
        )
        controller.restoreUrl(savedInstanceState?.getString(STATE_URL))

        setContent {
            ChaturbateAndroidTheme(themeMode = settings.themeMode) {
                AppRoot(
                    controller = controller,
                    settings = settings,
                    messageBus = messageBus,
                    lockStore = lockStore,
                    lockController = lockController,
                    biometric = biometric,
                    onResetProtectedData = ::resetProtectedData,
                    onRuntimePermissionRequestChanged = { inFlight ->
                        runtimePermissionRequestInFlight = inFlight
                    },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        lockController.onForeground()
        applyRecentsPrivacy()
    }

    override fun onStop() {
        super.onStop()
        // Rotating or otherwise recreating the activity is not "leaving the app".
        if (!isChangingConfigurations) lockController.onBackground()
    }

    override fun onResume() {
        super.onResume()
        externalActivityStarted = false
        controller.onActivityResumed()
    }

    override fun onPause() {
        super.onPause()
        controller.onActivityPaused()
    }

    override fun onDestroy() {
        controller.destroy()
        super.onDestroy()
        if (quitRequested) {
            // Home means quit: no cached WebView, no background audio.
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_URL, controller.saveUrl())
        super.onSaveInstanceState(outState)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Home or Recents: stop playback and remove the task instead of keeping
        // the page (or a small window) alive in the background. The permission
        // controller is a system activity and must not trigger this path.
        if (!ActivityLeavePolicy.shouldQuitOnUserLeaveHint(
                externalActivityStarted = externalActivityStarted,
                isFinishing = isFinishing,
                runtimePermissionRequestInFlight = runtimePermissionRequestInFlight,
            )
        ) {
            return
        }
        quitRequested = true
        finishAndRemoveTask()
    }

    /**
     * With the app lock enabled the recent-apps thumbnail must not show the
     * page. Android 13 added a precise switch for that; older releases only
     * offer FLAG_SECURE, which also blocks screenshots while the app is open.
     */
    internal fun applyRecentsPrivacy() {
        if (!::lockStore.isInitialized) return
        val hide = lockStore.isEnabled
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!hide)
        } else if (hide) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /**
     * The only recovery from a forgotten PIN: drop the lock, the settings and
     * the site session, then end the task so the app starts from scratch.
     */
    private fun resetProtectedData() {
        lockStore.wipe()
        biometric.forgetToken()
        KeystoreVault.deleteKey()
        AppSettings(applicationContext).wipe()
        BrowserDataCleaner.clear(applicationContext, controller.webView)
        lockController.onLockDisabled()
        quitRequested = true
        finishAndRemoveTask()
    }

    private fun openExternally(url: String) {
        externalActivityStarted = true
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
            .onFailure {
                externalActivityStarted = false
                messageBus.show(getString(R.string.notice_no_app_for_link))
            }
    }

    private companion object {
        const val STATE_URL = "browser_url"
    }
}
