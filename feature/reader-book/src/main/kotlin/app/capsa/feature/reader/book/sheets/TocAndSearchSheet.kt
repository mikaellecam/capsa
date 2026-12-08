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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.model.BookChapterEntry
import app.capsa.core.model.BookSearchHit
import app.capsa.feature.reader.book.components.ReaderChromePalette
import app.capsa.feature.reader.book.components.readerTextFieldColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TocAndSearchSheet(
    bookTitle: String,
    chapters: List<BookChapterEntry>,
    chapterPageCounts: Map<Int, Int>,
    currentIndex: Int,
    initialSearchQuery: String = "",
    palette: ReaderChromePalette,
    canSearch: Boolean,
    onSearch: suspend (String) -> List<BookSearchHit>,
    onSelectChapter: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchMode by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery.isNotBlank()) }
    var searchQuery by remember(initialSearchQuery) { mutableStateOf(initialSearchQuery) }
    var searchHits by remember { mutableStateOf<List<BookSearchHit>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery, searchMode) {
        if (!searchMode || searchQuery.trim().length < 2) {
            searchHits = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        searchHits = onSearch(searchQuery)
        isSearching = false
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
                .heightIn(max = 560.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TocSheetHeader(
                bookTitle = bookTitle,
                chapterCount = chapters.size,
                searchMode = searchMode,
                canSearch = canSearch,
                palette = palette,
                onToggleMode = { searchMode = !searchMode },
            )

            if (searchMode) {
                InBookSearchContent(
                    searchQuery = searchQuery,
                    isSearching = isSearching,
                    searchHits = searchHits,
                    palette = palette,
                    onQueryChange = { searchQuery = it },
                    onSelectChapter = onSelectChapter,
                )
            } else {
                ChapterListContent(
                    chapters = chapters,
                    chapterPageCounts = chapterPageCounts,
                    currentIndex = currentIndex,
                    palette = palette,
                    onSelectChapter = onSelectChapter,
                )
            }
        }
    }
}

@Composable
private fun TocSheetHeader(
    bookTitle: String,
    chapterCount: Int,
    searchMode: Boolean,
    canSearch: Boolean,
    palette: ReaderChromePalette,
    onToggleMode: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (searchMode) "Search in Book" else "Table of Contents",
                style = MaterialTheme.typography.titleMedium,
                color = palette.onSurface,
            )
            Text(
                text = "$bookTitle · $chapterCount chapters",
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (canSearch) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                    .clickable(onClick = onToggleMode)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (searchMode) {
                        Icons.AutoMirrored.Rounded.FormatListBulleted
                    } else {
                        Icons.Rounded.Search
                    },
                    contentDescription = null,
                    tint = palette.onSurface,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (searchMode) "Contents" else "Search",
                    color = palette.onSurface,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun InBookSearchContent(
    searchQuery: String,
    isSearching: Boolean,
    searchHits: List<BookSearchHit>,
    palette: ReaderChromePalette,
    onQueryChange: (String) -> Unit,
    onSelectChapter: (Int) -> Unit,
) {
    OutlinedTextField(
        value = searchQuery,
        onValueChange = onQueryChange,
        placeholder = { Text("Search phrases across chapters…", color = palette.muted) },
        singleLine = true,
        leadingIcon = {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.muted)
        },
        colors = readerTextFieldColors(palette),
        modifier = Modifier.fillMaxWidth(),
    )

    when {
        isSearching -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = palette.accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        searchQuery.trim().length >= 2 && searchHits.isEmpty() -> {
            Text(
                text = "No matches found for \"$searchQuery\".",
                color = palette.muted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
        else -> {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                itemsIndexed(
                    items = searchHits,
                    key = { idx, hit -> "${hit.chapterIndex}:$idx:${hit.snippet.hashCode()}" },
                ) { _, hit ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .clickable { onSelectChapter(hit.chapterIndex) }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = hit.chapterTitle,
                            color = palette.onSurface,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = hit.snippet,
                            color = palette.muted,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterListContent(
    chapters: List<BookChapterEntry>,
    chapterPageCounts: Map<Int, Int>,
    currentIndex: Int,
    palette: ReaderChromePalette,
    onSelectChapter: (Int) -> Unit,
) {
    val childrenByParent = remember(chapters) {
        chapters.filter { it.parentIndex != null }.groupBy { it.parentIndex!! }
    }
    val validIndices = remember(chapters) { chapters.map { it.index }.toSet() }
    val topLevelEntries = remember(chapters, validIndices) {
        chapters.filter { it.parentIndex == null || it.parentIndex !in validIndices }
    }
    val initialExpanded = remember(chapters, currentIndex, childrenByParent) {
        val currentEntry = chapters.firstOrNull { it.index == currentIndex }
        buildSet {
            currentEntry?.parentIndex?.let(::add)
            if (childrenByParent.containsKey(currentIndex)) add(currentIndex)
        }
    }
    var expandedParts by remember(chapters, currentIndex) { mutableStateOf(initialExpanded) }
    val visibleRows = remember(topLevelEntries, childrenByParent, expandedParts) {
        buildList {
            for (entry in topLevelEntries) {
                val children = childrenByParent[entry.index].orEmpty()
                add(TocRowItem(entry = entry, childCount = children.size, isChild = false))
                if (children.isNotEmpty() && entry.index in expandedParts) {
                    children.forEach { child ->
                        add(TocRowItem(entry = child, childCount = 0, isChild = true))
                    }
                }
            }
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
    ) {
        items(visibleRows, key = { "${it.entry.index}:${it.entry.href}" }) { row ->
            if (row.childCount > 0) {
                val isExpanded = row.entry.index in expandedParts
                val containsCurrent = row.entry.index == currentIndex ||
                    childrenByParent[row.entry.index].orEmpty().any { it.index == currentIndex }
                TocPartRow(
                    entry = row.entry,
                    childCount = row.childCount,
                    isExpanded = isExpanded,
                    containsCurrent = containsCurrent,
                    palette = palette,
                    onToggleExpand = {
                        expandedParts = if (isExpanded) {
                            expandedParts - row.entry.index
                        } else {
                            expandedParts + row.entry.index
                        }
                    },
                )
            } else {
                TocChapterRow(
                    entry = row.entry,
                    pageCount = chapterPageCounts[row.entry.index],
                    isCurrent = row.entry.index == currentIndex,
                    isChild = row.isChild,
                    palette = palette,
                    onClick = { onSelectChapter(row.entry.index) },
                )
            }
        }
    }
}

private data class TocRowItem(
    val entry: BookChapterEntry,
    val childCount: Int,
    val isChild: Boolean,
)

@Composable
private fun TocPartRow(
    entry: BookChapterEntry,
    childCount: Int,
    isExpanded: Boolean,
    containsCurrent: Boolean,
    palette: ReaderChromePalette,
    onToggleExpand: () -> Unit,
) {
    val borderColor = if (containsCurrent) palette.accent.copy(alpha = 0.55f) else palette.border
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(12.dp))
            .clickable(onClick = onToggleExpand)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                color = palette.onSurface,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (childCount == 1) "1 chapter" else "$childCount chapters",
                color = if (containsCurrent) palette.accent else palette.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Icon(
            imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
            contentDescription = if (isExpanded) "Collapse section" else "Expand section",
            tint = palette.muted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun TocChapterRow(
    entry: BookChapterEntry,
    pageCount: Int?,
    isCurrent: Boolean,
    isChild: Boolean,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
) {
    val pageLabel = when {
        pageCount == null -> "#${entry.index + 1}"
        pageCount == 1 -> "1 p"
        else -> "$pageCount pp"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isChild) 18.dp else 0.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isCurrent) palette.accent else palette.surfaceElevated)
            .border(
                width = 1.dp,
                color = if (isCurrent) palette.accent else palette.border,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = entry.title,
            color = if (isCurrent) palette.onAccent else palette.onSurface,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = pageLabel,
            color = if (isCurrent) palette.onAccent.copy(alpha = 0.8f) else palette.muted,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
