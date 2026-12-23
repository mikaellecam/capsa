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

private data class Provider(
    val icon: ImageVector,
    val name: String,
    val description: String,
    /** False for providers that are planned but not built yet. */
    val isActive: Boolean = false,
)

private val SyncProviders = listOf(
    Provider(Icons.Rounded.CloudSync, "WebDAV", "Sync with Nextcloud, Koofr, or any WebDAV server."),
    Provider(Icons.Rounded.Storage, "S3 / Cloudflare R2", "Sync with your own S3-compatible bucket."),
    Provider(Icons.Rounded.FolderShared, "Syncthing Folder", "Mirror a local folder between your devices."),
)

private val TrackerProviders = listOf(
    Provider(Icons.Rounded.Link, "AniList", "Chapter progress & score sync for manga and webtoons."),
    Provider(Icons.Rounded.Link, "Hardcover", "Track books, reading dates, and personal lists."),
    Provider(Icons.Rounded.Link, "MyAnimeList", "Sync manga chapter counts and 10-point scores."),
    Provider(Icons.Rounded.Link, "Open Library", "Public book catalog · No login required", isActive = true),
)

@Composable
internal fun SyncProvidersSectionCard(modifier: Modifier = Modifier) {
    ProviderGroupCard(header = "SERVERLESS SYNC", providers = SyncProviders, modifier = modifier)
}

@Composable
internal fun ExternalTrackersSectionCard(modifier: Modifier = Modifier) {
    ProviderGroupCard(header = "EXTERNAL TRACKERS", providers = TrackerProviders, modifier = modifier)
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
            BulkImportKind.entries.forEach { kind ->
                ProviderRow(
                    icon = Icons.Rounded.Download,
                    title = kind.title,
                    subtitle = kind.subtitle,
                    statusLabel = "Import",
                    isActive = false,
                    onClick = { onSelectImportKind(kind) },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 58.dp),
                    color = colors.border,
                    thickness = 1.dp,
                )
            }
            ProviderRow(
                icon = Icons.Rounded.Download,
                title = "Tachiyomi / Mihon",
                subtitle = "Move your manga library from a .tachibk backup.",
                statusLabel = "Coming soon",
                isActive = false,
                onClick = null,
            )
        }
    }
}

@Composable
private fun ProviderGroupCard(
    header: String,
    providers: List<Provider>,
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
            providers.forEachIndexed { idx, provider ->
                ProviderRow(
                    icon = provider.icon,
                    title = provider.name,
                    subtitle = provider.description,
                    statusLabel = if (provider.isActive) "Active" else "Coming soon",
                    isActive = provider.isActive,
                    onClick = null,
                )
                if (idx < providers.lastIndex) {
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
    onClick: (() -> Unit)?,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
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

        if (onClick != null) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
