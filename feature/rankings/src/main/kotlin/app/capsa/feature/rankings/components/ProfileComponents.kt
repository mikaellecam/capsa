package app.capsa.feature.rankings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.rankings.DailyBucket
import app.capsa.feature.rankings.FormatSplit
import app.capsa.feature.rankings.formatDurationMinutes
import app.capsa.feature.rankings.shortWeekdayLabel
import kotlin.math.roundToInt

@Composable
internal fun ProfileHeaderRow(
    libraryCount: Int,
    wishlistCount: Int,
    onOpenDataBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceHigh)
                    .border(1.dp, colors.borderStrong, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "C",
                    color = colors.accent,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Reader Profile",
                    color = colors.onBackground,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = "$libraryCount works in library · $wishlistCount next reads",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        IconButton(
            onClick = onOpenDataBackup,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(colors.surface)
                .border(1.dp, colors.border, CircleShape),
        ) {
            Icon(
                imageVector = Icons.Rounded.Archive,
                contentDescription = "Quick backup export",
                tint = colors.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun ProfileMetricCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = value,
            color = colors.onSurface,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
        )
        Text(
            text = label,
            color = colors.muted,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun WeeklyActivitySummaryCard(
    last7Days: List<DailyBucket>,
    formatSplits: List<FormatSplit>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val maxMinutes = (last7Days.maxOfOrNull { it.minutes } ?: 1).coerceAtLeast(1)
    val weeklyTotalMinutes = last7Days.sumOf { it.minutes }
    val segmentColors = listOf(
        colors.accent,
        colors.accent.copy(alpha = 0.56f),
        colors.accent.copy(alpha = 0.26f),
    )
    val barShape = RoundedCornerShape(
        topStart = 5.dp,
        topEnd = 5.dp,
        bottomStart = 2.dp,
        bottomEnd = 2.dp,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Weekly Activity",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${formatDurationMinutes(weeklyTotalMinutes)} read in the last 7 days",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open activity stats",
                tint = colors.muted,
                modifier = Modifier.size(20.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            last7Days.forEachIndexed { idx, bucket ->
                val isToday = idx == last7Days.lastIndex
                val heightFraction = if (bucket.minutes <= 0) {
                    0.08f
                } else {
                    (bucket.minutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.16f, 1f)
                }
                val barColor = when {
                    bucket.minutes <= 0 -> colors.surfaceHigh
                    isToday -> colors.accent
                    else -> colors.accent.copy(alpha = 0.55f)
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .fillMaxHeight(heightFraction)
                                .clip(barShape)
                                .background(barColor),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = bucket.date.shortWeekdayLabel(),
                        color = if (isToday) colors.onSurface else colors.muted,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        ),
                    )
                }
            }
        }

        HorizontalDivider(color = colors.border, thickness = 1.dp)

        FormatSplitBarSummary(splits = formatSplits, segmentColors = segmentColors)
    }
}

@Composable
private fun FormatSplitBarSummary(
    splits: List<FormatSplit>,
    segmentColors: List<Color>,
) {
    val colors = LocalCapsaColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(colors.surfaceHigh),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            splits.forEachIndexed { idx, split ->
                if (split.fraction > 0.01f) {
                    Box(
                        modifier = Modifier
                            .weight(split.fraction)
                            .fillMaxHeight()
                            .background(segmentColors[idx % segmentColors.size]),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            splits.forEachIndexed { idx, split ->
                val pct = (split.fraction * 100f).roundToInt()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(segmentColors[idx % segmentColors.size]),
                    )
                    Text(
                        text = "${split.label} $pct%",
                        color = colors.muted,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun StatusPillChip(
    title: String,
    status: String,
    dotColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = title,
            color = colors.onSurface,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            text = status,
            color = colors.muted,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
