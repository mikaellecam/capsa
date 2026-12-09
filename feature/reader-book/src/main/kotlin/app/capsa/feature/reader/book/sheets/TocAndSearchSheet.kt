package app.capsa.feature.reader.book.sheets

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.model.Annotation
import app.capsa.core.model.AnnotationType
import app.capsa.core.model.BookChapterEntry
import app.capsa.feature.reader.book.components.InlineSearchInputField
import app.capsa.feature.reader.book.components.ReaderChromePalette

private enum class SummarySheetTab {
    CONTENTS,
    NOTES,
}

@Composable
internal fun TocAndSearchSheet(
    bookTitle: String,
    chapters: List<BookChapterEntry>,
    chapterPageCounts: Map<Int, Int>,
    currentIndex: Int,
    currentChapterLabel: String,
    annotations: List<Annotation>,
    palette: ReaderChromePalette,
    onSelectChapter: (Int) -> Unit,
    onJumpToAnnotation: (Annotation) -> Unit,
    onAddAnnotation: (AnnotationType, String, String, String) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTab by remember { mutableStateOf(SummarySheetTab.CONTENTS) }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val blockTouchSource = remember { MutableInteractionSource() }
    val normalizedQuery = searchQuery.trim()

    val filteredChapters = remember(chapters, normalizedQuery) {
        if (normalizedQuery.isEmpty()) {
            chapters
        } else {
            chapters.filter { it.title.contains(normalizedQuery, ignoreCase = true) }
        }
    }
    val filteredAnnotations = remember(annotations, normalizedQuery) {
        if (normalizedQuery.isEmpty()) {
            annotations
        } else {
            annotations.filter { ann ->
                ann.noteText?.contains(normalizedQuery, ignoreCase = true) == true ||
                    ann.quoteText?.contains(normalizedQuery, ignoreCase = true) == true
            }
        }
    }

    val closeSearch = {
        isSearchExpanded = false
        searchQuery = ""
    }

    BackHandler(enabled = isSearchExpanded) {
        closeSearch()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.hudSurface)
            .clickable(
                interactionSource = blockTouchSource,
                indication = null,
                onClick = {},
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        SummaryPageTopBar(
            bookTitle = bookTitle,
            chapterCount = chapters.size,
            annotationCount = annotations.size,
            isSearchExpanded = isSearchExpanded,
            searchQuery = searchQuery,
            palette = palette,
            onBack = onDismiss,
            onOpenSearch = { isSearchExpanded = true },
            onCloseSearch = closeSearch,
            onSearchQueryChange = { searchQuery = it },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SummarySheetTabBar(
                activeTab = activeTab,
                isFiltering = normalizedQuery.isNotEmpty(),
                chapterMatchCount = filteredChapters.size,
                annotationCount = filteredAnnotations.size,
                palette = palette,
                onSelectTab = { activeTab = it },
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Crossfade(
                    targetState = activeTab,
                    animationSpec = tween(durationMillis = 160),
                    label = "summaryTabCrossfade",
                ) { tab ->
                    when (tab) {
                        SummarySheetTab.CONTENTS -> {
                            ChapterListContent(
                                chapters = filteredChapters,
                                searchQuery = normalizedQuery,
                                chapterPageCounts = chapterPageCounts,
                                currentIndex = currentIndex,
                                palette = palette,
                                onSelectChapter = onSelectChapter,
                            )
                        }
                        SummarySheetTab.NOTES -> {
                            AnnotationsTabContent(
                                annotations = filteredAnnotations,
                                currentChapterLabel = currentChapterLabel,
                                palette = palette,
                                onJumpToAnnotation = onJumpToAnnotation,
                                onAddAnnotation = onAddAnnotation,
                                onDeleteAnnotation = onDeleteAnnotation,
                                searchQuery = normalizedQuery,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryPageTopBar(
    bookTitle: String,
    chapterCount: Int,
    annotationCount: Int,
    isSearchExpanded: Boolean,
    searchQuery: String,
    palette: ReaderChromePalette,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
) {
    val notesSuffix = when (annotationCount) {
        0 -> ""
        1 -> " · 1 note"
        else -> " · $annotationCount notes"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(
            onClick = if (isSearchExpanded) onCloseSearch else onBack,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = if (isSearchExpanded) "Close search" else "Back to book",
                tint = palette.onSurface,
            )
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = !isSearchExpanded,
                enter = fadeIn(animationSpec = tween(durationMillis = 180, delayMillis = 70)),
                exit = fadeOut(animationSpec = tween(durationMillis = 110)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = bookTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$chapterCount chapters$notesSuffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onOpenSearch, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search chapters and notes",
                            tint = palette.onSurface,
                        )
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isSearchExpanded,
                enter = expandHorizontally(
                    expandFrom = Alignment.End,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                ) + fadeIn(animationSpec = tween(durationMillis = 180)),
                exit = shrinkHorizontally(
                    shrinkTowards = Alignment.End,
                    animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
                ) + fadeOut(animationSpec = tween(durationMillis = 190, delayMillis = 40)),
            ) {
                InlineSearchInputField(
                    query = searchQuery,
                    placeholder = "Search chapters & notes…",
                    palette = palette,
                    onQueryChange = onSearchQueryChange,
                    onClose = onCloseSearch,
                )
            }
        }
    }
}

@Composable
private fun SummarySheetTabBar(
    activeTab: SummarySheetTab,
    isFiltering: Boolean,
    chapterMatchCount: Int,
    annotationCount: Int,
    palette: ReaderChromePalette,
    onSelectTab: (SummarySheetTab) -> Unit,
) {
    val contentsLabel = if (isFiltering) "Contents ($chapterMatchCount)" else "Contents"
    val notesLabel = when {
        isFiltering -> "Notes ($annotationCount)"
        annotationCount > 0 -> "Notes ($annotationCount)"
        else -> "Notes"
    }
    val tabs = listOf(
        Triple(SummarySheetTab.CONTENTS, contentsLabel, Icons.AutoMirrored.Rounded.FormatListBulleted),
        Triple(SummarySheetTab.NOTES, notesLabel, Icons.Rounded.Bookmarks),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEach { (tab, label, icon) ->
            SummaryTabPill(
                label = label,
                icon = icon,
                selected = tab == activeTab,
                palette = palette,
                onClick = { onSelectTab(tab) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SummaryTabPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) palette.accent else palette.surfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) palette.onAccent else palette.muted,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            color = if (selected) palette.onAccent else palette.onSurface,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ChapterListContent(
    chapters: List<BookChapterEntry>,
    searchQuery: String,
    chapterPageCounts: Map<Int, Int>,
    currentIndex: Int,
    palette: ReaderChromePalette,
    onSelectChapter: (Int) -> Unit,
) {
    if (searchQuery.isNotEmpty()) {
        if (chapters.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No chapters matching \"$searchQuery\".",
                    color = palette.muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            return
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            items(chapters, key = { "${it.index}:${it.href}" }) { entry ->
                TocChapterRow(
                    entry = entry,
                    pageCount = chapterPageCounts[entry.index],
                    isCurrent = entry.index == currentIndex,
                    isChild = false,
                    palette = palette,
                    onClick = { onSelectChapter(entry.index) },
                )
            }
        }
        return
    }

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

    val initialVisibleIdx = remember(visibleRows, currentIndex) {
        val match = visibleRows.indexOfFirst { it.entry.index == currentIndex }
        if (match > 1) match - 2 else 0
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialVisibleIdx)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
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
