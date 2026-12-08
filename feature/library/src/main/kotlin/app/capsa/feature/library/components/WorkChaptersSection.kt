package app.capsa.feature.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.CapsaExtendedColors
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.Chapter

@Composable
internal fun WorkChaptersHeader(
    totalCount: Int,
    readCount: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "CHAPTERS",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = if (totalCount == 0) {
                "0 chapters"
            } else {
                "$totalCount total · $readCount read"
            },
            color = colors.muted,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
internal fun WorkChaptersEmptyCard(
    hasSources: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(16.dp),
    ) {
        Text(
            text = if (!hasSources) {
                "Link an EPUB, CBZ, or PDF file to populate chapters and begin reading."
            } else {
                "Tap Start Reading above to open this source in the reader."
            },
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
internal fun ChapterPartRow(
    partChapter: Chapter,
    childCount: Int,
    readChildCount: Int,
    hasInProgressChild: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val rowShape = RoundedCornerShape(12.dp)
    val subtitle = when {
        readChildCount > 0 -> "$childCount chapters · $readChildCount read"
        childCount == 1 -> "1 chapter"
        else -> "$childCount chapters"
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(if (hasInProgressChild) colors.surfaceHigh else colors.surface)
            .border(
                width = 1.dp,
                color = if (hasInProgressChild) colors.accent.copy(alpha = 0.45f) else colors.border,
                shape = rowShape,
            )
            .clickable(onClick = onToggleExpand)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = partChapter.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = if (hasInProgressChild) colors.accent else colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
            contentDescription = if (isExpanded) "Collapse section" else "Expand section",
            tint = colors.muted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun ChapterListRow(
    chapter: Chapter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val isInProgress = !chapter.isRead && chapter.currentPage > 0
    val rowShape = RoundedCornerShape(12.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(if (isInProgress) colors.surfaceHigh else colors.surface)
            .border(
                width = 1.dp,
                color = if (isInProgress) colors.accent.copy(alpha = 0.45f) else colors.border,
                shape = rowShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = chapterStatusIcon(chapter.isRead, isInProgress),
                contentDescription = null,
                tint = chapterStatusTint(chapter.isRead, isInProgress, colors),
                modifier = Modifier.size(20.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = chapter.title,
                    color = if (chapter.isRead) colors.muted else colors.onSurface,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isInProgress) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatChapterSubtitle(chapter, isInProgress),
                    color = if (isInProgress) colors.accent else colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open chapter",
                tint = colors.muted,
                modifier = Modifier.size(18.dp),
            )
        }

        if (isInProgress && chapter.pageCount > 0) {
            ChapterProgressBar(
                currentPage = chapter.currentPage,
                pageCount = chapter.pageCount,
            )
        }
    }
}

@Composable
private fun ChapterProgressBar(
    currentPage: Int,
    pageCount: Int,
) {
    val colors = LocalCapsaColors.current
    val chapterFraction = (currentPage.toFloat() / pageCount.toFloat()).coerceIn(0.05f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(CircleShape)
            .background(colors.surfaceHighest),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction = chapterFraction)
                .height(3.dp)
                .clip(CircleShape)
                .background(colors.accent),
        )
    }
}

private fun formatChapterSubtitle(chapter: Chapter, isInProgress: Boolean): String {
    val pages = chapter.pageCount.coerceAtLeast(0)
    val pageNoun = if (pages == 1) "page" else "pages"
    val clampedCurrent = if (pages > 0) chapter.currentPage.coerceIn(1, pages) else chapter.currentPage
    return when {
        chapter.isRead -> if (pages > 0) "Read · $pages $pageNoun" else "Read"
        isInProgress -> if (pages > 0) {
            "In progress · Page $clampedCurrent of $pages"
        } else {
            "In progress · Page $clampedCurrent"
        }
        pages > 0 -> "$pages $pageNoun"
        else -> "Unread"
    }
}

private fun chapterStatusIcon(isRead: Boolean, isInProgress: Boolean): ImageVector = when {
    isRead -> Icons.Rounded.CheckCircle
    isInProgress -> Icons.Rounded.PlayArrow
    else -> Icons.Rounded.RadioButtonUnchecked
}

private fun chapterStatusTint(
    isRead: Boolean,
    isInProgress: Boolean,
    colors: CapsaExtendedColors,
): Color = when {
    isRead -> colors.verified
    isInProgress -> colors.accent
    else -> colors.muted
}
