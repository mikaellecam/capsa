package app.capsa.feature.discover.sheets

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.Work
import app.capsa.feature.discover.shortBadge
import java.util.Locale

@Composable
internal fun CatalogItemDetailSheet(
    item: CatalogSearchItem,
    isLoadingSummary: Boolean,
    existingWork: Work?,
    onAddToWishlist: () -> Unit,
    onOpenWork: (String) -> Unit,
    onFindInBrowser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    var summaryExpanded by remember(item.externalId) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CatalogItemSheetHeader(item = item)

        Text(
            text = when {
                isLoadingSummary -> "Loading summary…"
                item.description.isNullOrBlank() -> "No summary available."
                else -> item.description.orEmpty()
            },
            color = colors.muted,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (summaryExpanded) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .clickable(
                    onClickLabel = if (summaryExpanded) "Show less" else "Show full summary",
                ) { summaryExpanded = !summaryExpanded },
        )

        if (item.tags.isNotEmpty()) {
            CatalogTagRow(tags = item.tags)
        }

        CatalogSheetActionRow(
            existingWork = existingWork,
            onAddToWishlist = onAddToWishlist,
            onOpenWork = onOpenWork,
            onFindInBrowser = onFindInBrowser,
        )
    }
}

@Composable
private fun CatalogItemSheetHeader(item: CatalogSearchItem) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        CapsaCoverArtwork(
            title = item.title,
            author = item.authors.firstOrNull(),
            coverLocalPath = null,
            coverRemoteUrl = item.coverUrl,
            formatBadge = item.mediaType.shortBadge(),
            modifier = Modifier.width(96.dp),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CatalogProviderScoreRow(item = item)

            Text(
                text = item.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            if (item.authors.isNotEmpty()) {
                Text(
                    text = item.authors.joinToString(", "),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val metaLine = listOfNotNull(
                item.year?.toString(),
                item.pageOrChapterHint,
            ).joinToString(" · ")
            if (metaLine.isNotEmpty()) {
                Text(
                    text = metaLine,
                    color = colors.muted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun CatalogProviderScoreRow(item: CatalogSearchItem) {
    val colors = LocalCapsaColors.current

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.border, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            Text(
                text = item.provider,
                color = colors.onSurface,
                style = MaterialTheme.typography.labelSmall,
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
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = String.format(Locale.ROOT, "%.1f", score),
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}

@Composable
private fun CatalogTagRow(tags: List<String>) {
    val colors = LocalCapsaColors.current

    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(items = tags, key = { it }) { tag ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceHigh)
                    .border(0.75.dp, colors.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = tag,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.SansSerif),
                )
            }
        }
    }
}

@Composable
private fun CatalogSheetActionRow(
    existingWork: Work?,
    onAddToWishlist: () -> Unit,
    onOpenWork: (String) -> Unit,
    onFindInBrowser: () -> Unit,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (existingWork != null) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .clickable { onOpenWork(existingWork.id) }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Open in Capsa",
                    color = colors.onAccent,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .clickable(onClick = onAddToWishlist)
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BookmarkAdd,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "+ Next Reads",
                    color = colors.onAccent,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .background(colors.surfaceHigh)
                .border(1.dp, colors.border, CircleShape)
                .clickable(onClick = onFindInBrowser)
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.OpenInBrowser,
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Find in Browser",
                color = colors.onSurface,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
