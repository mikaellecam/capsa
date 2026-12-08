package app.capsa.feature.discover.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.security.BrowserSecurityGuard
import app.capsa.feature.discover.ServerConnectionEntry
import java.net.URI

@Composable
internal fun ServerConfigDialog(
    server: ServerConnectionEntry,
    serverUrlDraft: String,
    serverTestStatus: String?,
    isTestingServer: Boolean,
    onUrlDraftChange: (String) -> Unit,
    onSaveAndTest: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val host = runCatching { URI(serverUrlDraft.trim()).host }.getOrNull().orEmpty()
    val isPrivateLanHost = host.isNotBlank() && BrowserSecurityGuard.isPrivateOrLoopbackHost(host)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.muted,
        title = {
            Text(
                text = "Configure ${server.name}",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${server.protocol} · Enter your server or OPDS feed URL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                OutlinedTextField(
                    value = serverUrlDraft,
                    onValueChange = onUrlDraftChange,
                    singleLine = true,
                    label = { Text("Server URL") },
                    placeholder = { Text("https://opds.example.org") },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isPrivateLanHost) {
                    Text(
                        text = "Private LAN host detected ($host). Allowed for explicit " +
                            "user-configured self-hosted servers; blocked for QuickJS plugins.",
                        color = colors.sanitized,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                if (serverTestStatus != null) {
                    Text(
                        text = serverTestStatus,
                        color = if (serverTestStatus.startsWith("Connected")) {
                            colors.verified
                        } else {
                            colors.muted
                        },
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isTestingServer && serverUrlDraft.trim().startsWith("http"),
                onClick = onSaveAndTest,
            ) {
                Text(if (isTestingServer) "Testing…" else "Save & Test")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
