package app.capsa.feature.discover.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.discover.ServerConnectionEntry

@Composable
internal fun CleanCoreBannerCard(modifier: Modifier = Modifier) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.verified.copy(alpha = 0.40f), shape)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.verified.copy(alpha = 0.14f))
                .border(0.75.dp, colors.verified.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = "100% Clean Core",
                tint = colors.verified,
                modifier = Modifier.size(22.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "100% Clean Core · User-Owned Sources",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Capsa ships with zero bundled piracy repositories, zero analytics, " +
                    "and zero proprietary SDKs. Every imported EPUB, CBZ, and PDF is verified " +
                    "locally before entering your library.",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
internal fun SafStorageSectionCard(
    mountedFolderLabel: String?,
    libraryWorkCount: Int,
    isImporting: Boolean,
    onMountFolder: () -> Unit,
    onImportFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "LOCAL STORAGE (ANDROID SAF)",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(colors.surfaceHigh)
                        .border(0.75.dp, colors.border, RoundedCornerShape(11.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = mountedFolderLabel ?: "Device SAF Folders",
                        color = colors.onSurface,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "$libraryWorkCount works in library · Zero broad storage permissions",
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            SafStorageActionRow(
                isImporting = isImporting,
                onMountFolder = onMountFolder,
                onImportFile = onImportFile,
            )
        }
    }
}

@Composable
private fun SafStorageActionRow(
    isImporting: Boolean,
    onMountFolder: () -> Unit,
    onImportFile: () -> Unit,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(enabled = !isImporting, onClick = onMountFolder)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isImporting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    color = colors.onAccent,
                    strokeWidth = 1.8.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Mount Folder",
                color = colors.onAccent,
                style = MaterialTheme.typography.labelLarge,
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .background(colors.surfaceHigh)
                .border(1.dp, colors.border, CircleShape)
                .clickable(enabled = !isImporting, onClick = onImportFile)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.UploadFile,
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Import File",
                color = colors.onSurface,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
internal fun ServerConnectionCard(
    server: ServerConnectionEntry,
    onConfigure: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(14.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.border, shape)
            .clickable(onClick = onConfigure)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.border, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (server.id == "standard_ebooks_opds") {
                    Icons.AutoMirrored.Rounded.MenuBook
                } else {
                    Icons.Rounded.Dns
                },
                contentDescription = null,
                tint = if (server.isConnected) colors.verified else colors.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = server.name,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(colors.surfaceHigh)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = server.protocol,
                        color = colors.muted,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    )
                }
            }

            Text(
                text = server.endpointUrl.ifBlank { server.description },
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    if (server.isConnected) colors.verified.copy(alpha = 0.14f) else colors.surfaceHigh,
                )
                .border(
                    width = 0.75.dp,
                    color = if (server.isConnected) colors.verified.copy(alpha = 0.35f) else colors.border,
                    shape = CircleShape,
                )
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                text = if (server.isConnected) server.statusLabel else "Connect",
                color = if (server.isConnected) colors.verified else colors.onSurface,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}
