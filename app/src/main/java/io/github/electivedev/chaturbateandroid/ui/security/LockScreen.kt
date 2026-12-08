package io.github.electivedev.chaturbateandroid.ui.security

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import io.github.electivedev.chaturbateandroid.R
import io.github.electivedev.chaturbateandroid.security.AppLockMode
import io.github.electivedev.chaturbateandroid.security.AppLockStore
import io.github.electivedev.chaturbateandroid.security.BiometricCancelReason
import io.github.electivedev.chaturbateandroid.security.BiometricStatus
import io.github.electivedev.chaturbateandroid.security.BiometricUnlock
import io.github.electivedev.chaturbateandroid.security.PinPolicy
import io.github.electivedev.chaturbateandroid.security.RecoveryAuthenticator
import io.github.electivedev.chaturbateandroid.security.RecoveryPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen authentication gate. Nothing of the site is composed before the
 * first successful authentication of this process, and the surface is opaque,
 * so no page content can flash through while the user is authenticating.
 */
@Composable
fun LockScreen(
    store: AppLockStore,
    biometric: BiometricUnlock,
    recovery: RecoveryAuthenticator,
    onUnlocked: () -> Unit,
    onResetRequested: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()

    var pin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var lockoutRemaining by remember { mutableLongStateOf(store.remainingLockoutMs()) }
    var biometricStatus by remember { mutableStateOf(BiometricStatus.UNAVAILABLE) }
    var showRecovery by remember { mutableStateOf(false) }
    var recoveryAuthenticating by remember { mutableStateOf(false) }
    var typedConfirmation by remember { mutableStateOf("") }

    val pinLength = store.pinLength
    val lockedOut = lockoutRemaining > 0
    val biometricReady = biometricStatus == BiometricStatus.READY
    val unreadable = store.verifierUnreadable

    val wrongPin = stringResource(R.string.lock_wrong_pin)
    val lockoutText = stringResource(R.string.lock_locked_out, formatRemaining(lockoutRemaining))
    val biometricTitle = stringResource(R.string.lock_biometric_prompt_title)
    val biometricSubtitle = stringResource(R.string.lock_biometric_prompt_subtitle)
    val usePin = stringResource(R.string.lock_use_pin)
    val setupMessage = stringResource(R.string.lock_biometric_needs_setup)
    val failedMessage = stringResource(R.string.lock_biometric_failed)

    BackHandler { /* the lock screen cannot be dismissed */ }

    // Reads the encrypted verifier once, off the main thread (R2).
    LaunchedEffect(Unit) { store.preload() }

    // Probe the biometric status off the main thread (R2).
    LaunchedEffect(Unit) { biometricStatus = biometric.statusAsync() }

    // Countdown only while a lockout is actually pending: the effect is keyed on
    // the persisted failure counters and stops as soon as the deadline passes (R3).
    LaunchedEffect(store.failures, store.lastFailureElapsed) {
        while (true) {
            val remaining = store.remainingLockoutMs()
            lockoutRemaining = remaining
            if (remaining <= 0L) break
            delay(minOf(remaining, 1_000L))
        }
    }

    fun submit(candidate: String) {
        if (busy || lockedOut || unreadable || candidate.isEmpty()) return
        busy = true
        scope.launch {
            val ok = store.verifyPin(candidate)
            pin = ""
            if (ok) {
                onUnlocked()
            } else {
                store.recordFailure()
                errorText = wrongPin
                lockoutRemaining = store.remainingLockoutMs()
            }
            busy = false
        }
    }

    fun promptBiometric() {
        if (activity == null || busy || lockedOut) return
        errorText = null
        biometric.authenticate(
            activity = activity,
            title = biometricTitle,
            subtitle = biometricSubtitle,
            negative = usePin,
            onSucceeded = { onUnlocked() },
            onFailed = { reason, _ ->
                when (reason) {
                    BiometricCancelReason.NEEDS_SETUP -> {
                        biometricStatus = BiometricStatus.NEEDS_SETUP
                        errorText = setupMessage
                    }

                    BiometricCancelReason.FAILED ->
                        errorText = failedMessage

                    BiometricCancelReason.CANCELLED,
                    BiometricCancelReason.NOT_CONFIGURED,
                    -> Unit
                }
            },
        )
    }

    LaunchedEffect(biometricStatus) {
        if (biometricStatus == BiometricStatus.READY) promptBiometric()
    }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < 560.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = if (compact) 4.dp else 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (!compact) {
                Image(
                    painter = painterResource(R.drawable.logo_about),
                    contentDescription = stringResource(R.string.about_logo_description),
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(22.dp)),
                )
                Spacer(Modifier.height(24.dp))
            }
            Text(
                text = stringResource(R.string.lock_title),
                style = if (compact) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.headlineSmall
                },
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(if (compact) 2.dp else 8.dp))
            Text(
                text = stringResource(
                    when {
                        unreadable -> R.string.lock_unreadable
                        store.mode == AppLockMode.BIOMETRIC -> R.string.lock_subtitle_biometric
                        else -> R.string.lock_subtitle_pin
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(if (compact) 12.dp else 28.dp))
            if (pinLength > 0) {
                PinDots(length = pinLength, filled = pin.length, error = errorText != null)
            } else {
                PinProgress(entered = pin.length, minimum = 0, maximum = 8)
            }

            val feedback = when {
                lockedOut -> lockoutText
                else -> errorText
            }
            Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
            Text(
                text = feedback.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )

            Spacer(Modifier.height(if (compact) 10.dp else 20.dp))
            PinPad(
                compact = compact,
                onDigit = { digit ->
                    val limit = pinLength.takeIf { it > 0 } ?: PinPolicy.MAX_LENGTH
                    if (!busy && !lockedOut && pin.length < limit) {
                        errorText = null
                        pin += digit
                        if (pinLength > 0 && pin.length == pinLength) submit(pin)
                    }
                },
                onBackspace = {
                    if (!busy) {
                        errorText = null
                        pin = pin.dropLast(1)
                    }
                },
                enabled = !busy && !lockedOut && !unreadable,
                onBiometric = if (biometricReady && !unreadable) {
                    { promptBiometric() }
                } else {
                    null
                },
                biometricDescription = stringResource(R.string.lock_use_biometric),
            )

            Spacer(Modifier.height(if (compact) 4.dp else 16.dp))
            TextButton(
                onClick = {
                    typedConfirmation = ""
                    recoveryAuthenticating = false
                    showRecovery = true
                },
            ) {
                Text(stringResource(R.string.lock_forgot))
            }
        }
        }
    }

    if (showRecovery) {
        // Destructive recovery is gated: on a device with a screen lock the OS
        // credential is required first; without one the user must type DELETE.
        // Cancelling or a failed authentication dismisses the dialog and touches
        // nothing.
        if (RecoveryPolicy.requiresDeviceCredential(recovery.isDeviceSecure)) {
            AlertDialog(
                onDismissRequest = { if (!recoveryAuthenticating) showRecovery = false },
                title = { Text(stringResource(R.string.lock_recovery_device_auth_title)) },
                text = { Text(stringResource(R.string.lock_recovery_device_auth_body)) },
                confirmButton = {
                    TextButton(
                        enabled = !recoveryAuthenticating,
                        onClick = {
                            if (recoveryAuthenticating) return@TextButton
                            recoveryAuthenticating = true
                            recovery.authenticate { ok ->
                                recoveryAuthenticating = false
                                showRecovery = false
                                if (ok) onResetRequested()
                            }
                        },
                    ) {
                        Text(stringResource(R.string.lock_recovery_confirm))
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !recoveryAuthenticating,
                        onClick = { showRecovery = false },
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        } else {
            AlertDialog(
                onDismissRequest = { showRecovery = false },
                title = { Text(stringResource(R.string.lock_recovery_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.lock_recovery_body))
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.lock_recovery_type_delete))
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = typedConfirmation,
                            onValueChange = { typedConfirmation = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.lock_recovery_delete_label)) },
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = RecoveryPolicy.isDeleteConfirmationValid(typedConfirmation),
                        onClick = {
                            showRecovery = false
                            onResetRequested()
                        },
                    ) {
                        Text(stringResource(R.string.lock_recovery_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRecovery = false }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        }
    }
}

/** Seconds or minutes left of a lockout, for the countdown line. */
internal fun formatRemaining(millis: Long): String {
    val seconds = ((millis + 999) / 1_000).coerceAtLeast(0)
    return if (seconds >= 60) {
        val minutes = (seconds + 59) / 60
        "$minutes min"
    } else {
        "$seconds s"
    }
}
