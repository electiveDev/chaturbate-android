package io.github.electivedev.chaturbateandroid.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.electivedev.chaturbateandroid.R
import io.github.electivedev.chaturbateandroid.update.ReleaseInfo
import io.github.electivedev.chaturbateandroid.web.WebPermissionRequest

@Composable
fun UpdateDialog(
    release: ReleaseInfo,
    currentVersion: String,
    onOpenRelease: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.update_title)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.update_message, release.version.toString(), currentVersion))
                val notes = release.body.trim().take(1200)
                if (notes.isNotEmpty()) {
                    Text(notes, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onOpenRelease(); onDismiss() }) {
                Text(stringResource(R.string.update_open))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onSkip(); onDismiss() }) {
                    Text(stringResource(R.string.update_skip))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.update_later))
                }
            }
        },
    )
}

@Composable
fun AboutDialog(
    onDismiss: () -> Unit,
    onOpenTerms: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_title)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painter = painterResource(R.drawable.logo_about),
                    contentDescription = stringResource(R.string.about_logo_description),
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(18.dp)),
                )
                Text(stringResource(R.string.about_body))
                Text(
                    text = stringResource(R.string.about_legal_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.about_close)) }
        },
        dismissButton = {
            TextButton(onClick = { onOpenTerms(); onDismiss() }) {
                Text(stringResource(R.string.about_terms))
            }
        },
    )
}

@Composable
fun PagePermissionDialog(
    request: WebPermissionRequest,
    onAllow: () -> Unit,
    onDeny: () -> Unit,
) {
    val camera = stringResource(R.string.permission_resource_camera)
    val microphone = stringResource(R.string.permission_resource_microphone)
    val fallbackOrigin = stringResource(R.string.permission_origin_fallback)
    val resources = listOfNotNull(
        camera.takeIf { request.wantsCamera },
        microphone.takeIf { request.wantsMicrophone },
    ).joinToString(", ")
    val origin = request.origin.ifBlank { fallbackOrigin }

    AlertDialog(
        onDismissRequest = onDeny,
        title = { Text(stringResource(R.string.permission_title)) },
        text = { Text(stringResource(R.string.permission_message, origin, resources)) },
        confirmButton = {
            TextButton(onClick = onAllow) { Text(stringResource(R.string.permission_allow)) }
        },
        dismissButton = {
            TextButton(onClick = onDeny) { Text(stringResource(R.string.permission_deny)) }
        },
    )
}
