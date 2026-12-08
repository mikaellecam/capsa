package app.capsa.feature.discover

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.CapsaFilterChipRow
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.CatalogSearchItem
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
    onFindInBrowser: (String) -> Unit,
) {
    val viewModel: NextReadsViewModel = viewModel(factory = NextReadsViewModel.factory(repository))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        NextReadsTopHeader(
            queuedCount = uiState.totalWishlistCount,
            searchQuery = uiState.searchQuery,
            isSearching = uiState.isSearching,
            onBack = onBack,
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
                canMoveDown = uiState.canMoveUpNextDown,
                onOpenWork = onOpenWork,
                onFindInBrowser = onFindInBrowser,
                onMoveDown = { workId -> viewModel.moveItemInWishlist(workId, +1) },
                onRemove = viewModel::removeWork,
            )

            if (uiState.queuedRest.isNotEmpty()) {
                nextReadsPriorityQueueSection(
                    queuedRest = uiState.queuedRest,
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
    queuedCount: Int,
    searchQuery: String,
    isSearching: Boolean,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceHigh)
                        .border(0.75.dp, colors.border, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Text(
                    text = "Next Reads",
                    color = colors.onBackground,
                    style = MaterialTheme.typography.headlineLarge,
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.surfaceHigh)
                    .border(1.dp, colors.border, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "$queuedCount queued",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        DiscoverSearchBar(
            query = searchQuery,
            onQueryChange = onQueryChange,
            placeholder = "Search Open Library & AniList to wishlist…",
            isLoading = isSearching,
        )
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
    onOpenWork: (String) -> Unit,
    onFindInBrowser: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    if (upNextWork != null) {
        item(key = "up_next_hero_${upNextWork.id}") {
            UpNextHeroCard(
                work = upNextWork,
                canMoveDown = canMoveDown,
                onOpenWork = { onOpenWork(upNextWork.id) },
                onFindInBrowser = {
                    onFindInBrowser(
                        buildSmartBrowserSearchUrl(
                            upNextWork.title,
                            upNextWork.authors.firstOrNull(),
                        ),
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
    onOpenWork: (String) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onFindInBrowser: (String) -> Unit,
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
            canMoveUp = true,
            canMoveDown = !isLast,
            onClick = { onOpenWork(work.id) },
            onMoveUp = { onMoveUp(work.id) },
            onMoveDown = { onMoveDown(work.id) },
            onFindInBrowser = {
                onFindInBrowser(
                    buildSmartBrowserSearchUrl(work.title, work.authors.firstOrNull()),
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
