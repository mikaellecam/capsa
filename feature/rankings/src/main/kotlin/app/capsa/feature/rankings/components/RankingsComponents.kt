package app.capsa.feature.rankings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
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
import app.capsa.core.designsystem.CapsaFilterChipRow
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.MediaType
import app.capsa.core.model.Work
import app.capsa.feature.rankings.RankingsFormatFilters
import app.capsa.feature.rankings.formatScore

@Composable
internal fun RankingsTopHeader(
    selectedFormat: String,
    useFiveStarScale: Boolean,
    onSelectFormat: (String) -> Unit,
    onToggleScale: () -> Unit,
    onNewList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Rankings",
                    color = colors.onBackground,
                    style = MaterialTheme.typography.headlineLarge,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.surfaceHigh)
                        .border(1.dp, colors.border, RoundedCornerShape(999.dp))
                        .clickable(onClick = onToggleScale)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (useFiveStarScale) "5-★" else "10-pt",
                        color = colors.muted,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.accent)
                    .clickable(onClick = onNewList)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New List",
                    tint = colors.onAccent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "New List",
                    color = colors.onAccent,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        CapsaFilterChipRow(
            options = RankingsFormatFilters,
            selected = selectedFormat,
            onSelect = onSelectFormat,
        )
    }
}

@Composable
internal fun RankedWorkRowCard(
    rank: Int,
    work: Work,
    useFiveStarScale: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpenWork: () -> Unit,
    onEditRating: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val cardShape = RoundedCornerShape(14.dp)
    val isPodium = rank <= 3

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surface)
            .border(1.dp, colors.border, cardShape)
            .clickable(onClick = onOpenWork)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier.width(30.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "#$rank",
                color = if (isPodium) colors.accent else colors.muted,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (isPodium) FontWeight.Bold else FontWeight.Medium,
                ),
            )
        }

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
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = work.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (work.authors.isNotEmpty()) {
                Text(
                    text = work.authors.joinToString(", "),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceHigh)
                        .border(0.5.dp, colors.border, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = work.mediaType.shortLabel(),
                        color = colors.muted,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    )
                }

                RatingBadgePill(
                    rating = work.personalRating,
                    useFiveStarScale = useFiveStarScale,
                    onClick = onEditRating,
                )
            }
        }

        ReorderArrowControls(
            canMoveUp = canMoveUp,
            canMoveDown = canMoveDown,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
        )
    }
}

@Composable
private fun RatingBadgePill(
    rating: Float?,
    useFiveStarScale: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val hasRating = rating != null
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (hasRating) colors.accent.copy(alpha = 0.14f) else colors.surfaceHigh)
            .border(
                width = 0.75.dp,
                color = if (hasRating) colors.accent.copy(alpha = 0.40f) else colors.border,
                shape = RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = if (hasRating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            contentDescription = "Edit rating",
            tint = if (hasRating) colors.accent else colors.muted,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = rating?.let { formatScore(it, useFiveStarScale) } ?: "Rate",
            color = if (hasRating) colors.onSurface else colors.muted,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
            ),
        )
    }
}

@Composable
private fun ReorderArrowControls(
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconButton(
            onClick = onMoveUp,
            enabled = canMoveUp,
            modifier = Modifier.size(32.dp),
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
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Move down",
                tint = if (canMoveDown) colors.onSurface else colors.border,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun MediaType.shortLabel(): String = when (this) {
    MediaType.BOOK -> "BOOK"
    MediaType.MANGA -> "MANGA"
    MediaType.WEBTOON -> "WEBTOON"
    MediaType.AUDIOBOOK -> "AUDIO"
}
