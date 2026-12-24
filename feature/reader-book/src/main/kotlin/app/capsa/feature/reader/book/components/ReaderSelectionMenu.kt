package app.capsa.feature.reader.book.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import app.capsa.feature.reader.book.ReaderTextSelection
import kotlin.math.roundToInt

internal object ReaderSelectionMenuStyle {
    val swatches: List<HighlightSwatchOption> = listOf(
        HighlightSwatchOption("Amber", "#D4AF6A", "annotation-amber", Color(0xFFD4AF6A)),
        HighlightSwatchOption("Sage", "#7FA68E", "annotation-sage", Color(0xFF7FA68E)),
        HighlightSwatchOption("Indigo", "#818CF8", "annotation-indigo", Color(0xFF818CF8)),
        HighlightSwatchOption("Crimson", "#E06C62", "annotation-crimson", Color(0xFFE06C62)),
    )
}

internal data class HighlightSwatchOption(
    val label: String,
    val colorHex: String,
    val cssClass: String,
    val color: Color,
)

private val ReaderHighlightSwatches: List<HighlightSwatchOption>
    get() = ReaderSelectionMenuStyle.swatches

@Composable
internal fun ReaderSelectionMenu(
    selection: ReaderTextSelection,
    activeHighlightCssClass: String?,
    containerSize: IntSize,
    palette: ReaderChromePalette,
    onHighlight: (HighlightSwatchOption) -> Unit,
    onAddNote: () -> Unit,
    onDefine: () -> Unit,
    onTranslate: () -> Unit,
    onCopy: () -> Unit,
    onSearchInBook: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var menuSize by remember { mutableStateOf(IntSize.Zero) }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density)

    val anchorOffset = computePopoverOffset(
        selection = selection,
        containerSize = containerSize,
        menuSize = menuSize,
        edgePadPx = with(density) { 12.dp.roundToPx() },
        gapAbovePx = with(density) { 14.dp.roundToPx() },
        gapBelowPx = with(density) { 38.dp.roundToPx() },
        safeTopPx = statusBarTopPx + with(density) { 10.dp.roundToPx() },
        safeBottomPx = navBarBottomPx + with(density) { 14.dp.roundToPx() },
    )

    val cardShape = RoundedCornerShape(16.dp)
    val isHighlighted = activeHighlightCssClass != null
    Column(
        modifier = modifier
            .offset { anchorOffset }
            .onSizeChanged { menuSize = it }
            .alpha(if (menuSize.width > 0) 1f else 0f)
            .wrapContentWidth()
            .widthIn(max = 336.dp)
            .shadow(elevation = 14.dp, shape = cardShape)
            .clip(cardShape)
            .background(palette.hudSurface.copy(alpha = 0.98f))
            .border(1.dp, palette.border, cardShape)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (isHighlighted) "Highlighted" else "Highlight",
                color = if (isHighlighted) palette.onSurface else palette.muted,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
                ),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReaderHighlightSwatches.forEach { swatch ->
                    val isActiveColor = activeHighlightCssClass == swatch.cssClass
                    Box(
                        modifier = Modifier
                            .size(if (isActiveColor) 26.dp else 22.dp)
                            .clip(CircleShape)
                            .background(swatch.color)
                            .border(
                                width = if (isActiveColor) 2.dp else 1.dp,
                                color = if (isActiveColor) palette.onSurface else palette.border,
                                shape = CircleShape,
                            )
                            .clickable { onHighlight(swatch) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isActiveColor) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Remove ${swatch.label} highlight",
                                tint = Color(0xFF09090B),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionActionButton(
                icon = Icons.Rounded.EditNote,
                label = "Note",
                palette = palette,
                onClick = onAddNote,
            )
            if (selection.isSingleWord) {
                SelectionActionButton(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    label = "Define",
                    palette = palette,
                    onClick = onDefine,
                )
            }
            SelectionActionButton(
                icon = Icons.Rounded.Translate,
                label = "Translate",
                palette = palette,
                onClick = onTranslate,
            )
            SelectionActionButton(
                icon = Icons.Rounded.ContentCopy,
                label = "Copy",
                palette = palette,
                onClick = onCopy,
            )
            SelectionActionButton(
                icon = Icons.Rounded.Search,
                label = "Search",
                palette = palette,
                onClick = onSearchInBook,
            )
        }
    }
}

private fun computePopoverOffset(
    selection: ReaderTextSelection,
    containerSize: IntSize,
    menuSize: IntSize,
    edgePadPx: Int,
    gapAbovePx: Int,
    gapBelowPx: Int,
    safeTopPx: Int,
    safeBottomPx: Int,
): IntOffset {
    if (containerSize.width <= 0 || containerSize.height <= 0) return IntOffset.Zero
    val centerX = (selection.centerXRatio * containerSize.width).roundToInt()
    val maxX = (containerSize.width - menuSize.width - edgePadPx).coerceAtLeast(edgePadPx)
    val clampedX = (centerX - menuSize.width / 2).coerceIn(edgePadPx, maxX)

    val selTopY = (selection.topRatio * containerSize.height).roundToInt()
    val selBottomY = (selection.bottomRatio * containerSize.height).roundToInt()
    val maxY = (containerSize.height - safeBottomPx - menuSize.height).coerceAtLeast(safeTopPx)
    val aboveY = selTopY - gapAbovePx - menuSize.height
    val belowY = selBottomY + gapBelowPx
    val chosenY = if (aboveY >= safeTopPx) aboveY else belowY.coerceIn(safeTopPx, maxY)

    return IntOffset(x = clampedX, y = chosenY)
}

@Composable
private fun SelectionActionButton(
    icon: ImageVector,
    label: String,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(58.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.onSurface,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = palette.onSurface,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.SansSerif,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun SelectionNoteDialog(
    selectedQuote: String,
    palette: ReaderChromePalette,
    onSave: (noteText: String, colorHex: String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Add Note",
    initialNoteText: String = "",
    initialColorHex: String? = null,
    placeholder: String = "Write your note…",
    showColors: Boolean = true,
) {
    val initialSwatch = remember(initialColorHex) {
        ReaderHighlightSwatches.firstOrNull { it.colorHex.equals(initialColorHex, ignoreCase = true) }
            ?: ReaderHighlightSwatches.first()
    }
    var noteText by remember(selectedQuote, initialNoteText) { mutableStateOf(initialNoteText) }
    var selectedSwatch by remember(initialSwatch) { mutableStateOf(initialSwatch) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.hudSurface,
        title = {
            Text(
                text = title,
                color = palette.onSurface,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "“$selectedQuote”",
                    color = palette.muted,
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                if (showColors) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Highlight:",
                            color = palette.muted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        ReaderHighlightSwatches.forEach { swatch ->
                            val isChosen = swatch == selectedSwatch
                            Box(
                                modifier = Modifier
                                    .size(if (isChosen) 24.dp else 20.dp)
                                    .clip(CircleShape)
                                    .background(swatch.color)
                                    .border(
                                        width = if (isChosen) 2.dp else 1.dp,
                                        color = if (isChosen) palette.onSurface else palette.border,
                                        shape = CircleShape,
                                    )
                                    .clickable { selectedSwatch = swatch },
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text(placeholder, color = palette.muted) },
                    minLines = 3,
                    maxLines = 6,
                    colors = readerTextFieldColors(palette),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = palette.muted)
            }
        },
        confirmButton = {
            TextButton(
                enabled = noteText.trim().isNotEmpty(),
                onClick = { onSave(noteText.trim(), selectedSwatch.colorHex) },
            ) {
                Text("Save", color = palette.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
