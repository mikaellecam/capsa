package app.capsa.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Thirteen weeks at this size just fill a narrow phone, and each day stays large enough to tap. */
private val HeatmapCellSize = 18.dp

@Composable
fun SteppedActivityHeatmap(
    dailyMinutes: List<Int>,
    modifier: Modifier = Modifier,
    onCellClick: ((Int) -> Unit)? = null,
) {
    val colors = LocalCapsaColors.current
    val steps = colors.heatmapSteps.takeIf { it.size >= 5 } ?: defaultHeatmapFallback(colors)
    val effectiveDays = remember(dailyMinutes) {
        if (dailyMinutes.isEmpty()) List(91) { 0 } else dailyMinutes
    }
    val totalWeeks = remember(effectiveDays.size) {
        (effectiveDays.size + 6) / 7
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HeatmapGrid(
            effectiveDays = effectiveDays,
            totalWeeks = totalWeeks,
            steps = steps,
            onCellClick = onCellClick,
        )
        HeatmapLegend(steps = steps)
    }
}

@Composable
private fun HeatmapGrid(
    effectiveDays: List<Int>,
    totalWeeks: Int,
    steps: List<Color>,
    onCellClick: ((Int) -> Unit)?,
) {
    val scrollState = rememberScrollState()
    val cellShape = RoundedCornerShape(3.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (weekIndex in 0 until totalWeeks) {
            HeatmapWeekColumn(
                weekIndex = weekIndex,
                effectiveDays = effectiveDays,
                steps = steps,
                cellShape = cellShape,
                onCellClick = onCellClick,
            )
        }
    }
}

@Composable
private fun HeatmapWeekColumn(
    weekIndex: Int,
    effectiveDays: List<Int>,
    steps: List<Color>,
    cellShape: Shape,
    onCellClick: ((Int) -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (dayOfWeek in 0 until 7) {
            val dayIndex = weekIndex * 7 + dayOfWeek
            if (dayIndex < effectiveDays.size) {
                HeatmapDayCell(
                    dayIndex = dayIndex,
                    minutes = effectiveDays[dayIndex],
                    steps = steps,
                    cellShape = cellShape,
                    onCellClick = onCellClick,
                )
            } else {
                Spacer(modifier = Modifier.size(HeatmapCellSize))
            }
        }
    }
}

@Composable
private fun HeatmapDayCell(
    dayIndex: Int,
    minutes: Int,
    steps: List<Color>,
    cellShape: Shape,
    onCellClick: ((Int) -> Unit)?,
) {
    val colors = LocalCapsaColors.current
    val level = readingMinutesToStep(minutes)
    val borderModifier = if (level == 0) {
        Modifier.border(
            width = 0.5.dp,
            color = colors.border.copy(alpha = 0.55f),
            shape = cellShape,
        )
    } else {
        Modifier
    }
    val clickModifier = if (onCellClick != null) {
        Modifier.clickable { onCellClick(dayIndex) }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .size(HeatmapCellSize)
            .clip(cellShape)
            .background(steps[level])
            .then(borderModifier)
            .then(clickModifier)
            .semantics {
                contentDescription = "Day ${dayIndex + 1}: $minutes minutes read"
            },
    )
}

@Composable
private fun HeatmapLegend(
    steps: List<Color>,
) {
    val colors = LocalCapsaColors.current
    val legendStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = FontFamily.SansSerif,
        fontSize = 10.5.sp,
    )
    val swatchShape = RoundedCornerShape(2.5.dp)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Less",
            color = colors.muted,
            style = legendStyle,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            steps.take(5).forEachIndexed { index, swatchColor ->
                val borderModifier = if (index == 0) {
                    Modifier.border(
                        width = 0.5.dp,
                        color = colors.border.copy(alpha = 0.55f),
                        shape = swatchShape,
                    )
                } else {
                    Modifier
                }
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(swatchShape)
                        .background(swatchColor)
                        .then(borderModifier),
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "More",
            color = colors.muted,
            style = legendStyle,
        )
    }
}

private fun readingMinutesToStep(minutes: Int): Int = when {
    minutes <= 0 -> 0
    minutes < 15 -> 1
    minutes < 35 -> 2
    minutes < 65 -> 3
    else -> 4
}

private fun defaultHeatmapFallback(colors: CapsaExtendedColors): List<Color> = listOf(
    colors.surfaceHigh,
    colors.accent.copy(alpha = 0.25f),
    colors.accent.copy(alpha = 0.50f),
    colors.accent.copy(alpha = 0.75f),
    colors.accent,
)
