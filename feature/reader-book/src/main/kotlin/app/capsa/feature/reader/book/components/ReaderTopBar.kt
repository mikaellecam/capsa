package app.capsa.feature.reader.book.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.model.BookSearchHit

private val BookmarkAmberColor = Color(0xFFD4AF6A)

@Composable
internal fun ReaderTopBar(
    bookTitle: String,
    isBookmarked: Boolean,
    canSearch: Boolean,
    isSearchExpanded: Boolean,
    searchQuery: String,
    searchHits: List<BookSearchHit>,
    isSearching: Boolean,
    palette: ReaderChromePalette,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectSearchResult: (Int) -> Unit,
    onOpenToc: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var overflowExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.overviewBg)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = if (isSearchExpanded) onCloseSearch else onBack,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = if (isSearchExpanded) "Close search" else "Back to library",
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
                    TopBarNormalContent(
                        bookTitle = bookTitle,
                        isBookmarked = isBookmarked,
                        canSearch = canSearch,
                        overflowExpanded = overflowExpanded,
                        palette = palette,
                        onOpenSearch = onOpenSearch,
                        onOpenToc = onOpenToc,
                        onExpandOverflow = { overflowExpanded = true },
                        onDismissOverflow = { overflowExpanded = false },
                        onToggleBookmark = {
                            overflowExpanded = false
                            onToggleBookmark()
                        },
                        onOpenSettings = {
                            overflowExpanded = false
                            onOpenSettings()
                        },
                    )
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
                        placeholder = "Search in book…",
                        palette = palette,
                        onQueryChange = onSearchQueryChange,
                        onClose = onCloseSearch,
                    )
                }
            }
        }

        val showResultsPanel = isSearchExpanded && (isSearching || searchQuery.trim().length >= 2)
        AnimatedVisibility(
            visible = showResultsPanel,
            enter = expandVertically(animationSpec = tween(durationMillis = 200)) +
                fadeIn(animationSpec = tween(durationMillis = 160)),
            exit = shrinkVertically(animationSpec = tween(durationMillis = 170)) +
                fadeOut(animationSpec = tween(durationMillis = 120)),
        ) {
            InlineSearchResultsPanel(
                searchQuery = searchQuery,
                isSearching = isSearching,
                searchHits = searchHits,
                palette = palette,
                onSelectChapter = onSelectSearchResult,
            )
        }
    }
}

@Composable
private fun TopBarNormalContent(
    bookTitle: String,
    isBookmarked: Boolean,
    canSearch: Boolean,
    overflowExpanded: Boolean,
    palette: ReaderChromePalette,
    onOpenSearch: () -> Unit,
    onOpenToc: () -> Unit,
    onExpandOverflow: () -> Unit,
    onDismissOverflow: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
        ) {
            Text(
                text = bookTitle,
                color = palette.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = palette.muted,
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    text = "Offline Sandbox",
                    color = palette.muted,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    maxLines = 1,
                )
            }
        }

        if (canSearch) {
            IconButton(onClick = onOpenSearch, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search in book",
                    tint = palette.onSurface,
                )
            }
        }

        IconButton(onClick = onOpenToc, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                contentDescription = "Contents and notes",
                tint = palette.onSurface,
            )
        }

        Box {
            IconButton(onClick = onExpandOverflow, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = palette.onSurface,
                )
            }
            DropdownMenu(
                expanded = overflowExpanded,
                onDismissRequest = onDismissOverflow,
                containerColor = palette.hudSurface,
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isBookmarked) "Remove bookmark" else "Bookmark chapter",
                            color = palette.onSurface,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isBookmarked) {
                                Icons.Rounded.Bookmark
                            } else {
                                Icons.Outlined.BookmarkBorder
                            },
                            contentDescription = null,
                            tint = if (isBookmarked) BookmarkAmberColor else palette.onSurface,
                        )
                    },
                    onClick = onToggleBookmark,
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Ebook settings",
                            color = palette.onSurface,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = palette.onSurface,
                        )
                    },
                    onClick = onOpenSettings,
                )
            }
        }
    }
}

@Composable
internal fun InlineSearchInputField(
    query: String,
    placeholder: String,
    palette: ReaderChromePalette,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(end = 10.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = palette.muted,
            modifier = Modifier.size(18.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.muted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = palette.onSurface),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable {
                    keyboardController?.hide()
                    onClose()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close search",
                tint = palette.onSurface.copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun InlineSearchResultsPanel(
    searchQuery: String,
    isSearching: Boolean,
    searchHits: List<BookSearchHit>,
    palette: ReaderChromePalette,
    onSelectChapter: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.hudSurface)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp))
            .heightIn(max = 320.dp)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when {
            isSearching -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = palette.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            searchHits.isEmpty() -> {
                Text(
                    text = "No matches found for \"${searchQuery.trim()}\".",
                    color = palette.muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                )
            }
            else -> {
                Text(
                    text = if (searchHits.size == 1) "1 match" else "${searchHits.size} matches",
                    color = palette.muted,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 4.dp),
                ) {
                    itemsIndexed(
                        items = searchHits,
                        key = { idx, hit -> "${hit.chapterIndex}:$idx:${hit.snippet.hashCode()}" },
                    ) { _, hit ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surfaceElevated)
                                .border(0.75.dp, palette.border, RoundedCornerShape(10.dp))
                                .clickable { onSelectChapter(hit.chapterIndex) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = hit.chapterTitle,
                                color = palette.onSurface,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = hit.snippet,
                                color = palette.muted,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
