package app.capsa.feature.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.CapsaFilterChipRow
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.Work
import app.capsa.feature.library.components.CollectionBrowserHeader
import app.capsa.feature.library.components.CollectionFolderCard
import app.capsa.feature.library.components.ContinueReadingHeroCard
import app.capsa.feature.library.components.LibraryCollectionsStrip
import app.capsa.feature.library.components.LibraryCoverGridCard
import app.capsa.feature.library.components.LibraryEmptyStateCard
import app.capsa.feature.library.components.LibraryStickyHeader
import app.capsa.feature.library.dialogs.AddWorksToCollectionDialog
import app.capsa.feature.library.dialogs.CreateOrEditCollectionDialog

private val LibraryFilterOptions = listOf("All", "Collections", "Books", "Manga", "Webtoons", "Tracked")

private val SupportedImportMimeTypes = arrayOf(
    "application/epub+zip",
    "application/pdf",
    "application/zip",
    "application/x-cbz",
    "application/vnd.comicbook+zip",
    "application/octet-stream",
    "*/*",
)

@Composable
fun LibraryScreen(
    repository: CapsaRepository,
    onOpenWork: (String) -> Unit,
    onOpenReader: (Work) -> Unit,
    onOpenNextReads: () -> Unit,
    onOpenSecurityGate: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val context = LocalContext.current
    val viewModel: LibraryViewModel = viewModel(
        factory = LibraryViewModel.factory(repository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var importMenuExpanded by remember { mutableStateOf(false) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var editingCollection by remember { mutableStateOf<ReadingCollection?>(null) }
    var createParentId by remember { mutableStateOf<String?>(null) }
    var showAddWorksDialog by remember { mutableStateOf(false) }

    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importSingleFile(context, uri)
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) viewModel.importSafFolder(context, treeUri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        LibraryStickyHeader(
            searchExpanded = uiState.searchExpanded,
            searchQuery = uiState.searchQuery,
            wishlistCount = uiState.wishlistCount,
            importMenuExpanded = importMenuExpanded,
            onToggleSearch = viewModel::toggleSearch,
            onSearchQueryChange = viewModel::updateSearchQuery,
            onOpenNextReads = onOpenNextReads,
            onImportMenuExpandChange = { importMenuExpanded = it },
            onImportSingleFile = {
                importMenuExpanded = false
                singleFileLauncher.launch(SupportedImportMimeTypes)
            },
            onWatchSafFolder = {
                importMenuExpanded = false
                folderLauncher.launch(null)
            },
            onCreateCollection = {
                importMenuExpanded = false
                editingCollection = null
                createParentId = uiState.activeCollectionId
                showCreateCollectionDialog = true
            },
            onOpenSecurityGate = {
                importMenuExpanded = false
                onOpenSecurityGate()
            },
        )

        Box(modifier = Modifier.weight(1f)) {
            LibraryContentGrid(
                uiState = uiState,
                onSelectFilter = viewModel::selectFilter,
                onResetFilter = viewModel::resetFilters,
                onOpenCollection = viewModel::openCollection,
                onCreateCollection = { parentId ->
                    editingCollection = null
                    createParentId = parentId
                    showCreateCollectionDialog = true
                },
                onEditActiveCollection = {
                    val active = uiState.activeCollection ?: return@LibraryContentGrid
                    editingCollection = active
                    createParentId = active.parentCollectionId
                    showCreateCollectionDialog = true
                },
                onDeleteActiveCollection = {
                    uiState.activeCollection?.let(viewModel::deleteCollection)
                },
                onAddWorksToActiveCollection = { showAddWorksDialog = true },
                onOpenWork = onOpenWork,
                onOpenReader = onOpenReader,
                onImportFile = { singleFileLauncher.launch(SupportedImportMimeTypes) },
                onImportFolder = { folderLauncher.launch(null) },
            )

            LibrarySecurityOverlay(
                report = uiState.activeSecurityReport,
                lastImportedWorkId = uiState.lastImportedWorkId,
                onDismiss = viewModel::dismissSecurityReport,
                onOpenWork = { importedId ->
                    viewModel.dismissSecurityReport()
                    onOpenWork(importedId)
                },
                onOpenSecurityGate = {
                    viewModel.dismissSecurityReport()
                    onOpenSecurityGate()
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }

    if (showCreateCollectionDialog) {
        val parentOptions = remember(uiState.allShelfCollections, editingCollection?.id) {
            flattenCollectionHierarchy(
                collections = uiState.allShelfCollections,
                excludeSubtreeOfId = editingCollection?.id,
            )
        }
        CreateOrEditCollectionDialog(
            editingCollection = editingCollection,
            initialParentId = createParentId,
            parentOptions = parentOptions,
            onSave = { name, description, parentId ->
                viewModel.saveCollection(editingCollection, name, description, parentId)
                showCreateCollectionDialog = false
                editingCollection = null
            },
            onDismiss = {
                showCreateCollectionDialog = false
                editingCollection = null
            },
        )
    }

    val activeCol = uiState.activeCollection
    if (showAddWorksDialog && activeCol != null) {
        AddWorksToCollectionDialog(
            collectionName = activeCol.name,
            allLibraryWorks = uiState.allLibraryWorks,
            memberWorkIds = uiState.activeCollectionWorkIds,
            onToggleWork = { workId, include ->
                viewModel.toggleWorkInCollection(activeCol.id, workId, include)
            },
            onDismiss = { showAddWorksDialog = false },
        )
    }
}

@Composable
private fun LibraryContentGrid(
    uiState: LibraryUiState,
    onSelectFilter: (String) -> Unit,
    onResetFilter: () -> Unit,
    onOpenCollection: (String?) -> Unit,
    onCreateCollection: (String?) -> Unit,
    onEditActiveCollection: () -> Unit,
    onDeleteActiveCollection: () -> Unit,
    onAddWorksToActiveCollection: () -> Unit,
    onOpenWork: (String) -> Unit,
    onOpenReader: (Work) -> Unit,
    onImportFile: () -> Unit,
    onImportFolder: () -> Unit,
) {
    val continueWork = uiState.continueWork
    val isCollectionsMode = uiState.selectedFilter == "Collections"
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 112.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (continueWork != null && uiState.searchQuery.isBlank() && !isCollectionsMode) {
            item(
                key = "continue_reading_hero",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                ContinueReadingHeroCard(
                    work = continueWork,
                    formatLabel = uiState.continueFormatLabel,
                    onResume = { onOpenReader(continueWork) },
                    onOpenDetails = { onOpenWork(continueWork.id) },
                )
            }
        }

        item(
            key = "filter_chips",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            CapsaFilterChipRow(
                options = LibraryFilterOptions,
                selected = uiState.selectedFilter,
                onSelect = onSelectFilter,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (isCollectionsMode) {
            item(
                key = "collection_browser_header",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                CollectionBrowserHeader(
                    breadcrumbs = uiState.collectionBreadcrumbs,
                    activeCollection = uiState.activeCollection,
                    onNavigateToCollection = onOpenCollection,
                    onCreateSubCollection = { onCreateCollection(uiState.activeCollectionId) },
                    onManageBooksInCollection = onAddWorksToActiveCollection,
                    onEditCollection = onEditActiveCollection,
                    onDeleteCollection = onDeleteActiveCollection,
                )
            }

            if (uiState.activeChildCollections.isNotEmpty()) {
                items(
                    items = uiState.activeChildCollections,
                    key = { "col_${it.collection.id}" },
                ) { summary ->
                    CollectionFolderCard(
                        summary = summary,
                        onClick = { onOpenCollection(summary.collection.id) },
                    )
                }
            }

            if (uiState.activeCollectionWorks.isNotEmpty()) {
                items(
                    items = uiState.activeCollectionWorks,
                    key = { "col_work_${it.id}" },
                ) { work ->
                    LibraryCoverGridCard(
                        work = work,
                        onClick = { onOpenWork(work.id) },
                    )
                }
            }

            if (uiState.activeChildCollections.isEmpty() && uiState.activeCollectionWorks.isEmpty()) {
                item(
                    key = "collections_empty_hint",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    EmptyCollectionGridHint(
                        inSubCollection = uiState.activeCollection != null,
                    )
                }
            }
        } else {
            if (uiState.selectedFilter == "All" &&
                uiState.searchQuery.isBlank() &&
                uiState.rootCollections.isNotEmpty()
            ) {
                item(
                    key = "home_collections_strip",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    LibraryCollectionsStrip(
                        rootCollections = uiState.rootCollections,
                        onOpenCollection = { id -> onOpenCollection(id) },
                        onCreateCollection = { onCreateCollection(null) },
                    )
                }
            }

            if (uiState.filteredWorks.isEmpty()) {
                item(
                    key = "empty_state",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    LibraryEmptyStateCard(
                        hasSearchQuery = uiState.searchQuery.isNotBlank(),
                        selectedFilter = uiState.selectedFilter,
                        onResetFilter = onResetFilter,
                        onImportFile = onImportFile,
                        onImportFolder = onImportFolder,
                    )
                }
            } else {
                items(
                    items = uiState.filteredWorks,
                    key = { it.id },
                ) { work ->
                    LibraryCoverGridCard(
                        work = work,
                        onClick = { onOpenWork(work.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyCollectionGridHint(
    inSubCollection: Boolean,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = if (inSubCollection) "This collection is empty" else "No collections yet",
            color = colors.onSurface,
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = if (inSubCollection) {
                "Tap Add Books or Sub-collection above to organize works inside this group."
            } else {
                "Tap New Collection above to group sagas or genres (e.g. Sci-Fi › Red Rising)."
            },
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun LibrarySecurityOverlay(
    report: SecurityReport?,
    lastImportedWorkId: String?,
    onDismiss: () -> Unit,
    onOpenWork: (String) -> Unit,
    onOpenSecurityGate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    androidx.compose.animation.AnimatedVisibility(
        visible = report != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier,
    ) {
        if (report != null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SecurityGateBannerCard(
                    report = report,
                    onDismiss = onDismiss,
                    onOpenWork = lastImportedWorkId?.let { importedId ->
                        { onOpenWork(importedId) }
                    },
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.surfaceHigh)
                        .border(0.75.dp, colors.borderStrong, RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenSecurityGate)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "View Security Gate",
                        color = colors.onSurface,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }
}
