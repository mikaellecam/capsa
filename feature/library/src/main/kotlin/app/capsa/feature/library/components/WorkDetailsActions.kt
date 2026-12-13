package app.capsa.feature.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.Work
import kotlin.math.roundToInt

@Composable
internal fun WorkDetailsActionsSection(
    work: Work,
    hasStarted: Boolean,
    onPrimaryAction: () -> Unit,
    onOpenProgressDialog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WorkProgressCard(
            work = work,
            onClick = onOpenProgressDialog,
            modifier = Modifier.weight(1f),
        )

        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(onClick = onPrimaryAction),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = if (hasStarted) "Continue Reading" else "Start Reading",
                tint = colors.onAccent,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun WorkProgressCard(
    work: Work,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val progress = work.progressPercent.coerceIn(0f, 1f)
    val isCompleted = work.status == ReadingStatus.COMPLETED || progress >= 0.999f
    val barColor = if (isCompleted) colors.verified else colors.accent
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier
            .height(52.dp)
            .clip(shape)
            .background(colors.surfaceLow)
            .border(
                width = 0.75.dp,
                color = if (isCompleted) colors.verified.copy(alpha = 0.35f) else colors.border,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when {
                    isCompleted -> "Completed"
                    !work.currentChapterLabel.isNullOrBlank() -> work.currentChapterLabel!!
                    progress > 0f -> "In progress"
                    else -> "Not started"
                },
                color = if (isCompleted) colors.verified else colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "${(progress * 100f).roundToInt()}%",
                    color = if (isCompleted) colors.verified else colors.onSurface,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit progress",
                    tint = colors.muted,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(colors.surfaceHighest),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = progress)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
    }
}
