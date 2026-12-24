package app.capsa.feature.reader.book.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.feature.reader.book.dictionary.ActiveDefinitionPopover
import app.capsa.feature.reader.book.dictionary.DefinitionSection
import app.capsa.feature.reader.book.dictionary.OWN_DEFINITION_LABEL

/** Definition of one word from the installed dictionaries and the reader's own definitions. */
@Composable
internal fun ReaderDefinitionPopover(
    popover: ActiveDefinitionPopover,
    containerSize: IntSize,
    palette: ReaderChromePalette,
    onSelectSuggestion: (String) -> Unit,
    onGetDictionaries: () -> Unit,
    onWriteOwnDefinition: () -> Unit,
    onSaveAsNote: (definition: String) -> Unit,
    onCopy: (definition: String) -> Unit,
    onOpenExternal: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnchoredPopover(
        selection = popover.selection,
        containerSize = containerSize,
        palette = palette,
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        Text(
            text = popover.word,
            color = palette.onSurface,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        PopoverDivider(palette = palette)

        when {
            popover.isLoading -> PopoverLoadingRow(text = "Looking up…", palette = palette)
            popover.sections.isNotEmpty() -> DefinitionSections(sections = popover.sections, palette = palette)
            popover.hasDictionaries -> {
                PopoverMessage(text = "Your dictionaries have no entry for this word.", palette = palette)
                SuggestionChips(
                    suggestions = popover.suggestions,
                    palette = palette,
                    onSelect = onSelectSuggestion,
                )
            }
            else -> PopoverMessage(
                text = "Download a free dictionary to see definitions without a connection.",
                palette = palette,
            )
        }

        if (!popover.isLoading) {
            DefinitionActions(
                popover = popover,
                palette = palette,
                onGetDictionaries = onGetDictionaries,
                onWriteOwnDefinition = onWriteOwnDefinition,
                onSaveAsNote = onSaveAsNote,
                onCopy = onCopy,
                onOpenExternal = onOpenExternal,
            )
        }
    }
}

@Composable
private fun DefinitionSections(
    sections: List<DefinitionSection>,
    palette: ReaderChromePalette,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        sections.forEach { section ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = section.source,
                    color = palette.muted,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = section.text,
                    color = palette.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionChips(
    suggestions: List<String>,
    palette: ReaderChromePalette,
    onSelect: (String) -> Unit,
) {
    if (suggestions.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        suggestions.forEach { word ->
            Text(
                text = word,
                color = palette.onSurface,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surfaceElevated)
                    .clickable { onSelect(word) }
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun DefinitionActions(
    popover: ActiveDefinitionPopover,
    palette: ReaderChromePalette,
    onGetDictionaries: () -> Unit,
    onWriteOwnDefinition: () -> Unit,
    onSaveAsNote: (String) -> Unit,
    onCopy: (String) -> Unit,
    onOpenExternal: () -> Unit,
) {
    val first = popover.sections.firstOrNull()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            first?.source == OWN_DEFINITION_LABEL -> PopoverActionPill(
                icon = Icons.Rounded.Edit,
                label = "Edit",
                palette = palette,
                onClick = onWriteOwnDefinition,
                modifier = Modifier.weight(1f),
            )
            first != null -> PopoverActionPill(
                icon = Icons.Rounded.EditNote,
                label = "Save Note",
                palette = palette,
                onClick = { onSaveAsNote(first.text) },
                modifier = Modifier.weight(1f),
            )
            popover.hasDictionaries -> PopoverActionPill(
                icon = Icons.Rounded.Add,
                label = "Write my own",
                palette = palette,
                onClick = onWriteOwnDefinition,
                modifier = Modifier.weight(1f),
            )
            else -> PopoverActionPill(
                icon = Icons.Rounded.Download,
                label = "Get dictionaries",
                palette = palette,
                onClick = onGetDictionaries,
                modifier = Modifier.weight(1f),
            )
        }
        if (first != null) {
            PopoverActionPill(
                icon = Icons.Rounded.ContentCopy,
                label = "Copy",
                palette = palette,
                onClick = { onCopy(first.text) },
                modifier = Modifier.weight(1f),
            )
        }
        PopoverExternalAppButton(
            contentDescription = "Open in dictionary app",
            palette = palette,
            onClick = onOpenExternal,
        )
    }
}
