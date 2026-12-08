package app.capsa.feature.reader.book.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.model.Annotation
import app.capsa.feature.reader.book.ActiveInlineNote
import kotlin.math.roundToInt

/**
 * Floating inline note popover anchored directly above or below a tapped highlighted passage.
 * Tapping outside dismisses the popover without turning the page.
 */
@Composable
internal fun ReaderNotePopover(
    inlineNote: ActiveInlineNote,
    containerSize: IntSize,
    palette: ReaderChromePalette,
    onEdit: (Annotation) -> Unit,
    onDelete: (Annotation) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var cardSize by remember(inlineNote.annotation.id) { mutableStateOf(IntSize.Zero) }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)

    val anchorOffset = computeNotePopoverOffset(
        inlineNote = inlineNote,
        containerSize = containerSize,
        cardSize = cardSize,
        edgePadPx = with(density) { 14.dp.roundToPx() },
        gapPx = with(density) { 12.dp.roundToPx() },
        safeTopPx = statusBarTopPx + with(density) { 12.dp.roundToPx() },
        safeBottomPx = navBarBottomPx + with(density) { 16.dp.roundToPx() },
    )

    val annotation = inlineNote.annotation
    val swatchColor = remember(annotation.colorHex) {
        ReaderSelectionMenuStyle.swatches
            .firstOrNull { it.colorHex.equals(annotation.colorHex, ignoreCase = true) }
            ?.color
            ?: ReaderSelectionMenuStyle.swatches.first().color
    }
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
                .widthIn(min = 220.dp, max = 304.dp)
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
        ) {
            val quote = annotation.quoteText?.trim().orEmpty()
            if (quote.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(swatchColor),
                    )
                    Text(
                        text = "“$quote”",
                        color = palette.muted,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontStyle = FontStyle.Italic,
                            lineHeight = 16.sp,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(palette.border.copy(alpha = 0.65f)),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = annotation.noteText.orEmpty().trim(),
                    color = palette.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                    ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NotePopoverActionButton(
                    icon = Icons.Rounded.Edit,
                    label = "Edit",
                    contentColor = palette.onSurface,
                    palette = palette,
                    onClick = { onEdit(annotation) },
                    modifier = Modifier.weight(1f),
                )
                NotePopoverActionButton(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    contentColor = Color(0xFFE06C62),
                    palette = palette,
                    onClick = { onDelete(annotation) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun NotePopoverActionButton(
    icon: ImageVector,
    label: String,
    contentColor: Color,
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
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.SansSerif,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

private fun computeNotePopoverOffset(
    inlineNote: ActiveInlineNote,
    containerSize: IntSize,
    cardSize: IntSize,
    edgePadPx: Int,
    gapPx: Int,
    safeTopPx: Int,
    safeBottomPx: Int,
): IntOffset {
    if (containerSize.width <= 0 || containerSize.height <= 0) return IntOffset.Zero
    val centerX = (inlineNote.centerXRatio * containerSize.width).roundToInt()
    val maxX = (containerSize.width - cardSize.width - edgePadPx).coerceAtLeast(edgePadPx)
    val clampedX = (centerX - cardSize.width / 2).coerceIn(edgePadPx, maxX)

    val wordTopY = (inlineNote.topRatio * containerSize.height).roundToInt()
    val wordBottomY = (inlineNote.bottomRatio * containerSize.height).roundToInt()
    val maxY = (containerSize.height - safeBottomPx - cardSize.height).coerceAtLeast(safeTopPx)
    val belowY = wordBottomY + gapPx
    val aboveY = wordTopY - gapPx - cardSize.height
    val chosenY = when {
        belowY <= maxY -> belowY.coerceAtLeast(safeTopPx)
        aboveY >= safeTopPx -> aboveY
        else -> belowY.coerceIn(safeTopPx, maxY)
    }
    return IntOffset(x = clampedX, y = chosenY)
}
