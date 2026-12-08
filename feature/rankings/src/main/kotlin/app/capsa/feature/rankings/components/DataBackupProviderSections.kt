package app.capsa.feature.rankings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.rankings.BulkImportKind
import app.capsa.feature.rankings.ProviderConfigTarget

internal val SyncProviderTargets = listOf(
    ProviderConfigTarget(
        id = "webdav",
        name = "WebDAV",
        fieldLabel = "WebDAV Endpoint URL",
        placeholder = "https://cloud.example.com/remote.php/dav/files/user/Capsa/",
        helper = "Sync .capsa.zip snapshots with Nextcloud, Koofr, or any WebDAV server.",
    ),
    ProviderConfigTarget(
        id = "s3_r2",
        name = "S3 / Cloudflare R2",
        fieldLabel = "Bucket & Endpoint",
        placeholder = "s3://my-capsa-vault (r2.cloudflarestorage.com)",
        helper = "Zero-server encrypted object sync using your own S3-compatible bucket.",
    ),
    ProviderConfigTarget(
        id = "syncthing",
        name = "Syncthing Folder",
        fieldLabel = "Shared Local Folder Path",
        placeholder = "/storage/emulated/0/Sync/CapsaVault",
        helper = "Peer-to-peer local folder mirror with zero cloud intermediary.",
    ),
)

internal val TrackerProviderTargets = listOf(
    ProviderConfigTarget(
        id = "anilist",
        name = "AniList",
        fieldLabel = "AniList Username / OAuth Handle",
        placeholder = "@reader_handle",
        helper = "Two-way chapter progress & score sync for Manga and Webtoons.",
    ),
    ProviderConfigTarget(
        id = "hardcover",
        name = "Hardcover",
        fieldLabel = "Hardcover API Token",
        placeholder = "Bearer token from hardcover.app/account/api",
        helper = "Track books, reading dates, and personal lists.",
    ),
    ProviderConfigTarget(
        id = "mal",
        name = "MyAnimeList",
        fieldLabel = "MAL Username",
        placeholder = "mal_username",
        helper = "Sync manga chapter counts and 10-point scores.",
    ),
    ProviderConfigTarget(
        id = "open_library",
        name = "Open Library",
        fieldLabel = "Open Library Account (Optional)",
        placeholder = "Public API · Zero login required",
        helper = "Free open book metadata, covers, and ISBN lookup.",
    ),
)

@Composable
internal fun SyncProvidersSectionCard(
    configuredProviders: Map<String, String>,
    onSelectTarget: (ProviderConfigTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    ProviderGroupCard(
        header = "SERVERLESS SYNC",
        targets = SyncProviderTargets,
        configuredProviders = configuredProviders,
        activeLabel = "Configured",
        inactiveLabel = "Set up",
        iconForTarget = { target ->
            when (target.id) {
                "webdav" -> Icons.Rounded.CloudSync
                "s3_r2" -> Icons.Rounded.Storage
                else -> Icons.Rounded.FolderShared
            }
        },
        onSelectTarget = onSelectTarget,
        modifier = modifier,
    )
}

@Composable
internal fun ExternalTrackersSectionCard(
    configuredProviders: Map<String, String>,
    onSelectTarget: (ProviderConfigTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    ProviderGroupCard(
        header = "EXTERNAL TRACKERS",
        targets = TrackerProviderTargets,
        configuredProviders = configuredProviders,
        activeLabel = "Active",
        inactiveLabel = "Connect",
        iconForTarget = { Icons.Rounded.Link },
        onSelectTarget = onSelectTarget,
        modifier = modifier,
    )
}

@Composable
internal fun BulkImportersSectionCard(
    onSelectImportKind: (BulkImportKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "BULK IMPORTERS",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(16.dp)),
        ) {
            BulkImportKind.entries.forEachIndexed { idx, kind ->
                ProviderRow(
                    icon = Icons.Rounded.Download,
                    title = kind.title,
                    subtitle = kind.subtitle,
                    statusLabel = "Import",
                    isActive = false,
                    onClick = { onSelectImportKind(kind) },
                )
                if (idx < BulkImportKind.entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 58.dp),
                        color = colors.border,
                        thickness = 1.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderGroupCard(
    header: String,
    targets: List<ProviderConfigTarget>,
    configuredProviders: Map<String, String>,
    activeLabel: String,
    inactiveLabel: String,
    iconForTarget: (ProviderConfigTarget) -> ImageVector,
    onSelectTarget: (ProviderConfigTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = header,
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(16.dp)),
        ) {
            targets.forEachIndexed { idx, target ->
                val savedValue = configuredProviders[target.id]
                ProviderRow(
                    icon = iconForTarget(target),
                    title = target.name,
                    subtitle = savedValue ?: target.helper,
                    statusLabel = if (savedValue != null) activeLabel else inactiveLabel,
                    isActive = savedValue != null,
                    onClick = { onSelectTarget(target) },
                )
                if (idx < targets.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 58.dp),
                        color = colors.border,
                        thickness = 1.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    statusLabel: String,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.border, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) colors.verified else colors.accent,
                modifier = Modifier.size(18.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (isActive) colors.verified.copy(alpha = 0.14f) else colors.surfaceHigh)
                .border(
                    width = 0.75.dp,
                    color = if (isActive) colors.verified.copy(alpha = 0.40f) else colors.border,
                    shape = RoundedCornerShape(999.dp),
                )
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isActive) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.verified),
                )
            }
            Text(
                text = statusLabel,
                color = if (isActive) colors.verified else colors.onSurface,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            )
        }

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(18.dp),
        )
    }
}
