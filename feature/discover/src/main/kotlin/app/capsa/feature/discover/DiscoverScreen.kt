package app.capsa.feature.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.MediaType
import app.capsa.core.model.OpdsServer
import app.capsa.core.model.Work
import app.capsa.feature.discover.components.CatalogGridRow
import app.capsa.feature.discover.components.CatalogSectionHeader
import app.capsa.feature.discover.components.DiscoverHeader
import app.capsa.feature.discover.components.EmptyCatalogCard
import app.capsa.feature.discover.components.SourceConnections
import app.capsa.feature.discover.components.SourceTypeRow
import app.capsa.feature.discover.opds.OpdsViewModel
import app.capsa.feature.discover.opds.libraryMatches
import app.capsa.feature.discover.sheets.CatalogItemDetailSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    repository: CapsaRepository,
    onOpenSmartBrowser: (query: String?, mediaType: MediaType) -> Unit,
    onOpenSearchSites: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenCapsaServer: () -> Unit,
    onOpenNextReads: () -> Unit,
    onOpenWork: (String) -> Unit,
) {
    val viewModel: DiscoverViewModel = viewModel(factory = DiscoverViewModel.factory(repository))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val libraryViewModel: OpdsViewModel = viewModel(factory = OpdsViewModel.factory(repository))
    val context = LocalContext.current
    val colors = LocalCapsaColors.current
    val focusManager = LocalFocusManager.current
    val isSearchActive = uiState.searchQuery.isNotBlank()

    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    // Project Gutenberg only has books; the reader's own servers may hold comics too.
    val libraries = libraryState.servers.filter { uiState.showComics == false || it != OpdsServer.GUTENBERG }

    val searchLibraries = {
        focusManager.clearFocus()
        libraryViewModel.searchLibraries(uiState.searchQuery, libraries)
    }

    BackHandler(enabled = isSearchActive) {
        focusManager.clearFocus()
        viewModel.onSearchQueryChange("")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        DiscoverHeader(
            wishlistCount = uiState.wishlistCount,
            showComics = uiState.showComics,
            searchQuery = uiState.searchQuery,
            isSearching = uiState.isSearching,
            onSelectMedium = { comics ->
                libraryViewModel.clearLibrarySearch()
                viewModel.onSelectMedium(comics)
            },
            onQueryChange = viewModel::onSearchQueryChange,
            onSearch = searchLibraries,
            onOpenNextReads = onOpenNextReads,
        )

        HorizontalDivider(
            thickness = 0.75.dp,
            color = colors.border.copy(alpha = 0.7f),
        )

        if (isSearchActive) {
            DiscoverResults(
                uiState = uiState,
                libraryItems = {
                    if (libraries.isNotEmpty()) {
                        libraryMatches(
                            query = uiState.searchQuery,
                            uiState = libraryState.copy(servers = libraries),
                            onSearch = searchLibraries,
                            onDownload = { match -> libraryViewModel.download(context, match.server, match.entry) },
                            onDismissReport = libraryViewModel::dismissReport,
                        )
                    }
                },
                findExistingWork = viewModel::findExistingWork,
                onOpenSmartBrowser = onOpenSmartBrowser,
                onSelectCatalogItem = { item ->
                    // Otherwise closing the sheet hands focus back to the search field and reopens the keyboard.
                    focusManager.clearFocus()
                    viewModel.onSelectCatalogItem(item)
                },
                onOpenWork = onOpenWork,
                onAddToWishlist = { item -> viewModel.addToWishlist(item) },
            )
        }
        val showComics = uiState.showComics
        if (!isSearchActive && showComics != null) {
            DiscoverSources(
                showComics = showComics,
                repository = repository,
                onOpenSearchSites = onOpenSearchSites,
                onOpenServers = onOpenServers,
                onOpenCapsaServer = onOpenCapsaServer,
                onBrowseWeb = { onOpenSmartBrowser(null, mediumFor(showComics)) },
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
                isLoadingSummary = uiState.isLoadingSummary,
                existingWork = existingWork,
                onAddToWishlist = { viewModel.addToWishlist(item, dismissSheet = true) },
                onOpenWork = { workId ->
                    viewModel.onSelectCatalogItem(null)
                    onOpenWork(workId)
                },
                onFindInBrowser = {
                    viewModel.onSelectCatalogItem(null)
                    onOpenSmartBrowser(
                        buildBrowserQuery(item.title, item.authors.firstOrNull(), item.mediaType),
                        item.mediaType,
                    )
                },
            )
        }
    }
}

@Composable
private fun DiscoverSources(
    showComics: Boolean,
    repository: CapsaRepository,
    onOpenSearchSites: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenCapsaServer: () -> Unit,
    onBrowseWeb: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showComics) {
            SourceTypeRow(
                icon = Icons.Rounded.TravelExplore,
                title = "The web",
                subtitle = "Open a chapter on any site and read it here",
                onClick = onBrowseWeb,
            )
        }
        SourceConnections(
            showComics = showComics,
            viewModel = viewModel(factory = SourcesPluginsViewModel.factory(repository)),
            onOpenSearchSites = onOpenSearchSites,
            onOpenServers = onOpenServers,
            onOpenCapsaServer = onOpenCapsaServer,
        )
        if (!showComics) {
            SourceTypeRow(
                icon = Icons.Rounded.TravelExplore,
                title = "The web",
                subtitle = "Downloads go straight to your library",
                onClick = onBrowseWeb,
            )
        }
    }
}

@Composable
private fun DiscoverResults(
    uiState: DiscoverUiState,
    libraryItems: LazyListScope.() -> Unit,
    findExistingWork: (CatalogSearchItem) -> Work?,
    onOpenSmartBrowser: (query: String?, mediaType: MediaType) -> Unit,
    onSelectCatalogItem: (CatalogSearchItem) -> Unit,
    onOpenWork: (String) -> Unit,
    onAddToWishlist: (CatalogSearchItem) -> Unit,
) {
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
        libraryItems()

        item(key = "catalog_header") {
            CatalogSectionHeader(
                resultCount = uiState.catalogItems.size,
                statusNote = uiState.statusNote,
            )
        }

        if (uiState.catalogItems.isEmpty() && !uiState.isSearching) {
            item(key = "catalog_empty") {
                EmptyCatalogCard(
                    findLabel = mediumFor(uiState.showComics).findLabel,
                    onSearchInBrowser = {
                        onOpenSmartBrowser(uiState.searchQuery, mediumFor(uiState.showComics))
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

private fun mediumFor(showComics: Boolean?): MediaType = if (showComics == true) MediaType.MANGA else MediaType.BOOK
