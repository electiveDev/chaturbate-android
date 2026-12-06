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
import io.github.electivedev.chaturbateandroid.R
import io.github.electivedev.chaturbateandroid.data.AppSettings
import io.github.electivedev.chaturbateandroid.data.BrowserDataCleaner
import io.github.electivedev.chaturbateandroid.ui.components.AboutDialog
import io.github.electivedev.chaturbateandroid.ui.components.UpdateDialog
import io.github.electivedev.chaturbateandroid.update.ReleaseInfo
import io.github.electivedev.chaturbateandroid.update.UpdateCheckResult
import io.github.electivedev.chaturbateandroid.update.UpdateChecker
import io.github.electivedev.chaturbateandroid.util.Links
import io.github.electivedev.chaturbateandroid.web.BrowserController
import kotlinx.coroutines.launch

/** Decides between the disclaimer, the browser and the settings screen. */
@Composable
fun AppRoot(
    controller: BrowserController,
    settings: AppSettings,
    messageBus: MessageBus,
    isInPictureInPicture: Boolean,
    onEnterPictureInPicture: () -> Unit,
    onBrowserVisibleChanged: (Boolean) -> Unit,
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

    if (!settings.disclaimerAccepted) {
        DisclaimerScreen(
            onAccept = { settings.acceptDisclaimer() },
            onExit = { (context as? android.app.Activity)?.finish() },
        )
        return
    }

    LaunchedEffect(Unit) {
        if (!settings.checkForUpdatesOnStart) return@LaunchedEffect
        if (!isUpdateCheckDue(settings.lastUpdateCheck)) return@LaunchedEffect
        when (val result = UpdateChecker(BuildConfig.GITHUB_REPO).check(BuildConfig.VERSION_NAME)) {
            is UpdateCheckResult.UpdateAvailable -> {
                settings.markUpdateChecked(System.currentTimeMillis())
                if (result.release.tag != settings.skippedUpdateVersion) {
                    pendingUpdate = result.release
                }
            }

            UpdateCheckResult.UpToDate -> settings.markUpdateChecked(System.currentTimeMillis())
            is UpdateCheckResult.Failed -> Unit // a silent background check must not nag
        }
    }

    LaunchedEffect(showSettings, isInPictureInPicture) {
        onBrowserVisibleChanged(!showSettings && !isInPictureInPicture)
    }

    LaunchedEffect(messageBus.message) {
        val text = messageBus.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        messageBus.consume()
    }

    Box(Modifier.fillMaxSize()) {
        if (showSettings) {
            SettingsScreen(
                settings = settings,
                snackbarHostState = snackbarHostState,
                onBack = { showSettings = false },
                onClearData = { showClearData = true },
                onOpenSystemStorage = {
                    runCatching {
                        context.startActivity(BrowserDataCleaner.appStorageSettingsIntent(context))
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
                isInPictureInPicture = isInPictureInPicture,
                snackbarHostState = snackbarHostState,
                onOpenSettings = { showSettings = true },
                onOpenAbout = { showAbout = true },
                onEnterPictureInPicture = onEnterPictureInPicture,
                onClearData = { showClearData = true },
            )
        }
    }

    if (showClearData) {
        AlertDialog(
            onDismissRequest = { showClearData = false },
            title = { Text(stringResource(R.string.settings_clear_data_confirm_title)) },
            text = { Text(stringResource(R.string.settings_clear_data_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearData = false
                        controller.clearBrowsingData()
                        messageBus.show(clearedText)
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

    pendingUpdate?.let { release ->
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

    if (showAbout) {
        AboutDialog(
            onDismiss = { showAbout = false },
            onOpenTerms = { Links.openHttps(context, Links.SITE_TERMS) },
        )
    }

    BackHandler(enabled = showSettings) { showSettings = false }
}

internal fun isUpdateCheckDue(lastCheck: Long, now: Long = System.currentTimeMillis()): Boolean =
    lastCheck <= 0L || now - lastCheck > UPDATE_CHECK_INTERVAL_MS

private const val UPDATE_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
