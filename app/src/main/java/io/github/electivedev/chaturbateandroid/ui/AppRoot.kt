package io.github.electivedev.chaturbateandroid.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.electivedev.chaturbateandroid.BuildConfig
import io.github.electivedev.chaturbateandroid.MainActivity
import io.github.electivedev.chaturbateandroid.R
import io.github.electivedev.chaturbateandroid.data.AppSettings
import io.github.electivedev.chaturbateandroid.data.BrowserDataCleaner
import io.github.electivedev.chaturbateandroid.security.AppLockStore
import io.github.electivedev.chaturbateandroid.security.BiometricUnlock
import io.github.electivedev.chaturbateandroid.security.LockController
import io.github.electivedev.chaturbateandroid.security.RecoveryAuthenticator
import io.github.electivedev.chaturbateandroid.ui.components.AboutDialog
import io.github.electivedev.chaturbateandroid.ui.components.UpdateDialog
import io.github.electivedev.chaturbateandroid.ui.security.LockScreen
import io.github.electivedev.chaturbateandroid.update.ReleaseInfo
import io.github.electivedev.chaturbateandroid.update.UpdateCheckResult
import io.github.electivedev.chaturbateandroid.update.UpdateChecker
import io.github.electivedev.chaturbateandroid.update.UpdatePolicy
import io.github.electivedev.chaturbateandroid.util.Links
import io.github.electivedev.chaturbateandroid.web.BrowserController
import kotlinx.coroutines.launch

/**
 * Decides between the lock screen, the disclaimer, the browser and the
 * settings screen.
 *
 * While the app is locked, the site is only composed if this process already
 * unlocked once: on a cold start there is no WebView behind the lock screen at
 * all, so no page can flash before authentication. A later lock keeps the page
 * alive but fully covered by the opaque lock surface.
 */
@Composable
fun AppRoot(
    controller: BrowserController,
    settings: AppSettings,
    messageBus: MessageBus,
    lockStore: AppLockStore,
    lockController: LockController,
    biometric: BiometricUnlock,
    recovery: RecoveryAuthenticator,
    onResetProtectedData: () -> Unit,
    onRuntimePermissionRequestChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var showClearData by remember { mutableStateOf(false) }
    var pendingUpdate by remember { mutableStateOf<ReleaseInfo?>(null) }

    val noAppForLinkText = stringResource(R.string.notice_no_app_for_link)
    val clearedText = stringResource(R.string.settings_clear_data_done)
    val clearFailedText = stringResource(R.string.settings_clear_data_failed)

    LaunchedEffect(lockController.locked) {
        controller.onLockStateChanged(lockController.locked)
        if (lockController.locked) {
            // Compose dialogs live in their own window above the activity, so
            // they would float above the lock overlay. Close them instead.
            showSettings = false
            showAbout = false
            showClearData = false
            pendingUpdate = null
        }
    }

    // The recent-apps thumbnail switch follows the setting immediately, not
    // only after the next activity start.
    LaunchedEffect(lockStore.mode) {
        (context as? MainActivity)?.applyRecentsPrivacy()
    }

    LaunchedEffect(lockController.locked) {
        if (lockController.locked) return@LaunchedEffect
        if (!settings.checkForUpdatesOnStart) return@LaunchedEffect
        val now = System.currentTimeMillis()
        if (!UpdatePolicy.isCheckDue(settings.lastUpdateCheck, settings.updateRetryAt, now)) {
            return@LaunchedEffect
        }
        when (val result = UpdateChecker(BuildConfig.GITHUB_REPO).check(BuildConfig.VERSION_NAME)) {
            is UpdateCheckResult.UpdateAvailable -> {
                settings.recordUpdateSuccess(now)
                if (result.release.tag != settings.skippedUpdateVersion) {
                    pendingUpdate = result.release
                }
            }

            UpdateCheckResult.UpToDate -> settings.recordUpdateSuccess(now)
            // Silent in the background, but the failure starts a one-hour cool-down.
            is UpdateCheckResult.Failed -> settings.recordUpdateFailure(now)
        }
    }

    LaunchedEffect(messageBus.message) {
        val text = messageBus.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        messageBus.consume()
    }

    Box(Modifier.fillMaxSize()) {
        if (lockController.canShowContent) {
            if (!settings.disclaimerAccepted) {
                DisclaimerScreen(
                    onAccept = { settings.acceptDisclaimer() },
                    onExit = { (context as? android.app.Activity)?.finish() },
                )
            } else {
                Box(Modifier.fillMaxSize()) {
                    if (showSettings) {
                        SettingsScreen(
                            settings = settings,
                            snackbarHostState = snackbarHostState,
                            lockStore = lockStore,
                            lockController = lockController,
                            biometric = biometric,
                            onBack = { showSettings = false },
                            onClearData = { showClearData = true },
                            onOpenSystemStorage = {
                                runCatching {
                                    context.startActivity(
                                        BrowserDataCleaner.appStorageSettingsIntent(context),
                                    )
                                }
                            },
                            onOpenReleasePage = { url ->
                                if (!Links.openGitHubRelease(context, url)) {
                                    scope.launch { snackbarHostState.showSnackbar(noAppForLinkText) }
                                }
                            },
                        )
                    } else {
                        BrowserScreen(
                            controller = controller,
                            locked = lockController.locked,
                            snackbarHostState = snackbarHostState,
                            onOpenSettings = { showSettings = true },
                            onOpenAbout = { showAbout = true },
                            onClearData = { showClearData = true },
                            onRuntimePermissionRequestChanged = onRuntimePermissionRequestChanged,
                        )
                    }
                }

                if (showClearData && !lockController.locked) {
                    AlertDialog(
                        onDismissRequest = { showClearData = false },
                        title = { Text(stringResource(R.string.settings_clear_data_confirm_title)) },
                        text = { Text(stringResource(R.string.settings_clear_data_confirm_message)) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showClearData = false
                                    controller.clearBrowsingData { ok ->
                                        messageBus.show(
                                            if (ok) clearedText else clearFailedText,
                                        )
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.settings_clear_data))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showClearData = false }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                        },
                    )
                }

                if (!lockController.locked) pendingUpdate?.let { release ->
                    UpdateDialog(
                        release = release,
                        currentVersion = BuildConfig.VERSION_NAME,
                        onOpenRelease = {
                            if (!Links.openGitHubRelease(context, release.htmlUrl)) {
                                messageBus.show(noAppForLinkText)
                            }
                        },
                        onSkip = { settings.skipUpdate(release.tag) },
                        onDismiss = { pendingUpdate = null },
                    )
                }

                if (showAbout && !lockController.locked) {
                    AboutDialog(onDismiss = { showAbout = false })
                }
            }
        }

        if (lockController.locked) {
            LockScreen(
                store = lockStore,
                biometric = biometric,
                recovery = recovery,
                onUnlocked = { lockController.unlock() },
                onResetRequested = onResetProtectedData,
            )
        }
    }

    BackHandler(enabled = showSettings && !lockController.locked) { showSettings = false }
}
