package app.capsa.feature.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.Work
import app.capsa.feature.library.CollectionNodeSummary

@Composable
internal fun CollectionFolderCard(
    summary: CollectionNodeSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val countLabel = buildCollectionCompactCount(
        directChildCount = summary.directChildCount,
        recursiveWorkCount = summary.recursiveWorkCount,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CollectionCoverArtwork(
            summary = summary,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = summary.collection.name,
                color = colors.onSurface,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = countLabel,
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun CollectionCoverArtwork(
    summary: CollectionNodeSummary,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val coverShape = RoundedCornerShape(12.dp)

    Box(
        modifier = modifier
            .aspectRatio(2f / 3f, matchHeightConstraintsFirst = false)
            .clip(coverShape)
            .background(colors.surfaceHigh)
            .border(0.75.dp, colors.border.copy(alpha = 0.85f), coverShape),
    ) {
        CollectionCoverMosaic(
            previewWorks = summary.previewWorks,
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp),
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.58f))
                .padding(horizontal = 5.dp, vertical = 3.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(11.dp),
            )
        }
    }
}

@Composable
private fun CollectionCoverMosaic(
    previewWorks: List<Work>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    if (previewWorks.isEmpty()) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(34.dp),
            )
        }
        return
    }
    if (previewWorks.size == 1) {
        val work = previewWorks.first()
        CapsaCoverArtwork(
            title = work.title,
            author = work.authors.firstOrNull(),
            coverLocalPath = work.coverLocalPath,
            coverRemoteUrl = work.coverRemoteUrl,
            formatBadge = null,
            modifier = modifier,
        )
        return
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MosaicTile(work = previewWorks.getOrNull(0), modifier = Modifier.weight(1f))
            MosaicTile(work = previewWorks.getOrNull(1), modifier = Modifier.weight(1f))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MosaicTile(work = previewWorks.getOrNull(2), modifier = Modifier.weight(1f))
            MosaicTile(work = previewWorks.getOrNull(3), modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun MosaicTile(
    work: Work?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    if (work == null) {
        Box(
            modifier = modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(6.dp))
                .background(colors.surfaceLow),
        )
    } else {
        CapsaCoverArtwork(
            title = work.title,
            author = work.authors.firstOrNull(),
            coverLocalPath = work.coverLocalPath,
            coverRemoteUrl = work.coverRemoteUrl,
            formatBadge = null,
            modifier = modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(6.dp)),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkCollectionsSection(
    collectionPaths: List<String>,
    onManageCollections: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                Icon(
                    imageVector = Icons.Rounded.CollectionsBookmark,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "COLLECTIONS",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Text(
                text = if (collectionPaths.isEmpty()) "+ Add" else "Manage",
                color = colors.accent,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onManageCollections)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        if (collectionPaths.isEmpty()) {
            Text(
                text = "Group this work into a saga or genre collection (e.g. Sci-Fi › Red Rising).",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                collectionPaths.forEach { path ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceHigh)
                            .border(0.75.dp, colors.borderStrong, CircleShape)
                            .clickable(onClick = onManageCollections)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = path,
                            color = colors.onSurface,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        )
                    }
                }
            }
        }
    }
}

private fun buildCollectionCompactCount(
    directChildCount: Int,
    recursiveWorkCount: Int,
): String = when {
    recursiveWorkCount > 0 -> "$recursiveWorkCount"
    directChildCount > 0 -> "${directChildCount}g"
    else -> "0"
}
