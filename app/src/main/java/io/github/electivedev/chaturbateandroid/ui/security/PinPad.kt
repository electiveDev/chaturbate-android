package io.github.electivedev.chaturbateandroid.ui.security

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.electivedev.chaturbateandroid.R

/**
 * Native numeric keypad for the app lock.
 *
 * It is drawn in-app instead of using the system keyboard so the PIN never
 * reaches a third-party input method and the layout stays the same in light,
 * dark and dynamic-colour themes.
 */
@Composable
fun PinPad(
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    onBiometric: (() -> Unit)? = null,
    biometricDescription: String? = null,
) {
    val backspaceDescription = stringResource(R.string.pin_backspace)
    val keySize = if (compact) 56.dp else 72.dp
    val gap = if (compact) 8.dp else 12.dp

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(gap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for (row in listOf("123", "456", "789")) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { digit ->
                    PinKey(
                        label = digit.toString(),
                        enabled = enabled,
                        size = keySize,
                        compact = compact,
                        onClick = { onDigit(digit) },
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            if (onBiometric != null) {
                FilledTonalIconButton(
                    onClick = onBiometric,
                    enabled = enabled,
                    modifier = Modifier
                        .size(keySize)
                        .semantics {
                            contentDescription = biometricDescription ?: "Biometric unlock"
                        },
                ) {
                    Icon(imageVector = Icons.Filled.Face, contentDescription = null)
                }
            } else {
                Spacer(Modifier.size(keySize))
            }
            PinKey(
                label = "0",
                enabled = enabled,
                size = keySize,
                compact = compact,
                onClick = { onDigit('0') },
            )
            FilledTonalIconButton(
                onClick = onBackspace,
                enabled = enabled,
                modifier = Modifier
                    .size(keySize)
                    .semantics { contentDescription = backspaceDescription },
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_backspace),
                    contentDescription = null,
                )
            }
        }
    }
}

@Composable
private fun PinKey(
    label: String,
    enabled: Boolean,
    size: Dp,
    compact: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        modifier = Modifier.size(size),
    ) {
        Text(
            text = label,
            style = if (compact) {
                MaterialTheme.typography.titleLarge
            } else {
                MaterialTheme.typography.headlineSmall
            },
        )
    }
}

/** One dot per PIN digit, filled for what has been typed so far. */
@Composable
fun PinDots(
    length: Int,
    filled: Int,
    modifier: Modifier = Modifier,
    error: Boolean = false,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = if (error) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        }
        repeat(length) { index ->
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .background(
                        color = if (index < filled) color else color.copy(alpha = 0.25f),
                        shape = CircleShape,
                    ),
            )
        }
    }
}

/** Dots shown while the PIN length is not known yet, e.g. during creation. */
@Composable
fun PinProgress(entered: Int, minimum: Int, maximum: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(maximum) { index ->
            val active = index < entered
            val required = index < minimum
            val alpha = when {
                active -> 1f
                required -> 0.45f
                else -> 0.15f
            }
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .alpha(alpha)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
            )
        }
    }
}
