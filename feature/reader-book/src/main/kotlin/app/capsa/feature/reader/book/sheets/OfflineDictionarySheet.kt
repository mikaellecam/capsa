package app.capsa.feature.reader.book.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.feature.reader.book.BookGlossaryEntry
import app.capsa.feature.reader.book.components.ReaderChromePalette
import app.capsa.feature.reader.book.components.readerTextFieldColors
import app.capsa.feature.reader.book.dictionary.CatalogDictionaryPack
import app.capsa.feature.reader.book.dictionary.DictionaryLookupResult
import app.capsa.feature.reader.book.dictionary.InstalledDictionaryPack

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OfflineDictionarySheet(
    initialQuery: String,
    installedPacks: List<InstalledDictionaryPack>,
    downloadingPackId: String?,
    downloadProgress: Float,
    bookGlossary: List<BookGlossaryEntry>,
    palette: ReaderChromePalette,
    onLookup: suspend (String) -> DictionaryLookupResult,
    onDownloadCatalogPack: (CatalogDictionaryPack) -> Unit,
    onImportPacks: () -> Unit,
    onDeletePack: (String) -> Unit,
    onSaveGlossaryTerm: (String, String) -> Unit,
    onDeleteGlossaryTerm: (String) -> Unit,
    onOpenExternalDictionary: (String) -> Unit,
    onHighlightWord: (String, String) -> Unit,
    onAddNoteWord: (String, String) -> Unit,
    onCopyWord: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var lookupResult by remember {
        mutableStateOf(DictionaryLookupResult(query = "", hits = emptyList(), suggestions = emptyList()))
    }
    var isSearching by remember { mutableStateOf(false) }
    var showGlossaryComposer by remember { mutableStateOf(false) }
    var composerTerm by remember(initialQuery) { mutableStateOf(initialQuery) }
    var composerDefinition by remember { mutableStateOf("") }

    LaunchedEffect(query, installedPacks) {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || installedPacks.isEmpty()) {
            lookupResult = DictionaryLookupResult(query = trimmed, hits = emptyList(), suggestions = emptyList())
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        lookupResult = onLookup(trimmed)
        isSearching = false
    }

    val trimmedQuery = query.trim()
    val matchingGlossary = remember(trimmedQuery, bookGlossary) {
        if (trimmedQuery.isEmpty()) {
            bookGlossary
        } else {
            bookGlossary.filter { entry ->
                entry.term.contains(trimmedQuery, ignoreCase = true) ||
                    entry.definition.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.hudSurface,
        contentColor = palette.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DictionarySheetHeader(
                packCount = installedPacks.size,
                glossaryCount = bookGlossary.size,
                palette = palette,
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search word or long-press text in book…", color = palette.muted) },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.muted)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint = palette.muted,
                            )
                        }
                    }
                },
                colors = readerTextFieldColors(palette),
                modifier = Modifier.fillMaxWidth(),
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                if (isSearching) {
                    item(key = "dict_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = palette.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                if (matchingGlossary.isNotEmpty()) {
                    item(key = "glossary_header") {
                        SectionLabel(
                            text = if (trimmedQuery.isEmpty()) "BOOK GLOSSARY" else "BOOK GLOSSARY MATCHES",
                            palette = palette,
                        )
                    }
                    items(matchingGlossary, key = { "glossary_${it.annotationId}" }) { entry ->
                        BookGlossaryCard(
                            entry = entry,
                            palette = palette,
                            onCopy = { onCopyWord(entry.term) },
                            onDelete = { onDeleteGlossaryTerm(entry.annotationId) },
                        )
                    }
                }

                if (lookupResult.hits.isNotEmpty()) {
                    item(key = "stardict_header") {
                        SectionLabel(text = "OFFLINE DICTIONARY", palette = palette)
                    }
                    items(
                        items = lookupResult.hits,
                        key = { "hit_${it.dictionaryId}_${it.headword}_${it.definition.hashCode()}" },
                    ) { hit ->
                        StarDictHitCard(
                            hit = hit,
                            palette = palette,
                            onHighlight = { onHighlightWord(hit.headword, hit.definition) },
                            onAddNote = { onAddNoteWord(hit.headword, hit.definition) },
                            onCopy = { onCopyWord(hit.headword) },
                        )
                    }
                } else if (trimmedQuery.isNotEmpty() && !isSearching && matchingGlossary.isEmpty()) {
                    item(key = "no_local_match") {
                        NoLocalDefinitionCard(
                            query = trimmedQuery,
                            hasPacks = installedPacks.isNotEmpty(),
                            palette = palette,
                        )
                    }
                }

                if (lookupResult.suggestions.isNotEmpty() && lookupResult.hits.isEmpty()) {
                    item(key = "suggestions") {
                        SuggestionChipsRow(
                            suggestions = lookupResult.suggestions,
                            palette = palette,
                            onSelect = { chosen -> query = chosen },
                        )
                    }
                }

                if (trimmedQuery.isNotEmpty()) {
                    item(key = "external_dict") {
                        ExternalDictionaryRow(
                            query = trimmedQuery,
                            palette = palette,
                            onOpenExternal = { onOpenExternalDictionary(trimmedQuery) },
                        )
                    }
                }

                item(key = "glossary_composer") {
                    if (showGlossaryComposer) {
                        GlossaryTermComposerCard(
                            term = composerTerm,
                            definition = composerDefinition,
                            palette = palette,
                            onTermChange = { composerTerm = it },
                            onDefinitionChange = { composerDefinition = it },
                            onSave = {
                                onSaveGlossaryTerm(composerTerm, composerDefinition)
                                composerDefinition = ""
                                showGlossaryComposer = false
                            },
                            onCancel = { showGlossaryComposer = false },
                        )
                    } else {
                        AddBookTermTriggerRow(
                            query = trimmedQuery,
                            palette = palette,
                            onClick = {
                                composerTerm = trimmedQuery
                                composerDefinition = ""
                                showGlossaryComposer = true
                            },
                        )
                    }
                }

                item(key = "catalog_packs") {
                    val installedIds = remember(installedPacks) {
                        installedPacks.mapTo(HashSet()) { it.id }
                    }
                    DictionaryCatalogCard(
                        installedPackIds = installedIds,
                        downloadingPackId = downloadingPackId,
                        downloadProgress = downloadProgress,
                        initiallyExpanded = installedPacks.isEmpty(),
                        palette = palette,
                        onDownloadPack = onDownloadCatalogPack,
                    )
                }

                item(key = "installed_packs") {
                    InstalledDictionariesCard(
                        packs = installedPacks,
                        palette = palette,
                        onImportPacks = onImportPacks,
                        onDeletePack = onDeletePack,
                    )
                }
            }
        }
    }
}

@Composable
private fun DictionarySheetHeader(
    packCount: Int,
    glossaryCount: Int,
    palette: ReaderChromePalette,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Offline Dictionary",
            style = MaterialTheme.typography.titleMedium,
            color = palette.onSurface,
        )
        Text(
            text = "$packCount packs · $glossaryCount glossary",
            style = MaterialTheme.typography.labelSmall,
            color = palette.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SectionLabel(text: String, palette: ReaderChromePalette) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = palette.muted,
    )
}

@Composable
private fun NoLocalDefinitionCard(
    query: String,
    hasPacks: Boolean,
    palette: ReaderChromePalette,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated.copy(alpha = 0.65f))
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        Text(
            text = if (hasPacks) {
                "No entry for \"$query\" in your installed StarDict packs. You can look it up " +
                    "in an external dictionary app or save a custom note in this book's glossary."
            } else {
                "No offline StarDict dictionary installed yet. Download a free pack below " +
                    "in one tap for instant offline definitions & translations, or import your own."
            },
            style = MaterialTheme.typography.bodySmall,
            color = palette.muted,
        )
    }
}

@Composable
private fun AddBookTermTriggerRow(
    query: String,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = palette.onSurface,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = if (query.isNotEmpty()) {
                "Add \"$query\" to this book's glossary"
            } else {
                "Add a story-specific term to this book's glossary"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
