package io.github.electivedev.chaturbateandroid.ui.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.electivedev.chaturbateandroid.R
import io.github.electivedev.chaturbateandroid.security.AppLockStore
import io.github.electivedev.chaturbateandroid.security.PinPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun PinDialogFrame(
    title: String,
    subtitle: String?,
    feedback: String?,
    onDismiss: () -> Unit,
    body: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(text = title, style = MaterialTheme.typography.headlineSmall)
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                body()
                Text(
                    text = feedback.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
    }
}

private enum class CreateStep { ENTER, CONFIRM }

/**
 * Two-step PIN creation: enter four to eight digits, then repeat them.
 * The PIN only leaves this dialog as the confirmed string.
 */
@Composable
fun CreatePinDialog(
    onCreated: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var step by remember { mutableStateOf(CreateStep.ENTER) }
    var first by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val mismatch = stringResource(R.string.pin_confirm_mismatch)


    val entering = step == CreateStep.ENTER
    PinDialogFrame(
        title = stringResource(
            if (entering) R.string.pin_create_title else R.string.pin_confirm_title,
        ),
        subtitle = stringResource(
            if (entering) R.string.pin_create_subtitle else R.string.pin_confirm_subtitle,
        ),
        feedback = error,
        onDismiss = onDismiss,
    ) {
        if (entering) {
            PinProgress(
                entered = first.length,
                minimum = PinPolicy.MIN_LENGTH,
                maximum = PinPolicy.MAX_LENGTH,
            )
        } else {
            PinDots(length = first.length, filled = confirmation.length, error = error != null)
        }
        PinPad(
            onDigit = { digit ->
                error = null
                if (entering) {
                    if (first.length < PinPolicy.MAX_LENGTH) first += digit
                } else if (confirmation.length < first.length) {
                    confirmation += digit
                    if (confirmation.length == first.length) {
                        if (confirmation == first) {
                            onCreated(first)
                        } else {
                            error = mismatch
                            confirmation = ""
                        }
                    }
                }
            },
            onBackspace = {
                error = null
                if (entering) {
                    first = first.dropLast(1)
                } else {
                    confirmation = confirmation.dropLast(1)
                }
            },
        )
        if (entering) {
            TextButton(
                onClick = { step = CreateStep.CONFIRM },
                enabled = PinPolicy.isValid(first),
            ) {
                Text(stringResource(R.string.pin_continue))
            }
        } else {
            TextButton(
                onClick = {
                    step = CreateStep.ENTER
                    first = ""
                    confirmation = ""
                    error = null
                },
            ) {
                Text(stringResource(R.string.pin_restart))
            }
        }
        TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

/**
 * Asks for the current PIN before a security setting is changed, with the same
 * persistent rate limit as the lock screen.
 */
@Composable
fun VerifyPinDialog(
    store: AppLockStore,
    title: String,
    subtitle: String?,
    onVerified: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var lockoutRemaining by remember { mutableLongStateOf(store.remainingLockoutMs()) }
    val wrongPin = stringResource(R.string.lock_wrong_pin)
    val pinLength = store.pinLength

    LaunchedEffect(Unit) { store.preload() }

    // Deadline-based countdown: no timer at all unless a lockout is pending (R3).
    LaunchedEffect(store.failures, store.lastFailureElapsed) {
        while (true) {
            val remaining = store.remainingLockoutMs()
            lockoutRemaining = remaining
            if (remaining <= 0L) break
            delay(minOf(remaining, 1_000L))
        }
    }

    fun submit(candidate: String) {
        if (busy || lockoutRemaining > 0L || candidate.isEmpty()) return
        busy = true
        scope.launch {
            val ok = store.verifyPin(candidate)
            pin = ""
            if (ok) {
                onVerified()
            } else {
                store.recordFailure()
                lockoutRemaining = store.remainingLockoutMs()
                error = wrongPin
            }
            busy = false
        }
    }

    PinDialogFrame(
        title = title,
        subtitle = subtitle,
        feedback = if (lockoutRemaining > 0) {
            stringResource(R.string.lock_locked_out, formatRemaining(lockoutRemaining))
        } else {
            error
        },
        onDismiss = onDismiss,
    ) {
        PinDots(length = pinLength, filled = pin.length, error = error != null)
        PinPad(
            onDigit = { digit ->
                if (!busy && lockoutRemaining == 0L && pin.length < pinLength) {
                    error = null
                    pin += digit
                    if (pin.length == pinLength) submit(pin)
                }
            },
            onBackspace = {
                if (!busy) {
                    error = null
                    pin = pin.dropLast(1)
                }
            },
            enabled = !busy && lockoutRemaining == 0L,
        )
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}
