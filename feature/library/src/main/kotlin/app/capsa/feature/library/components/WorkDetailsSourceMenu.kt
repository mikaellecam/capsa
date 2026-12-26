package app.capsa.feature.library.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.SourceType
import app.capsa.core.model.WorkSource
import app.capsa.feature.library.displayLabel

@Composable
internal fun WorkDetailsSourceMenuButton(
    sources: List<WorkSource>,
    enabled: Boolean,
    onImportFile: () -> Unit,
    onInspectSecurity: () -> Unit,
    onOpenWebsite: () -> Unit,
    onDeleteWork: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    var expanded by remember { mutableStateOf(false) }
    val primarySource = sources.firstOrNull()
    val badge = primarySource?.let { resolveSecurityBadge(it.securityStatus, colors) }

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            enabled = enabled,
        ) {
            Icon(
                imageVector = badge?.icon ?: Icons.Rounded.UploadFile,
                contentDescription = if (primarySource != null) {
                    "Linked source: ${primarySource.displayName}"
                } else {
                    "Import or link file"
                },
                tint = badge?.color ?: colors.onSurface,
            )
        }

        PopMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 240.dp, max = 300.dp),
        ) {
            if (primarySource == null) {
                EmptySourceMenuContent(
                    onImportFile = {
                        expanded = false
                        onImportFile()
                    },
                )
            } else {
                LinkedSourceMenuContent(
                    primary = primarySource,
                    additionalCount = sources.size - 1,
                    onInspectSecurity = {
                        expanded = false
                        onInspectSecurity()
                    },
                    onOpenWebsite = {
                        expanded = false
                        onOpenWebsite()
                    },
                    onImportFile = {
                        expanded = false
                        onImportFile()
                    },
                )
            }
            HorizontalDivider(color = colors.border)
            DropdownMenuItem(
                text = {
                    Text(
                        text = "Delete from Library",
                        color = colors.blocked,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = colors.blocked,
                    )
                },
                onClick = {
                    expanded = false
                    onDeleteWork()
                },
            )
        }
    }
}

@Composable
private fun EmptySourceMenuContent(
    onImportFile: () -> Unit,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "No file linked",
            color = colors.onSurface,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
            ),
        )
        Text(
            text = "Attach a local EPUB, PDF, or comic to start reading.",
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }

    HorizontalDivider(color = colors.border)

    DropdownMenuItem(
        text = {
            Column {
                Text(
                    text = "Import File",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Text(
                    text = "Checked by Security Gate",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.UploadFile,
                contentDescription = null,
                tint = colors.accent,
            )
        },
        onClick = onImportFile,
    )
}

@Composable
private fun LinkedSourceMenuContent(
    primary: WorkSource,
    additionalCount: Int,
    onInspectSecurity: () -> Unit,
    onOpenWebsite: () -> Unit,
    onImportFile: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val badge = resolveSecurityBadge(primary.securityStatus, colors)

    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = badge.icon,
                contentDescription = badge.label,
                tint = badge.color,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "${primary.format.name} · ${primary.sourceType.displayLabel()} · ${badge.label}",
                color = badge.color,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = primary.displayName,
            color = colors.onSurface,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (additionalCount > 0) {
            Text(
                text = "+$additionalCount more linked source(s)",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    HorizontalDivider(color = colors.border)

    if (primary.sourceType == SourceType.WEB) {
        DropdownMenuItem(
            text = {
                Text(
                    text = "Open Website",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = colors.onSurface,
                )
            },
            onClick = onOpenWebsite,
        )
    }

    DropdownMenuItem(
        text = {
            Text(
                text = "Manage Sources & Security",
                color = colors.onSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = colors.onSurface,
            )
        },
        onClick = onInspectSecurity,
    )

    DropdownMenuItem(
        text = {
            Text(
                text = "Import File",
                color = colors.onSurface,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.UploadFile,
                contentDescription = null,
                tint = colors.accent,
            )
        },
        onClick = onImportFile,
    )
}
