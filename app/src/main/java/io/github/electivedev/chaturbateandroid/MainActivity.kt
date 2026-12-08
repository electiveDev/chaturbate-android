package io.github.electivedev.chaturbateandroid

import android.app.KeyguardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import io.github.electivedev.chaturbateandroid.data.AppSettings
import io.github.electivedev.chaturbateandroid.security.AppLock
import io.github.electivedev.chaturbateandroid.security.AppLockStore
import io.github.electivedev.chaturbateandroid.security.BiometricUnlock
import io.github.electivedev.chaturbateandroid.security.KeystoreVault
import io.github.electivedev.chaturbateandroid.security.LockController
import io.github.electivedev.chaturbateandroid.security.RecoveryAuthenticator
import io.github.electivedev.chaturbateandroid.ui.AppRoot
import io.github.electivedev.chaturbateandroid.ui.MessageBus
import io.github.electivedev.chaturbateandroid.ui.theme.ChaturbateAndroidTheme
import io.github.electivedev.chaturbateandroid.web.BrowserController
import io.github.electivedev.chaturbateandroid.web.BrowserNotice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity(), RecoveryAuthenticator {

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

    /**
     * Set while the destructive recovery runs: the lock overlay and the
     * recents-thumbnail suppression stay in place until the task is gone, so no
     * page content can appear or be captured during the wipe.
     */
    private var terminating = false

    private val keyguardManager: KeyguardManager? by lazy {
        getSystemService(KeyguardManager::class.java)
    }

    private var pendingRecoveryResult: ((Boolean) -> Unit)? = null

    private val confirmCredentialLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val pending = pendingRecoveryResult
            pendingRecoveryResult = null
            pending?.invoke(result.resultCode == RESULT_OK)
        }

    override val isDeviceSecure: Boolean
        get() = keyguardManager?.isDeviceSecure == true

    /**
     * Asks the operating system to authenticate the device owner before the
     * destructive recovery may run. Only a successful authentication reports true;
     * cancellation and every error report false, and the caller must then leave all
     * data untouched.
     */
    override fun authenticate(onResult: (Boolean) -> Unit) {
        if (!isDeviceSecure) {
            // No screen lock configured: nothing to ask the OS for.
            onResult(false)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val prompt = BiometricPrompt(
                this,
                ContextCompat.getMainExecutor(this),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult,
                    ) {
                        onResult(true)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        onResult(false)
                    }
                },
            )
            // DEVICE_CREDENTIAL only: PromptInfo.Builder.build() throws
            // IllegalArgumentException when a custom negative button is combined
            // with DEVICE_CREDENTIAL (the framework rejects it whenever a device
            // credential is allowed), so no negative button is set here. The
            // system credential screen provides its own cancel, which surfaces as
            // an authentication error and reports false.
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.lock_recovery_device_auth_title))
                .setSubtitle(getString(R.string.lock_recovery_device_auth_body))
                .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
            prompt.authenticate(info)
        } else {
            // API 28-29: BiometricPrompt cannot ask for the device credential yet.
            val intent = keyguardManager?.createConfirmDeviceCredentialIntent(
                getString(R.string.lock_recovery_device_auth_title),
                getString(R.string.lock_recovery_device_auth_body),
            )
            if (intent == null) {
                onResult(false)
                return
            }
            pendingRecoveryResult = onResult
            runCatching { confirmCredentialLauncher.launch(intent) }
                .onFailure {
                    pendingRecoveryResult = null
                    onResult(false)
                }
        }
    }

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
                    recovery = this,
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
        // During the destructive recovery the thumbnail must stay hidden until the
        // task and the process are gone.
        if (terminating) return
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
     * The only recovery from a forgotten PIN, and only after the caller
     * authenticated the device owner (device credential on a secure device, typed
     * DELETE confirmation otherwise): drop the lock, the settings and the site
     * session, then end the task so the app starts from scratch.
     *
     * Fails closed: if the asynchronous cookie removal times out or reports
     * failure, nothing is wiped, the lock stays on and the user is told. A second
     * call while a wipe is already running is ignored, so repeated recovery
     * requests can never start concurrent wipes. The lock overlay and the
     * recents-thumbnail suppression stay active until the task and process end.
     */
    private fun resetProtectedData() {
        if (terminating) return
        terminating = true
        quitRequested = true
        lifecycleScope.launch(Dispatchers.IO) {
            // Quiesces the WebView first (stops loading, pauses timers, blocks every
            // navigation) so the page cannot repopulate the profile mid-wipe. The
            // controller leaves it quiesced on success, because the process ends.
            val cookiesRemoved = controller.quiesceAndClearBrowsingData()
            if (!cookiesRemoved) {
                withContext(Dispatchers.Main) {
                    terminating = false
                    quitRequested = false
                    messageBus.show(getString(R.string.lock_recovery_failed))
                }
                return@launch
            }
            lockStore.wipe()
            biometric.forgetToken()
            KeystoreVault.deleteKey()
            AppSettings(applicationContext).wipe()
            withContext(Dispatchers.Main) { finishAndRemoveTask() }
        }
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
