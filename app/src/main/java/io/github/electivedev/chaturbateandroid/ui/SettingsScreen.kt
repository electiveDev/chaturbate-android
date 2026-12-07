package io.github.electivedev.chaturbateandroid.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.webkit.WebViewCompat
import io.github.electivedev.chaturbateandroid.BuildConfig
import io.github.electivedev.chaturbateandroid.R
import io.github.electivedev.chaturbateandroid.data.AppSettings
import io.github.electivedev.chaturbateandroid.data.ThemeMode
import io.github.electivedev.chaturbateandroid.security.AppLockStore
import io.github.electivedev.chaturbateandroid.security.BiometricUnlock
import io.github.electivedev.chaturbateandroid.security.LockController
import io.github.electivedev.chaturbateandroid.ui.components.LicenseDialog
import io.github.electivedev.chaturbateandroid.ui.security.SecuritySettingsSection
import io.github.electivedev.chaturbateandroid.web.StartPage
import io.github.electivedev.chaturbateandroid.update.ReleaseInfo
import io.github.electivedev.chaturbateandroid.update.UpdateCheckResult
import io.github.electivedev.chaturbateandroid.update.UpdateChecker
import io.github.electivedev.chaturbateandroid.util.Links
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    settings: AppSettings,
    snackbarHostState: SnackbarHostState,
    lockStore: AppLockStore,
    lockController: LockController,
    biometric: BiometricUnlock,
    onBack: () -> Unit,
    onClearData: () -> Unit,
    onOpenSystemStorage: () -> Unit,
    onOpenReleasePage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var showLicenses by remember { mutableStateOf(false) }

    fun runUpdateCheck() {
        updateState = UpdateUiState.Checking
        scope.launch {
            val result = UpdateChecker(BuildConfig.GITHUB_REPO).check(BuildConfig.VERSION_NAME)
            val now = System.currentTimeMillis()
            // A manual check is never blocked by the cool-down, but it updates the
            // timestamps so the background check does not immediately repeat it.
            if (result is UpdateCheckResult.Failed) {
                settings.recordUpdateFailure(now)
            } else {
                settings.recordUpdateSuccess(now)
            }
            updateState = when (result) {
                is UpdateCheckResult.UpdateAvailable -> UpdateUiState.Available(result.release)
                UpdateCheckResult.UpToDate -> UpdateUiState.UpToDate
                is UpdateCheckResult.Failed -> UpdateUiState.Failed(result.reason)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionHeader(R.string.settings_section_appearance)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { settings.selectTheme(mode) },
                        label = { Text(stringResource(themeLabel(mode))) },
                    )
                }
            }

            SectionHeader(R.string.settings_section_start_page)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StartPage.entries.forEach { page ->
                    FilterChip(
                        selected = settings.startPage == page,
                        onClick = { settings.selectStartPage(page) },
                        label = { Text(stringResource(startPageLabel(page))) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.settings_start_page_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )

            SectionHeader(R.string.settings_section_security)
            SecuritySettingsSection(
                store = lockStore,
                controller = lockController,
                biometric = biometric,
                onMessage = { text -> scope.launch { snackbarHostState.showSnackbar(text) } },
            )

            SectionHeader(R.string.settings_section_privacy)
            ActionRow(
                title = stringResource(R.string.settings_clear_data),
                summary = stringResource(R.string.settings_clear_data_summary),
                onClick = onClearData,
                isDestructive = true,
            )
            ActionRow(
                title = stringResource(R.string.settings_system_storage),
                summary = stringResource(R.string.settings_system_storage_summary),
                onClick = onOpenSystemStorage,
            )

            SectionHeader(R.string.settings_section_updates)
            SwitchRow(
                title = stringResource(R.string.settings_check_on_start),
                summary = null,
                checked = settings.checkForUpdatesOnStart,
                onCheckedChange = settings::updateCheckOnStart,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(
                    onClick = { runUpdateCheck() },
                    enabled = updateState !is UpdateUiState.Checking,
                ) {
                    Text(
                        stringResource(
                            if (updateState is UpdateUiState.Checking) {
                                R.string.settings_checking
                            } else {
                                R.string.settings_check_now
                            },
                        ),
                    )
                }
                when (val state = updateState) {
                    is UpdateUiState.UpToDate -> Text(
                        stringResource(R.string.settings_up_to_date),
                        style = MaterialTheme.typography.bodySmall,
                    )

                    is UpdateUiState.Failed -> Text(
                        stringResource(R.string.settings_update_failed, state.reason),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )

                    is UpdateUiState.Available -> {
                        Text(
                            stringResource(
                                R.string.settings_update_available,
                                state.release.version.toString(),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(onClick = { onOpenReleasePage(state.release.htmlUrl) }) {
                            Text(stringResource(R.string.update_open))
                        }
                    }

                    UpdateUiState.Idle, UpdateUiState.Checking -> Unit
                }
            }

            SectionHeader(R.string.settings_section_about)
            Text(
                text = stringResource(
                    R.string.settings_version,
                    BuildConfig.VERSION_NAME,
                    BuildConfig.VERSION_CODE,
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            val webViewPackage = remember { WebViewCompat.getCurrentWebViewPackage(context) }
            Text(
                text = stringResource(
                    R.string.settings_webview_version,
                    webViewPackage?.versionName ?: "-",
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Text(
                text = stringResource(R.string.about_legal_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            TextButton(
                onClick = { Links.openHttps(context, Links.sourceCodeUrl()) },
                modifier = Modifier.padding(horizontal = 12.dp),
            ) {
                Text(stringResource(R.string.settings_source))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_license),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showLicenses = true }) {
                    Text(stringResource(R.string.about_licenses))
                }
            }
            HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
            Text(
                text = stringResource(R.string.about_body),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )
        }
    }

    if (showLicenses) {
        LicenseDialog(onDismiss = { showLicenses = false })
    }
}

private sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val release: ReleaseInfo) : UpdateUiState
    data class Failed(val reason: String) : UpdateUiState
}

@StringRes
private fun startPageLabel(page: StartPage): Int = when (page) {
    StartPage.HOME -> R.string.start_page_home
    StartPage.FOLLOWED_CAMS -> R.string.start_page_followed_cams
}

@StringRes
private fun themeLabel(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.settings_theme_system
    ThemeMode.LIGHT -> R.string.settings_theme_light
    ThemeMode.DARK -> R.string.settings_theme_dark
}

@Composable
private fun SectionHeader(@StringRes title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun SwitchRow(
    title: String,
    summary: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ActionRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
    isDestructive: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
