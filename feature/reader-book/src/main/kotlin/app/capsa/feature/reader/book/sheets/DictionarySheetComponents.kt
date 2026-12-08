package app.capsa.feature.reader.book.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.feature.reader.book.BookGlossaryEntry
import app.capsa.feature.reader.book.components.ReaderChromePalette
import app.capsa.feature.reader.book.components.readerTextFieldColors
import app.capsa.feature.reader.book.dictionary.InstalledDictionaryPack
import app.capsa.feature.reader.book.dictionary.StarDictHit

@Composable
internal fun StarDictHitCard(
    hit: StarDictHit,
    palette: ReaderChromePalette,
    onHighlight: () -> Unit,
    onAddNote: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = hit.headword,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DictionaryBadge(label = hit.dictionaryName, palette = palette)
        }

        Text(
            text = hit.definition,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onSurface,
        )

        HorizontalDivider(color = palette.border, thickness = 1.dp)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DictionaryActionChip(
                label = "Highlight",
                icon = Icons.Rounded.Bookmark,
                palette = palette,
                onClick = onHighlight,
            )
            DictionaryActionChip(
                label = "Add Note",
                icon = Icons.Rounded.EditNote,
                palette = palette,
                onClick = onAddNote,
            )
            Spacer(modifier = Modifier.weight(1f))
            DictionaryActionChip(
                label = "Copy",
                icon = Icons.Rounded.ContentCopy,
                palette = palette,
                onClick = onCopy,
            )
        }
    }
}

@Composable
internal fun BookGlossaryCard(
    entry: BookGlossaryEntry,
    palette: ReaderChromePalette,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = entry.term,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = palette.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DictionaryBadge(label = "Book Glossary", palette = palette)
            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete glossary entry",
                    tint = palette.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            text = entry.definition,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onSurface,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            DictionaryActionChip(
                label = "Copy",
                icon = Icons.Rounded.ContentCopy,
                palette = palette,
                onClick = onCopy,
            )
        }
    }
}

@Composable
internal fun ExternalDictionaryRow(
    query: String,
    palette: ReaderChromePalette,
    onOpenExternal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenExternal)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = palette.onSurface,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Look up \"$query\" in external dictionary",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = palette.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Aard2, GoldenDict, ColorDict, Livio, or system Define",
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun GlossaryTermComposerCard(
    term: String,
    definition: String,
    palette: ReaderChromePalette,
    onTermChange: (String) -> Unit,
    onDefinitionChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Add story term to Book Glossary",
            style = MaterialTheme.typography.labelLarge,
            color = palette.onSurface,
        )
        OutlinedTextField(
            value = term,
            onValueChange = onTermChange,
            placeholder = { Text("Term (e.g. Helldiver)", color = palette.muted) },
            singleLine = true,
            colors = readerTextFieldColors(palette),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = definition,
            onValueChange = onDefinitionChange,
            placeholder = { Text("Your note or in-world definition…", color = palette.muted) },
            minLines = 2,
            maxLines = 4,
            colors = readerTextFieldColors(palette),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            DictionaryActionChip(
                label = "Cancel",
                icon = Icons.Rounded.DeleteOutline,
                palette = palette,
                onClick = onCancel,
            )
            DictionaryActionChip(
                label = "Save Term",
                icon = Icons.Rounded.Add,
                palette = palette,
                onClick = onSave,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuggestionChipsRow(
    suggestions: List<String>,
    palette: ReaderChromePalette,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        suggestions.forEach { word ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                    .clickable { onSelect(word) }
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
                Text(
                    text = word,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.onSurface,
                )
            }
        }
    }
}

@Composable
internal fun InstalledDictionariesCard(
    packs: List<InstalledDictionaryPack>,
    palette: ReaderChromePalette,
    onImportPacks: () -> Unit,
    onDeletePack: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceElevated.copy(alpha = 0.72f))
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "OFFLINE STARDICT PACKS",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.muted,
                )
                Text(
                    text = if (packs.isEmpty()) {
                        "Import any free StarDict (.zip or .ifo/.idx/.dict.dz) dictionary"
                    } else {
                        "${packs.size} offline ${if (packs.size == 1) "dictionary" else "dictionaries"} installed"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.muted,
                )
            }
            DictionaryActionChip(
                label = "Import",
                icon = Icons.Rounded.FileUpload,
                palette = palette,
                onClick = onImportPacks,
            )
        }

        packs.forEach { pack ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.hudSurface)
                    .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pack.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${pack.wordCount} entries · 100% offline",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.muted,
                    )
                }
                IconButton(
                    onClick = { onDeletePack(pack.id) },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove dictionary",
                        tint = palette.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun DictionaryActionChip(
    label: String,
    icon: ImageVector,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.hudSurface)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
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
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.SansSerif),
        )
    }
}

@Composable
private fun DictionaryBadge(
    label: String,
    palette: ReaderChromePalette,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.hudSurface)
            .border(0.75.dp, palette.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
