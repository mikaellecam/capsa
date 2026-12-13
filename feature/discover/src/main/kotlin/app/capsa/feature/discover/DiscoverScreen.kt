package app.capsa.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.CapsaFilterChipRow
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.Work
import app.capsa.feature.discover.components.CatalogGridRow
import app.capsa.feature.discover.components.CatalogSectionHeader
import app.capsa.feature.discover.components.DiscoverGuidedChooser
import app.capsa.feature.discover.components.DiscoverStickyHeader
import app.capsa.feature.discover.components.EmptyCatalogCard
import app.capsa.feature.discover.components.SmartBrowserHeroCard
import app.capsa.feature.discover.components.YourSourcesSection
import app.capsa.feature.discover.sheets.CatalogItemDetailSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    repository: CapsaRepository,
    onOpenSmartBrowser: (String?) -> Unit,
    onOpenSources: () -> Unit,
    onOpenNextReads: () -> Unit,
    onOpenWork: (String) -> Unit,
) {
    val viewModel: DiscoverViewModel = viewModel(factory = DiscoverViewModel.factory(repository))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var skippedOnboarding by rememberSaveable { mutableStateOf(false) }
    val showGuidedChooser = uiState.existingWorkByKey.isEmpty() &&
        !skippedOnboarding &&
        !searchExpanded &&
        uiState.searchQuery.isBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        DiscoverStickyHeader(
            wishlistCount = uiState.wishlistCount,
            searchExpanded = searchExpanded,
            searchQuery = uiState.searchQuery,
            isSearching = uiState.isSearching,
            onToggleSearch = {
                searchExpanded = !searchExpanded
                if (!searchExpanded) viewModel.onSearchQueryChange("")
            },
            onQueryChange = viewModel::onSearchQueryChange,
            onOpenNextReads = onOpenNextReads,
            onOpenSources = onOpenSources,
        )

        HorizontalDivider(
            thickness = 0.75.dp,
            color = colors.border.copy(alpha = 0.7f),
        )

        if (showGuidedChooser) {
            DiscoverGuidedChooser(
                onTrackBook = {
                    skippedOnboarding = true
                    searchExpanded = true
                },
                onConnectSource = onOpenSources,
                onBrowseImport = { onOpenSmartBrowser(null) },
                onSkipToCatalog = { skippedOnboarding = true },
            )
        } else {
            DiscoverContentList(
                uiState = uiState,
                findExistingWork = viewModel::findExistingWork,
                onSelectFilter = viewModel::onSelectFilter,
                onOpenSmartBrowser = onOpenSmartBrowser,
                onOpenSources = onOpenSources,
                onSelectCatalogItem = viewModel::onSelectCatalogItem,
                onOpenWork = onOpenWork,
                onAddToWishlist = { item -> viewModel.addToWishlist(item) },
            )
        }
    }

    uiState.selectedCatalogItem?.let { item ->
        val existingWork = viewModel.findExistingWork(item)
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { viewModel.onSelectCatalogItem(null) },
            sheetState = sheetState,
            containerColor = colors.surface,
            contentColor = colors.onSurface,
        ) {
            CatalogItemDetailSheet(
                item = item,
                existingWork = existingWork,
                onAddToWishlist = { viewModel.addToWishlist(item, dismissSheet = true) },
                onOpenWork = { workId ->
                    viewModel.onSelectCatalogItem(null)
                    onOpenWork(workId)
                },
                onFindInBrowser = {
                    viewModel.onSelectCatalogItem(null)
                    onOpenSmartBrowser(buildSmartBrowserSearchUrl(item.title, item.authors.firstOrNull()))
                },
            )
        }
    }
}

@Composable
private fun DiscoverContentList(
    uiState: DiscoverUiState,
    findExistingWork: (CatalogSearchItem) -> Work?,
    onSelectFilter: (String) -> Unit,
    onOpenSmartBrowser: (String?) -> Unit,
    onOpenSources: () -> Unit,
    onSelectCatalogItem: (CatalogSearchItem) -> Unit,
    onOpenWork: (String) -> Unit,
    onAddToWishlist: (CatalogSearchItem) -> Unit,
) {
    val showHero = uiState.selectedFilter == "Smart Browser"
    val showSources = uiState.selectedFilter != "Smart Browser" && uiState.filteredSources.isNotEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 14.dp,
            bottom = 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "filter_chips") {
            CapsaFilterChipRow(
                options = DiscoverFilterOptions,
                selected = uiState.selectedFilter,
                onSelect = onSelectFilter,
            )
        }

        if (showHero) {
            item(key = "smart_browser_hero") {
                SmartBrowserHeroCard(
                    onOpen = { onOpenSmartBrowser(null) },
                    onOpenPreset = onOpenSmartBrowser,
                    showPresets = uiState.selectedFilter == "Smart Browser",
                )
            }
        }

        if (showSources) {
            item(key = "your_sources") {
                YourSourcesSection(
                    sources = uiState.filteredSources,
                    onOpenSources = onOpenSources,
                    onOpenSmartBrowser = onOpenSmartBrowser,
                )
            }
        }

        item(key = "catalog_header") {
            CatalogSectionHeader(
                isSearchActive = uiState.searchQuery.isNotBlank(),
                resultCount = uiState.catalogItems.size,
                statusNote = uiState.statusNote,
            )
        }

        if (uiState.catalogItems.isEmpty() && !uiState.isSearching) {
            item(key = "catalog_empty") {
                EmptyCatalogCard(
                    isSearchActive = uiState.searchQuery.isNotBlank(),
                    onSearchInBrowser = {
                        onOpenSmartBrowser(buildSmartBrowserSearchUrl(uiState.searchQuery))
                    },
                )
            }
        } else {
            items(
                items = uiState.catalogRows,
                key = { row -> row.joinToString("|") { "${it.provider}:${it.externalId}" } },
            ) { rowItems ->
                CatalogGridRow(
                    rowItems = rowItems,
                    findExistingWork = findExistingWork,
                    onSelectCatalogItem = onSelectCatalogItem,
                    onOpenWork = onOpenWork,
                    onAddToWishlist = onAddToWishlist,
                )
            }
        }
    }
}
