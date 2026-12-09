package app.capsa.feature.reader.book.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun FontSizeSegmentedControl(
    palette: ReaderChromePalette,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 38.dp)
                .clickable(onClick = onDecreaseFont)
                .padding(horizontal = 11.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "A-", color = palette.onSurface, style = MaterialTheme.typography.labelLarge)
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(16.dp)
                .background(palette.border),
        )
        Box(
            modifier = Modifier
                .heightIn(min = 38.dp)
                .clickable(onClick = onIncreaseFont)
                .padding(horizontal = 11.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "A+", color = palette.onSurface, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HudIconLabelButton(
    label: String,
    contentDescription: String,
    icon: ImageVector,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    activeTint: Color = NightModeAmberColor,
    onLongClick: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(10.dp)
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            },
        )
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Column(
        modifier = modifier
            .clip(shape)
            .then(
                if (active) {
                    Modifier
                        .background(activeTint.copy(alpha = 0.14f))
                        .border(0.75.dp, activeTint.copy(alpha = 0.45f), shape)
                } else {
                    Modifier
                },
            )
            .then(clickModifier)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) activeTint else palette.onSurface,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            color = if (active) activeTint else palette.muted,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
        )
    }
}
