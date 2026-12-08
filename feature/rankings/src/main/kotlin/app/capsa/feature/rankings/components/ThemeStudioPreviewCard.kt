package app.capsa.feature.rankings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.ThemePreferences
import kotlin.math.roundToInt

@Composable
internal fun ThemeLivePreviewCard(
    draft: ThemePreferences,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val previewSteps = colors.heatmapSteps.take(5)
    val miniGridPattern = remember {
        listOf(
            0, 1, 2, 1, 3, 2, 4, 3, 2, 4, 3, 4,
            1, 2, 0, 2, 4, 3, 2, 1, 3, 2, 4, 3,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surfaceLow)
            .border(1.dp, colors.borderStrong, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "LIVE PREVIEW",
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
            )
            Text(
                text = "${draft.baseMode.name} · ${(draft.surfaceTintStrength * 100).roundToInt()}% tint",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }

        PreviewContinueReadingRow()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Activity Heatmap",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    previewSteps.forEach { stepColor ->
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(stepColor),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                miniGridPattern.chunked(12).forEach { rowLevels ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        rowLevels.forEach { level ->
                            val cellColor = previewSteps[level.coerceIn(0, previewSteps.lastIndex)]
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(cellColor),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewContinueReadingRow() {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CapsaCoverArtwork(
            title = "Book Title",
            author = "Author Name",
            coverLocalPath = null,
            coverRemoteUrl = null,
            formatBadge = null,
            modifier = Modifier.width(46.dp),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Book Title",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.accent)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "64%",
                        color = colors.onAccent,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }

            Text(
                text = "Chapter 1 · Reading Preview",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.surfaceHigh),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.64f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.accent),
                )
            }
        }
    }
}
