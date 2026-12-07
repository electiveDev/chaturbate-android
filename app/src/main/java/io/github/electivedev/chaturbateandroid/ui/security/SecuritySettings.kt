package io.github.electivedev.chaturbateandroid.ui.security

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import io.github.electivedev.chaturbateandroid.R
import io.github.electivedev.chaturbateandroid.security.AppLockMode
import io.github.electivedev.chaturbateandroid.security.AppLockStore
import io.github.electivedev.chaturbateandroid.security.AutoLockInterval
import io.github.electivedev.chaturbateandroid.security.BiometricDiagnostics
import io.github.electivedev.chaturbateandroid.security.BiometricStatus
import io.github.electivedev.chaturbateandroid.security.BiometricUnlock
import io.github.electivedev.chaturbateandroid.security.LockController
import kotlinx.coroutines.launch

/**
 * The "Privacy and security" part of the settings screen: app lock, its
 * authentication mode, the automatic locking interval and the recovery note.
 */
@Composable
fun SecuritySettingsSection(
    store: AppLockStore,
    controller: LockController,
    biometric: BiometricUnlock,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()

    var step by remember { mutableStateOf<SecurityStep?>(null) }
    var pendingMode by remember { mutableStateOf<AppLockMode?>(null) }

    val pinEnabledMessage = stringResource(R.string.settings_pin_enabled)
    val pinChangedMessage = stringResource(R.string.settings_pin_changed)
    val lockDisabledMessage = stringResource(R.string.settings_lock_disabled)
    val lockNowMessage = stringResource(R.string.settings_lock_now_done)
    val biometricEnabledMessage = stringResource(R.string.settings_biometric_enabled)
    val biometricFailedMessage = stringResource(R.string.settings_biometric_failed)
    val notEnrolledMessage = stringResource(R.string.settings_biometric_not_enrolled)
    val unavailableMessage = stringResource(R.string.settings_biometric_unavailable)

    var biometricStatus by remember { mutableStateOf(BiometricStatus.UNAVAILABLE) }

    LaunchedEffect(Unit) { store.preload() }
    LaunchedEffect(Unit) { biometricStatus = biometric.statusAsync() }
    val biometricAvailable = biometricStatus == BiometricStatus.READY ||
        biometricStatus == BiometricStatus.NEEDS_SETUP

    fun message(text: String) {
        onMessage(text)
    }

    fun afterPinCreated(pin: String) {
        scope.launch {
            store.setPin(pin)
            when (pendingMode) {
                AppLockMode.BIOMETRIC -> {
                    step = SecurityStep.EnrollBiometric
                }

                AppLockMode.PIN -> {
                    biometric.forgetToken()
                    store.enable(AppLockMode.PIN)
                    controller.unlock()
                    message(pinEnabledMessage)
                    step = null
                }

                else -> {
                    message(pinChangedMessage)
                    step = null
                }
            }
        }
    }

    fun disableLock() {
        biometric.forgetToken()
        store.disable()
        controller.onLockDisabled()
        message(lockDisabledMessage)
        step = null
    }

    SectionRow(
        title = stringResource(R.string.settings_app_lock),
        summary = stringResource(
            when (store.mode) {
                AppLockMode.DISABLED -> R.string.settings_app_lock_off
                AppLockMode.PIN -> R.string.settings_app_lock_pin
                AppLockMode.BIOMETRIC -> R.string.settings_app_lock_biometric
            },
        ),
        onClick = { step = SecurityStep.ModePicker },
    )

    if (store.isEnabled) {
        SectionRow(
            title = stringResource(R.string.settings_auto_lock),
            summary = stringResource(autoLockLabel(store.autoLock)),
            // The interval decides how long the session stays open, so it is a
            // security setting like its siblings and asks for the PIN first.
            onClick = {
                step = if (autoLockRequiresVerification(store.hasPin)) {
                    SecurityStep.Verify(AfterVerify.SET_AUTO_LOCK)
                } else {
                    SecurityStep.AutoLock
                }
            },
        )
        if (store.hasPin) {
            SectionRow(
                title = stringResource(R.string.settings_change_pin),
                summary = stringResource(R.string.settings_change_pin_summary),
                onClick = { step = SecurityStep.Verify(AfterVerify.CHANGE_PIN) },
            )
        }
        SectionRow(
            title = stringResource(R.string.settings_lock_now),
            summary = stringResource(R.string.settings_lock_now_summary),
            onClick = {
                controller.lockNow()
                message(lockNowMessage)
            },
        )
        SectionRow(
            title = stringResource(R.string.settings_disable_lock),
            summary = stringResource(R.string.settings_disable_lock_summary),
            onClick = { step = SecurityStep.Verify(AfterVerify.DISABLE) },
            destructive = true,
        )
    }

    Text(
        text = stringResource(R.string.settings_security_recovery_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )

    when (val current = step) {
        null -> Unit

        SecurityStep.ModePicker -> AppLockModeDialog(
            current = store.mode,
            biometricAvailable = biometricAvailable,
            biometricStatus = biometricStatus,
            onSelect = { selected ->
                step = null
                when {
                    selected == AppLockMode.DISABLED -> {
                        if (store.isEnabled) step = SecurityStep.Verify(AfterVerify.DISABLE)
                    }

                    selected == AppLockMode.PIN -> when {
                        !store.hasPin -> {
                            pendingMode = AppLockMode.PIN
                            step = SecurityStep.CreatePin
                        }

                        store.mode != AppLockMode.PIN ->
                            step = SecurityStep.Verify(AfterVerify.ENABLE_PIN)

                        else -> Unit
                    }

                    else -> when {
                        !biometricAvailable -> message(
                            if (biometricStatus == BiometricStatus.NOT_ENROLLED) {
                                notEnrolledMessage
                            } else {
                                unavailableMessage
                            },
                        )

                        !store.hasPin -> {
                            pendingMode = AppLockMode.BIOMETRIC
                            step = SecurityStep.CreatePin
                        }

                        store.mode != AppLockMode.BIOMETRIC ->
                            step = SecurityStep.Verify(AfterVerify.ENABLE_BIOMETRIC)

                        else -> Unit
                    }
                }
            },
            onDismiss = { step = null },
        )

        SecurityStep.AutoLock -> AutoLockDialog(
            current = store.autoLock,
            onSelect = {
                store.selectAutoLock(it)
                step = null
            },
            onDismiss = { step = null },
        )

        SecurityStep.CreatePin -> CreatePinDialog(
            onCreated = ::afterPinCreated,
            onDismiss = {
                step = null
                pendingMode = null
            },
        )

        SecurityStep.EnrollBiometric -> {
            val title = stringResource(R.string.lock_biometric_prompt_title)
            val subtitle = stringResource(R.string.settings_biometric_enroll_subtitle)
            val negative = stringResource(R.string.action_cancel)
            LaunchedEffect(Unit) {
                if (activity == null) {
                    step = null
                    return@LaunchedEffect
                }
                biometric.enroll(
                    activity = activity,
                    title = title,
                    subtitle = subtitle,
                    negative = negative,
                    onDone = { result ->
                        step = null
                        pendingMode = null
                        if (result.success) {
                            store.enable(AppLockMode.BIOMETRIC)
                            controller.unlock()
                            message(biometricEnabledMessage)
                        } else if (BiometricDiagnostics.enabled && result.detail != null) {
                            message(
                                biometricFailedMessage +
                                    " (" + (result.stage?.name ?: "?") + ": " + result.detail + ")",
                            )
                        } else {
                            message(biometricFailedMessage)
                        }
                    },
                )
            }
        }

        is SecurityStep.Verify -> VerifyPinDialog(
            store = store,
            title = stringResource(R.string.pin_verify_title),
            subtitle = stringResource(R.string.pin_verify_subtitle),
            onVerified = {
                val action = current.after
                step = null
                when (action) {
                    AfterVerify.DISABLE -> disableLock()
                    AfterVerify.ENABLE_PIN -> {
                        biometric.forgetToken()
                        store.enable(AppLockMode.PIN)
                        controller.unlock()
                        message(pinEnabledMessage)
                    }

                    AfterVerify.CHANGE_PIN -> {
                        pendingMode = null
                        step = SecurityStep.CreatePin
                    }

                    AfterVerify.ENABLE_BIOMETRIC -> step = SecurityStep.EnrollBiometric
                    AfterVerify.SET_AUTO_LOCK -> step = SecurityStep.AutoLock
                }
            },
            onDismiss = { step = null },
        )
    }
}

private sealed interface SecurityStep {
    data object ModePicker : SecurityStep
    data object AutoLock : SecurityStep
    data object CreatePin : SecurityStep
    data object EnrollBiometric : SecurityStep
    data class Verify(val after: AfterVerify) : SecurityStep
}

private enum class AfterVerify { DISABLE, ENABLE_PIN, ENABLE_BIOMETRIC, CHANGE_PIN, SET_AUTO_LOCK }

/**
 * The auto-lock interval is only unprotected while no PIN exists (a lock that was
 * enabled without one cannot happen through the UI, but must not dead-end).
 */
internal fun autoLockRequiresVerification(hasPin: Boolean): Boolean = hasPin

@Composable
private fun SectionRow(
    title: String,
    summary: String,
    onClick: () -> Unit,
    destructive: Boolean = false,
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
                color = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppLockModeDialog(
    current: AppLockMode,
    biometricAvailable: Boolean,
    biometricStatus: BiometricStatus,
    onSelect: (AppLockMode) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_app_lock)) },
        text = {
            Column(Modifier.selectableGroup()) {
                ChoiceRow(
                    label = stringResource(R.string.settings_app_lock_off),
                    selected = current == AppLockMode.DISABLED,
                    onSelect = { onSelect(AppLockMode.DISABLED) },
                )
                ChoiceRow(
                    label = stringResource(R.string.settings_app_lock_pin),
                    selected = current == AppLockMode.PIN,
                    onSelect = { onSelect(AppLockMode.PIN) },
                )
                ChoiceRow(
                    label = stringResource(R.string.settings_app_lock_biometric),
                    selected = current == AppLockMode.BIOMETRIC,
                    enabled = biometricAvailable,
                    onSelect = { onSelect(AppLockMode.BIOMETRIC) },
                )
                if (!biometricAvailable) {
                    Text(
                        text = stringResource(
                            if (biometricStatus == BiometricStatus.NOT_ENROLLED) {
                                R.string.settings_biometric_not_enrolled
                            } else {
                                R.string.settings_biometric_unavailable
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun AutoLockDialog(
    current: AutoLockInterval,
    onSelect: (AutoLockInterval) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_auto_lock)) },
        text = {
            Column(Modifier.selectableGroup()) {
                AutoLockInterval.entries.forEach { interval ->
                    ChoiceRow(
                        label = stringResource(autoLockLabel(interval)),
                        selected = current == interval,
                        onSelect = { onSelect(interval) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun ChoiceRow(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            },
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

internal fun autoLockLabel(interval: AutoLockInterval): Int = when (interval) {
    AutoLockInterval.IMMEDIATELY -> R.string.settings_auto_lock_immediately
    AutoLockInterval.THIRTY_SECONDS -> R.string.settings_auto_lock_30s
    AutoLockInterval.ONE_MINUTE -> R.string.settings_auto_lock_1m
    AutoLockInterval.FIVE_MINUTES -> R.string.settings_auto_lock_5m
    AutoLockInterval.FIFTEEN_MINUTES -> R.string.settings_auto_lock_15m
}
