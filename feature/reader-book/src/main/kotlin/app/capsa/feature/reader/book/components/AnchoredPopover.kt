package app.capsa.feature.reader.book.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.feature.reader.book.ReaderTextSelection
import kotlin.math.roundToInt

/** Card next to the selected text, over the page. Tapping outside it or pressing Back closes it. */
@Composable
internal fun AnchoredPopover(
    selection: ReaderTextSelection,
    containerSize: IntSize,
    palette: ReaderChromePalette,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val density = LocalDensity.current
    var cardSize by remember(selection.text) { mutableStateOf(IntSize.Zero) }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)

    val anchorOffset = computeAnchoredPopoverOffset(
        selection = selection,
        containerSize = containerSize,
        cardSize = cardSize,
        edgePadPx = with(density) { 14.dp.roundToPx() },
        gapAbovePx = with(density) { 14.dp.roundToPx() },
        gapBelowPx = with(density) { 34.dp.roundToPx() },
        safeTopPx = statusBarTopPx + with(density) { 12.dp.roundToPx() },
        safeBottomPx = navBarBottomPx + with(density) { 16.dp.roundToPx() },
    )

    val cardShape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onDismiss,
            ),
    ) {
        Column(
            modifier = Modifier
                .offset { anchorOffset }
                .onSizeChanged { cardSize = it }
                .alpha(if (cardSize.width > 0) 1f else 0f)
                .widthIn(min = 248.dp, max = 316.dp)
                .shadow(elevation = 16.dp, shape = cardShape)
                .clip(cardShape)
                .background(palette.hudSurface.copy(alpha = 0.98f))
                .border(1.dp, palette.border, cardShape)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = {},
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            content = content,
        )
    }
}

@Composable
internal fun PopoverDivider(palette: ReaderChromePalette, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(palette.border.copy(alpha = 0.65f)),
    )
}

@Composable
internal fun PopoverLoadingRow(text: String, palette: ReaderChromePalette, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CircularProgressIndicator(
            color = palette.accent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp),
        )
        PopoverMessage(text = text, palette = palette)
    }
}

@Composable
internal fun PopoverMessage(text: String, palette: ReaderChromePalette, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = palette.muted,
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = FontFamily.SansSerif,
            lineHeight = 18.sp,
        ),
        modifier = modifier,
    )
}

@Composable
internal fun PopoverActionPill(
    icon: ImageVector,
    label: String,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.onSurface,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            color = palette.onSurface,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.SansSerif,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

@Composable
internal fun PopoverExternalAppButton(
    contentDescription: String,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = contentDescription,
            tint = palette.muted,
            modifier = Modifier.size(15.dp),
        )
    }
}

private fun computeAnchoredPopoverOffset(
    selection: ReaderTextSelection,
    containerSize: IntSize,
    cardSize: IntSize,
    edgePadPx: Int,
    gapAbovePx: Int,
    gapBelowPx: Int,
    safeTopPx: Int,
    safeBottomPx: Int,
): IntOffset {
    if (containerSize.width <= 0 || containerSize.height <= 0) return IntOffset.Zero
    val centerX = (selection.centerXRatio * containerSize.width).roundToInt()
    val maxX = (containerSize.width - cardSize.width - edgePadPx).coerceAtLeast(edgePadPx)
    val clampedX = (centerX - cardSize.width / 2).coerceIn(edgePadPx, maxX)

    val selTopY = (selection.topRatio * containerSize.height).roundToInt()
    val selBottomY = (selection.bottomRatio * containerSize.height).roundToInt()
    val maxY = (containerSize.height - safeBottomPx - cardSize.height).coerceAtLeast(safeTopPx)
    val belowY = selBottomY + gapBelowPx
    val aboveY = selTopY - gapAbovePx - cardSize.height
    val chosenY = when {
        belowY <= maxY -> belowY.coerceAtLeast(safeTopPx)
        aboveY >= safeTopPx -> aboveY
        else -> belowY.coerceIn(safeTopPx, maxY)
    }
    return IntOffset(x = clampedX, y = chosenY)
}
