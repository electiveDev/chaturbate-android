package io.github.electivedev.chaturbateandroid.ui

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.electivedev.chaturbateandroid.R
import io.github.electivedev.chaturbateandroid.ui.components.PagePermissionDialog
import io.github.electivedev.chaturbateandroid.util.NetworkMonitor
import io.github.electivedev.chaturbateandroid.web.BrowserController
import io.github.electivedev.chaturbateandroid.web.LoadError
import io.github.electivedev.chaturbateandroid.web.LoadErrorKind
import io.github.electivedev.chaturbateandroid.web.PermissionConsent
import io.github.electivedev.chaturbateandroid.web.WebPermissionRequest

@Composable
fun BrowserScreen(
    controller: BrowserController,
    locked: Boolean,
    snackbarHostState: SnackbarHostState,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onClearData: () -> Unit,
    onRuntimePermissionRequestChanged: (Boolean) -> Unit,
) {
    val state = controller.state
    val context = LocalContext.current

    var menuOpen by remember { mutableStateOf(false) }

    var awaitingRuntimePermissions by remember { mutableStateOf<WebPermissionRequest?>(null) }

    DisposableEffect(Unit) {
        onDispose { onRuntimePermissionRequestChanged(false) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        onRuntimePermissionRequestChanged(false)
        val request = awaitingRuntimePermissions
        awaitingRuntimePermissions = null
        if (request == null) return@rememberLauncherForActivityResult
        if (!PermissionConsent.isAllowed(request.approvedResources.isNotEmpty(), locked)) {
            // The app locked while the system dialog was open: grant nothing.
            request.deny()
            return@rememberLauncherForActivityResult
        }
        if (grants.isNotEmpty() && grants.values.all { granted -> granted }) {
            request.grant()
        } else {
            request.deny()
            Toast.makeText(
                context,
                R.string.permission_denied_by_android,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val networkMonitor = remember { NetworkMonitor(context.applicationContext) }
    DisposableEffect(Unit) {
        networkMonitor.start()
        onDispose { networkMonitor.stop() }
    }

    BackHandler(enabled = state.canGoBack || state.isVideoFullscreen) {
        if (state.isVideoFullscreen) controller.exitVideoFullscreen() else controller.goBack()
    }

    val chromeVisible = !state.isVideoFullscreen
    val webViewBackground = MaterialTheme.colorScheme.background.toArgb()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (chromeVisible) {
            BrowserTopBar(
                title = if (state.error != null) {
                    stringResource(R.string.app_name)
                } else {
                    state.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.app_name)
                },
                canGoBack = state.canGoBack,
                menuOpen = menuOpen,
                onMenuOpenChange = { menuOpen = it },
                onBack = { controller.goBack() },
                onReload = { controller.reload() },
                onOpenSettings = onOpenSettings,
                onOpenAbout = onOpenAbout,
                onClearData = onClearData,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (chromeVisible) Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    else Modifier,
                ),
        ) {
            key(state.generation) {
                AndroidView(
                    factory = { composeContext ->
                        controller.createWebView(
                            context = composeContext,
                            backgroundColor = webViewBackground,
                        )
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (state.isLoading && !state.isVideoFullscreen) {
                LinearProgressIndicator(
                    progress = { state.progress / 100f },
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                )
            }

            if (!networkMonitor.isOnline && state.error == null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                ) {
                    Text(
                        text = stringResource(R.string.offline_banner),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            state.error?.let { error ->
                ErrorOverlay(
                    error = error,
                    isOnline = networkMonitor.isOnline,
                    onRetry = { controller.reload() },
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            )

        }
    }

    val pendingPermission = state.permissionRequest
    if (pendingPermission != null &&
        PermissionConsent.isAllowed(pendingPermission.approvedResources.isNotEmpty(), locked)
    ) {
        PagePermissionDialog(
            request = pendingPermission,
            onAllow = {
                state.permissionRequest = null
                val allowed = PermissionConsent.isAllowed(
                    pendingPermission.approvedResources.isNotEmpty(),
                    locked,
                )
                val needed = buildList {
                    if (pendingPermission.wantsCamera) add(Manifest.permission.CAMERA)
                    if (pendingPermission.wantsMicrophone) add(Manifest.permission.RECORD_AUDIO)
                }
                if (!allowed || needed.isEmpty()) {
                    pendingPermission.deny()
                } else {
                    awaitingRuntimePermissions = pendingPermission
                    onRuntimePermissionRequestChanged(true)
                    try {
                        permissionLauncher.launch(needed.toTypedArray())
                    } catch (_: RuntimeException) {
                        awaitingRuntimePermissions = null
                        onRuntimePermissionRequestChanged(false)
                        pendingPermission.deny()
                    }
                }
            },
            onDeny = {
                state.permissionRequest = null
                pendingPermission.deny()
            },
        )
    }

}

@Composable
private fun BrowserTopBar(
    title: String,
    canGoBack: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onClearData: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            if (canGoBack) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                    )
                }
            }
        },
        actions = {
            IconButton(onClick = onReload) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.cd_reload),
                )
            }
            IconButton(onClick = { onMenuOpenChange(true) }) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.menu_more),
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpenChange(false) }) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_clear_data)) },
                    onClick = {
                        onMenuOpenChange(false)
                        onClearData()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_settings)) },
                    onClick = {
                        onMenuOpenChange(false)
                        onOpenSettings()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_about)) },
                    onClick = {
                        onMenuOpenChange(false)
                        onOpenAbout()
                    },
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@Composable
private fun ErrorOverlay(
    error: LoadError,
    isOnline: Boolean,
    onRetry: () -> Unit,
) {
    var detailsExpanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = errorTitle(error, isOnline),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = errorBody(error, isOnline),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRetry) {
                Text(stringResource(R.string.error_retry))
            }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = { detailsExpanded = !detailsExpanded }) {
                Text(stringResource(R.string.error_details))
            }
            if (detailsExpanded) {
                Text(
                    text = buildString {
                        append(error.description)
                        error.failingUrl?.let { append("\n"); append(it) }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun errorTitle(error: LoadError, isOnline: Boolean): String = when {
    !isOnline -> stringResource(R.string.error_title_no_connection)
    error.kind == LoadErrorKind.TIMEOUT -> stringResource(R.string.error_title_timeout)
    error.kind == LoadErrorKind.TLS -> stringResource(R.string.error_title_tls)
    error.kind == LoadErrorKind.HTTP_STATUS -> stringResource(R.string.error_title_http)
    error.kind == LoadErrorKind.BLOCKED -> stringResource(R.string.error_title_blocked)
    error.kind == LoadErrorKind.RENDERER_GONE -> stringResource(R.string.error_title_renderer)
    error.kind == LoadErrorKind.NO_CONNECTION -> stringResource(R.string.error_title_no_connection)
    else -> stringResource(R.string.error_title_unknown)
}

@Composable
private fun errorBody(error: LoadError, isOnline: Boolean): String = when (error.kind) {
    LoadErrorKind.NO_CONNECTION -> stringResource(
        if (isOnline) R.string.error_body_no_connection else R.string.error_body_offline,
    )

    LoadErrorKind.TIMEOUT -> stringResource(R.string.error_body_timeout)
    LoadErrorKind.TLS -> stringResource(R.string.error_body_tls)
    LoadErrorKind.HTTP_STATUS -> stringResource(R.string.error_body_http, error.httpStatus ?: 0)
    LoadErrorKind.BLOCKED -> stringResource(R.string.error_body_blocked)
    LoadErrorKind.RENDERER_GONE -> stringResource(R.string.error_body_renderer)
    LoadErrorKind.UNKNOWN -> stringResource(R.string.error_body_unknown)
}
