package app.capsa.feature.discover.components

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.Work
import app.capsa.feature.discover.findLabel
import app.capsa.feature.discover.shortBadge
import java.util.Locale

@Composable
internal fun CatalogWishlistResultRow(
    item: CatalogSearchItem,
    isQueued: Boolean,
    onQueueClick: () -> Unit,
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
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CapsaCoverArtwork(
            title = item.title,
            author = item.authors.firstOrNull(),
            coverLocalPath = null,
            coverRemoteUrl = item.coverUrl,
            formatBadge = null,
            modifier = Modifier.width(52.dp),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = item.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.authors.joinToString(", ").ifBlank { item.provider },
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            CatalogResultMetaRow(item = item)
        }

        QueueTogglePill(
            isQueued = isQueued,
            onClick = onQueueClick,
        )
    }
}

@Composable
private fun CatalogResultMetaRow(item: CatalogSearchItem) {
    val colors = LocalCapsaColors.current

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(colors.surfaceHigh)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = item.provider,
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            )
        }
        item.communityScore?.let { score ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = colors.sanitized,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = String.format(Locale.ROOT, "%.1f", score),
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        item.year?.let { year ->
            Text(
                text = year.toString(),
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun QueueTogglePill(
    isQueued: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (isQueued) colors.verified.copy(alpha = 0.16f) else colors.accent)
            .border(
                width = 0.75.dp,
                color = if (isQueued) colors.verified.copy(alpha = 0.4f) else colors.accent,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = if (isQueued) Icons.Rounded.Check else Icons.Rounded.Add,
            contentDescription = null,
            tint = if (isQueued) colors.verified else colors.onAccent,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = if (isQueued) "Queued" else "Queue",
            color = if (isQueued) colors.verified else colors.onAccent,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
internal fun QueuedWishlistRow(
    rankNumber: Int,
    work: Work,
    hasFile: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onFindInBrowser: () -> Unit,
    onRemove: () -> Unit,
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
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = String.format(Locale.ROOT, "%02d", rankNumber),
            color = colors.muted,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.width(26.dp),
        )

        CapsaCoverArtwork(
            title = work.title,
            author = work.authors.firstOrNull(),
            coverLocalPath = work.coverLocalPath,
            coverRemoteUrl = work.coverRemoteUrl,
            formatBadge = null,
            modifier = Modifier.width(46.dp),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = work.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = work.authors.firstOrNull() ?: work.mediaType.shortBadge(),
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = work.externalSourceLabel ?: "Catalog",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                )
                Text(
                    text = if (hasFile) "· Ready to read" else "· No file yet",
                    color = colors.muted.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 10.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        QueuedWishlistRowControls(
            findLabel = work.mediaType.findLabel,
            canMoveUp = canMoveUp,
            canMoveDown = canMoveDown,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
            onFindInBrowser = onFindInBrowser.takeUnless { hasFile },
            onRemove = onRemove,
        )
    }
}

@Composable
private fun QueuedWishlistRowControls(
    findLabel: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onFindInBrowser: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    val colors = LocalCapsaColors.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Move up",
                    tint = if (canMoveUp) colors.onSurface else colors.border,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Move down",
                    tint = if (canMoveDown) colors.onSurface else colors.border,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (onFindInBrowser != null) {
                IconButton(
                    onClick = onFindInBrowser,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInBrowser,
                        contentDescription = findLabel,
                        tint = colors.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove",
                    tint = colors.muted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
