package app.capsa.feature.library.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.SourceType
import app.capsa.core.model.WorkSource

@Composable
internal fun SourceSecurityDialog(
    workTitle: String,
    sources: List<WorkSource>,
    latestReport: SecurityReport?,
    onImportFile: () -> Unit,
    onSetPrimarySource: (WorkSource) -> Unit,
    onRemoveSource: (WorkSource) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    var pendingRemoval by remember { mutableStateOf<WorkSource?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = colors.verified,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "Sources & Security",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = workTitle,
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )

                if (sources.isEmpty()) {
                    Text(
                        text = "No local file is linked to this work yet. " +
                            "Import an EPUB, PDF, or comic to run Capsa's local Pre-Import Security Gate.",
                        color = colors.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    sources.forEachIndexed { index, source ->
                        SourceSecurityItemCard(
                            source = source,
                            isPrimary = index == 0,
                            onSetPrimary = { onSetPrimarySource(source) },
                            onRequestRemove = { pendingRemoval = source },
                        )
                    }
                }

                if (latestReport != null && latestReport.findings.isNotEmpty()) {
                    Text(
                        text = "Last scan findings: ${latestReport.findings.size}",
                        color = colors.muted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onImportFile) {
                Text("Import File", color = colors.muted)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )

    val sourceToRemove = pendingRemoval
    if (sourceToRemove != null) {
        ConfirmRemoveSourceDialog(
            source = sourceToRemove,
            onConfirm = {
                pendingRemoval = null
                onRemoveSource(sourceToRemove)
            },
            onDismiss = { pendingRemoval = null },
        )
    }
}

@Composable
private fun ConfirmRemoveSourceDialog(
    source: WorkSource,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = "Remove source?",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Text(
                text = "\"${source.displayName}\" will be unlinked and Capsa's copy of the file deleted. " +
                    "Your chapters and reading progress will be kept.",
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Remove", color = colors.blocked, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
private fun SourceSecurityItemCard(
    source: WorkSource,
    isPrimary: Boolean,
    onSetPrimary: () -> Unit,
    onRequestRemove: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val statusColor = when (source.securityStatus) {
        SecurityStatus.VERIFIED -> colors.verified
        SecurityStatus.SANITIZED -> colors.sanitized
        SecurityStatus.REJECTED -> colors.blocked
        else -> colors.muted
    }
    val borderColor = if (isPrimary) colors.accent.copy(alpha = 0.55f) else colors.border

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceLow)
            .border(0.75.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = source.format.name,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                if (isPrimary) {
                    Text(
                        text = "ACTIVE",
                        color = colors.accent,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
            Text(
                text = source.securityStatus.name,
                color = statusColor,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
        Text(
            text = source.displayName,
            color = colors.onSurface,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        source.securitySummary?.let { summary ->
            Text(
                text = summary,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isPrimary) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onSetPrimary)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Set active",
                        color = colors.accent,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
            // The server decides about its own files, so one removed here would come back.
            if (source.sourceType != SourceType.CAPSA_SERVER) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onRequestRemove)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = colors.blocked,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Remove",
                        color = colors.blocked,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }
}
