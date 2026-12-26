package app.capsa.feature.discover

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.CapsaFilterChipRow
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.MediaType
import app.capsa.core.model.Work
import app.capsa.feature.discover.components.CatalogWishlistResultRow
import app.capsa.feature.discover.components.DiscoverSearchBar
import app.capsa.feature.discover.components.QueuedWishlistRow
import app.capsa.feature.discover.components.UpNextHeroCard

@Composable
fun NextReadsScreen(
    repository: CapsaRepository,
    onBack: () -> Unit,
    onOpenWork: (String) -> Unit,
    onReadWork: (Work) -> Unit,
    onFindInBrowser: (query: String, mediaType: MediaType) -> Unit,
) {
    val viewModel: NextReadsViewModel = viewModel(factory = NextReadsViewModel.factory(repository))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current
    var searchExpanded by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        NextReadsTopHeader(
            searchExpanded = searchExpanded,
            searchQuery = uiState.searchQuery,
            isSearching = uiState.isSearching,
            onBack = onBack,
            onToggleSearch = {
                searchExpanded = !searchExpanded
                if (!searchExpanded) viewModel.onSearchQueryChange("")
            },
            onQueryChange = viewModel::onSearchQueryChange,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.75.dp)
                .background(colors.border),
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "format_chips") {
                CapsaFilterChipRow(
                    options = NextReadsFormatFilters,
                    selected = uiState.selectedFormat,
                    onSelect = viewModel::onSelectFormat,
                )
            }

            if (uiState.searchQuery.isNotBlank()) {
                nextReadsSearchSection(
                    uiState = uiState,
                    findExistingWork = viewModel::findExistingWork,
                    onOpenWork = onOpenWork,
                    onAddToWishlist = viewModel::addToWishlist,
                )
            }

            nextReadsUpNextSection(
                upNextWork = uiState.upNextWork,
                hasFile = uiState.upNextWork?.id in uiState.workIdsWithFile,
                onReadWork = onReadWork,
                canMoveDown = uiState.canMoveUpNextDown,
                onOpenWork = onOpenWork,
                onFindInBrowser = onFindInBrowser,
                onMoveDown = { workId -> viewModel.moveItemInWishlist(workId, +1) },
                onRemove = viewModel::removeWork,
            )

            if (uiState.queuedRest.isNotEmpty()) {
                nextReadsPriorityQueueSection(
                    queuedRest = uiState.queuedRest,
                    workIdsWithFile = uiState.workIdsWithFile,
                    onOpenWork = onOpenWork,
                    onMoveUp = { workId -> viewModel.moveItemInWishlist(workId, -1) },
                    onMoveDown = { workId -> viewModel.moveItemInWishlist(workId, +1) },
                    onFindInBrowser = onFindInBrowser,
                    onRemove = viewModel::removeWork,
                )
            }
        }
    }
}

@Composable
private fun NextReadsTopHeader(
    searchExpanded: Boolean,
    searchQuery: String,
    isSearching: Boolean,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .height(56.dp)
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = if (searchExpanded) onToggleSearch else onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = if (searchExpanded) "Close search" else "Back",
                tint = colors.onSurface,
            )
        }

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = !searchExpanded,
                enter = fadeIn(animationSpec = tween(durationMillis = 180, delayMillis = 70)),
                exit = fadeOut(animationSpec = tween(durationMillis = 110)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Next Reads",
                        color = colors.onBackground,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.4).sp,
                        ),
                    )
                    IconButton(
                        onClick = onToggleSearch,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search catalog to wishlist",
                            tint = colors.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = searchExpanded,
                enter = expandHorizontally(
                    expandFrom = Alignment.End,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                ) + fadeIn(animationSpec = tween(durationMillis = 180)),
                exit = shrinkHorizontally(
                    shrinkTowards = Alignment.End,
                    animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
                ) + fadeOut(animationSpec = tween(durationMillis = 190, delayMillis = 40)),
            ) {
                DiscoverSearchBar(
                    query = searchQuery,
                    onQueryChange = onQueryChange,
                    placeholder = "Search catalog to wishlist…",
                    isLoading = isSearching,
                    autoFocus = true,
                    onClose = onToggleSearch,
                )
            }
        }
    }
}

private fun LazyListScope.nextReadsSearchSection(
    uiState: NextReadsUiState,
    findExistingWork: (CatalogSearchItem) -> Work?,
    onOpenWork: (String) -> Unit,
    onAddToWishlist: (CatalogSearchItem) -> Unit,
) {
    item(key = "search_results_header") {
        val colors = LocalCapsaColors.current
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "OPEN LIBRARY & ANILIST RESULTS (${uiState.searchResults.size})",
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium,
            )
            if (uiState.searchStatusNote != null) {
                Text(
                    text = uiState.searchStatusNote,
                    color = colors.sanitized,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }

    if (uiState.searchResults.isEmpty() && !uiState.isSearching) {
        item(key = "search_empty") {
            val colors = LocalCapsaColors.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                    .padding(16.dp),
            ) {
                Text(
                    text = "No titles matched \"${uiState.searchQuery.trim()}\". Try another keyword.",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    } else {
        items(
            items = uiState.searchResults,
            key = { "catalog:${it.provider}:${it.externalId}" },
        ) { item ->
            val existing = findExistingWork(item)
            CatalogWishlistResultRow(
                item = item,
                isQueued = existing != null,
                onQueueClick = {
                    if (existing != null) {
                        onOpenWork(existing.id)
                    } else {
                        onAddToWishlist(item)
                    }
                },
            )
        }
    }
}

private fun LazyListScope.nextReadsUpNextSection(
    upNextWork: Work?,
    canMoveDown: Boolean,
    hasFile: Boolean,
    onReadWork: (Work) -> Unit,
    onOpenWork: (String) -> Unit,
    onFindInBrowser: (query: String, mediaType: MediaType) -> Unit,
    onMoveDown: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    if (upNextWork != null) {
        item(key = "up_next_hero_${upNextWork.id}") {
            UpNextHeroCard(
                work = upNextWork,
                hasFile = hasFile,
                onRead = { onReadWork(upNextWork) },
                canMoveDown = canMoveDown,
                onOpenWork = { onOpenWork(upNextWork.id) },
                onFindInBrowser = {
                    onFindInBrowser(
                        buildBrowserQuery(upNextWork.title, upNextWork.authors.firstOrNull(), upNextWork.mediaType),
                        upNextWork.mediaType,
                    )
                },
                onMoveDown = { onMoveDown(upNextWork.id) },
                onRemove = { onRemove(upNextWork.id) },
            )
        }
    } else {
        item(key = "wishlist_empty") {
            EmptyWishlistCard()
        }
    }
}

private fun LazyListScope.nextReadsPriorityQueueSection(
    queuedRest: List<Work>,
    workIdsWithFile: Set<String>,
    onOpenWork: (String) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onFindInBrowser: (query: String, mediaType: MediaType) -> Unit,
    onRemove: (String) -> Unit,
) {
    item(key = "queue_section_header") {
        val colors = LocalCapsaColors.current
        Text(
            text = "PRIORITY QUEUE",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 4.dp),
        )
    }

    itemsIndexed(
        items = queuedRest,
        key = { _, work -> work.id },
    ) { index, work ->
        val displayRank = index + 2
        val isLast = index == queuedRest.lastIndex
        QueuedWishlistRow(
            rankNumber = displayRank,
            work = work,
            hasFile = work.id in workIdsWithFile,
            canMoveUp = true,
            canMoveDown = !isLast,
            onClick = { onOpenWork(work.id) },
            onMoveUp = { onMoveUp(work.id) },
            onMoveDown = { onMoveDown(work.id) },
            onFindInBrowser = {
                onFindInBrowser(
                    buildBrowserQuery(work.title, work.authors.firstOrNull(), work.mediaType),
                    work.mediaType,
                )
            },
            onRemove = { onRemove(work.id) },
        )
    }
}

@Composable
private fun EmptyWishlistCard() {
    val colors = LocalCapsaColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Your Next Reads queue is empty",
            color = colors.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = "Search Open Library & AniList above to wishlist books, manga, " +
                "or webtoons with zero files downloaded.",
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
