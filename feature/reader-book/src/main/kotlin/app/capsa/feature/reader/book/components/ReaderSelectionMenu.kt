package app.capsa.feature.reader.book.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.feature.reader.book.ReaderTextSelection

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
    palette: ReaderChromePalette,
    onHighlight: (HighlightSwatchOption) -> Unit,
    onAddNote: () -> Unit,
    onDefine: () -> Unit,
    onTranslate: () -> Unit,
    onCopy: () -> Unit,
    onSearchInBook: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clip(cardShape)
            .background(palette.hudSurface.copy(alpha = 0.97f))
            .border(1.dp, palette.border, cardShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "“${selection.text}”",
                color = palette.muted,
                style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReaderHighlightSwatches.forEach { swatch ->
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(swatch.color)
                            .border(1.dp, palette.border, CircleShape)
                            .clickable { onHighlight(swatch) },
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear selection",
                    tint = palette.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        HorizontalDivider(color = palette.border.copy(alpha = 0.7f), thickness = 0.75.dp)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionActionButton(
                icon = Icons.Rounded.BorderColor,
                label = "Highlight",
                palette = palette,
                onClick = { onHighlight(ReaderHighlightSwatches.first()) },
            )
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

@Composable
private fun SelectionActionButton(
    icon: ImageVector,
    label: String,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = palette.onSurface,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = palette.onSurface,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.SansSerif,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
internal fun SelectionNoteDialog(
    selectedQuote: String,
    palette: ReaderChromePalette,
    onSave: (noteText: String, colorHex: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var noteText by remember(selectedQuote) { mutableStateOf("") }
    var selectedSwatch by remember { mutableStateOf(ReaderHighlightSwatches.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.hudSurface,
        title = {
            Text(
                text = "Add Note",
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

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text("Write your note…", color = palette.muted) },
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
