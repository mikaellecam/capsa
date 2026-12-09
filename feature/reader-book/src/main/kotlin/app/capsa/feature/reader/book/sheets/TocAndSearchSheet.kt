package app.capsa.feature.reader.book.sheets

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
    val blockTouchSource = remember { MutableInteractionSource() }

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
            palette = palette,
            onBack = onDismiss,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SummarySheetTabBar(
                activeTab = activeTab,
                annotationCount = annotations.size,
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
                                chapters = chapters,
                                chapterPageCounts = chapterPageCounts,
                                currentIndex = currentIndex,
                                palette = palette,
                                onSelectChapter = onSelectChapter,
                            )
                        }
                        SummarySheetTab.NOTES -> {
                            AnnotationsTabContent(
                                annotations = annotations,
                                currentChapterLabel = currentChapterLabel,
                                palette = palette,
                                onJumpToAnnotation = onJumpToAnnotation,
                                onAddAnnotation = onAddAnnotation,
                                onDeleteAnnotation = onDeleteAnnotation,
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
    palette: ReaderChromePalette,
    onBack: () -> Unit,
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
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back to book",
                tint = palette.onSurface,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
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
    }
}

@Composable
private fun SummarySheetTabBar(
    activeTab: SummarySheetTab,
    annotationCount: Int,
    palette: ReaderChromePalette,
    onSelectTab: (SummarySheetTab) -> Unit,
) {
    val notesLabel = if (annotationCount > 0) "Notes ($annotationCount)" else "Notes"
    val tabs = listOf(
        Triple(SummarySheetTab.CONTENTS, "Contents", Icons.AutoMirrored.Rounded.FormatListBulleted),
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
