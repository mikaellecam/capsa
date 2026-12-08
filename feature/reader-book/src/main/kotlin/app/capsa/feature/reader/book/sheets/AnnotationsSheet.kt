package app.capsa.feature.reader.book.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.model.Annotation
import app.capsa.core.model.AnnotationType
import app.capsa.feature.reader.book.components.ReaderChromePalette
import app.capsa.feature.reader.book.components.readerTextFieldColors
import android.graphics.Color as AndroidColor

private val AnnotationColorChoices = listOf(
    "#D4AF6A" to Color(0xFFD4AF6A),
    "#818CF8" to Color(0xFF818CF8),
    "#4ADE80" to Color(0xFF4ADE80),
    "#E06C62" to Color(0xFFE06C62),
)

private val DefaultAnnotationAmber = Color(0xFFD4AF6A)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AnnotationsSheet(
    annotations: List<Annotation>,
    currentChapterLabel: String,
    palette: ReaderChromePalette,
    onJumpToAnnotation: (Annotation) -> Unit,
    onAddAnnotation: (AnnotationType, String, String, String) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showComposer by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.hudSurface,
        contentColor = palette.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnnotationsSheetHeader(
                count = annotations.size,
                currentChapterLabel = currentChapterLabel,
                showComposer = showComposer,
                palette = palette,
                onToggleComposer = { showComposer = !showComposer },
            )

            AnimatedVisibility(visible = showComposer) {
                AnnotationComposerCard(
                    palette = palette,
                    onSave = { type, quote, note, colorHex ->
                        onAddAnnotation(type, quote, note, colorHex)
                        showComposer = false
                    },
                )
            }

            if (annotations.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No highlights, notes, or bookmarks yet for this title.",
                        color = palette.muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    items(annotations, key = { it.id }) { annotation ->
                        AnnotationListRow(
                            annotation = annotation,
                            palette = palette,
                            onJump = { onJumpToAnnotation(annotation) },
                            onDelete = { onDeleteAnnotation(annotation.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnotationsSheetHeader(
    count: Int,
    currentChapterLabel: String,
    showComposer: Boolean,
    palette: ReaderChromePalette,
    onToggleComposer: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = "Highlights, Notes & Bookmarks",
                style = MaterialTheme.typography.titleMedium,
                color = palette.onSurface,
            )
            Text(
                text = "$count saved · $currentChapterLabel",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(palette.accent)
                .clickable(onClick = onToggleComposer)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (showComposer) Icons.Rounded.Close else Icons.Rounded.Add,
                contentDescription = null,
                tint = palette.onAccent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (showComposer) "Cancel" else "New Note",
                color = palette.onAccent,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun AnnotationComposerCard(
    palette: ReaderChromePalette,
    onSave: (AnnotationType, String, String, String) -> Unit,
) {
    var quoteDraft by remember { mutableStateOf("") }
    var noteDraft by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(AnnotationType.HIGHLIGHT) }
    var selectedColorHex by remember { mutableStateOf("#D4AF6A") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                AnnotationType.HIGHLIGHT to "Highlight",
                AnnotationType.NOTE to "Note",
            ).forEach { (type, label) ->
                val active = selectedType == type
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) palette.accent else palette.hudSurface)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                        .clickable { selectedType = type }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = label,
                        color = if (active) palette.onAccent else palette.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            AnnotationColorChoices.forEach { (hex, color) ->
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selectedColorHex == hex) 2.dp else 0.5.dp,
                            color = if (selectedColorHex == hex) {
                                palette.onSurface
                            } else {
                                palette.border
                            },
                            shape = CircleShape,
                        )
                        .clickable { selectedColorHex = hex },
                )
            }
        }

        OutlinedTextField(
            value = quoteDraft,
            onValueChange = { quoteDraft = it },
            placeholder = { Text("Quoted passage (optional)…", color = palette.muted) },
            colors = readerTextFieldColors(palette),
            maxLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = noteDraft,
            onValueChange = { noteDraft = it },
            placeholder = { Text("Your thought or reflection…", color = palette.muted) },
            colors = readerTextFieldColors(palette),
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )

        Box(
            modifier = Modifier
                .align(Alignment.End)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.accent)
                .clickable {
                    if (quoteDraft.isNotBlank() || noteDraft.isNotBlank()) {
                        onSave(selectedType, quoteDraft.trim(), noteDraft.trim(), selectedColorHex)
                        quoteDraft = ""
                        noteDraft = ""
                    }
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = "Save",
                color = palette.onAccent,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun AnnotationListRow(
    annotation: Annotation,
    palette: ReaderChromePalette,
    onJump: () -> Unit,
    onDelete: () -> Unit,
) {
    val accentBarColor = parseAnnotationColor(annotation.colorHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onJump)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(42.dp)
                .clip(CircleShape)
                .background(accentBarColor),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = annotation.type.name,
                color = accentBarColor,
                style = MaterialTheme.typography.labelSmall,
            )
            if (!annotation.quoteText.isNullOrBlank()) {
                Text(
                    text = "“${annotation.quoteText}”",
                    color = palette.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!annotation.noteText.isNullOrBlank()) {
                Text(
                    text = annotation.noteText.orEmpty(),
                    color = palette.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Delete annotation",
                tint = palette.muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun parseAnnotationColor(colorHex: String?): Color {
    if (colorHex.isNullOrBlank()) return DefaultAnnotationAmber
    return runCatching { Color(AndroidColor.parseColor(colorHex)) }
        .getOrDefault(DefaultAnnotationAmber)
}
