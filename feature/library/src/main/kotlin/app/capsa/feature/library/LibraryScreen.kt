package app.capsa.feature.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import app.capsa.feature.library.components.DraggableShelfCardSlot
import app.capsa.feature.library.components.LibraryCoverGridCard
import app.capsa.feature.library.components.LibraryDragDropState
import app.capsa.feature.library.components.LibraryDragFloatingPreview
import app.capsa.feature.library.components.LibraryDragResult
import app.capsa.feature.library.components.LibraryDragTopDock
import app.capsa.feature.library.components.LibraryDropTarget
import app.capsa.feature.library.components.LibraryEmptyStateCard
import app.capsa.feature.library.components.LibraryStickyHeader
import app.capsa.feature.library.components.libraryDragAndDropGesture
import app.capsa.feature.library.components.rememberLibraryDragDropState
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

private data class PendingDragCollection(
    val workIds: List<String> = emptyList(),
    val childCollectionIds: List<String> = emptyList(),
    val subtitle: String,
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
    var pendingDragCollection by remember { mutableStateOf<PendingDragCollection?>(null) }
    var showAddWorksDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.activeCollectionId != null) {
        viewModel.navigateUpCollection()
    }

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
                pendingDragCollection = null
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
                    pendingDragCollection = null
                    createParentId = parentId
                    showCreateCollectionDialog = true
                },
                onEditActiveCollection = {
                    val active = uiState.activeCollection ?: return@LibraryContentGrid
                    editingCollection = active
                    pendingDragCollection = null
                    createParentId = active.parentCollectionId
                    showCreateCollectionDialog = true
                },
                onDeleteActiveCollection = {
                    uiState.activeCollection?.let(viewModel::deleteCollection)
                },
                onAddWorksToActiveCollection = { showAddWorksDialog = true },
                onCommitDrop = { result ->
                    handleLibraryDrop(
                        result = result,
                        activeCollectionId = uiState.activeCollectionId,
                        viewModel = viewModel,
                        onRequestNewCollection = { pending, parentId ->
                            editingCollection = null
                            pendingDragCollection = pending
                            createParentId = parentId
                            showCreateCollectionDialog = true
                        },
                    )
                },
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
        val excludeId = editingCollection?.id
            ?: pendingDragCollection?.childCollectionIds?.firstOrNull()
        val parentOptions = remember(uiState.allShelfCollections, excludeId) {
            flattenCollectionHierarchy(
                collections = uiState.allShelfCollections,
                excludeSubtreeOfId = excludeId,
            )
        }
        val pending = pendingDragCollection
        CreateOrEditCollectionDialog(
            editingCollection = editingCollection,
            initialParentId = createParentId,
            parentOptions = parentOptions,
            subtitle = pending?.subtitle,
            onSave = { name, description, parentId ->
                if (pending != null) {
                    viewModel.createCollectionFromDrag(
                        name = name,
                        description = description,
                        parentId = parentId,
                        workIds = pending.workIds,
                        childCollectionIds = pending.childCollectionIds,
                    )
                } else {
                    viewModel.saveCollection(editingCollection, name, description, parentId)
                }
                showCreateCollectionDialog = false
                editingCollection = null
                pendingDragCollection = null
            },
            onDismiss = {
                showCreateCollectionDialog = false
                editingCollection = null
                pendingDragCollection = null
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

private fun handleLibraryDrop(
    result: LibraryDragResult,
    activeCollectionId: String?,
    viewModel: LibraryViewModel,
    onRequestNewCollection: (PendingDragCollection, String?) -> Unit,
) {
    val dragged = result.draggedItem
    when (val target = result.dropTarget) {
        is LibraryDropTarget.IntoCollection -> when (dragged) {
            is LibraryShelfItem.WorkTile -> viewModel.dropWorkIntoCollection(
                workId = dragged.work.id,
                targetCollectionId = target.summary.collection.id,
            )
            is LibraryShelfItem.CollectionTile -> viewModel.nestCollectionInto(
                sourceCollectionId = dragged.summary.collection.id,
                targetCollectionId = target.summary.collection.id,
            )
        }
        is LibraryDropTarget.GroupBooks -> {
            if (dragged is LibraryShelfItem.WorkTile && dragged.work.id != target.targetWork.id) {
                onRequestNewCollection(
                    PendingDragCollection(
                        workIds = listOf(target.targetWork.id, dragged.work.id),
                        subtitle = "Grouping \"${target.targetWork.title}\" & \"${dragged.work.title}\"",
                    ),
                    activeCollectionId,
                )
            }
        }
        LibraryDropTarget.NewCollectionDock -> when (dragged) {
            is LibraryShelfItem.WorkTile -> onRequestNewCollection(
                PendingDragCollection(
                    workIds = listOf(dragged.work.id),
                    subtitle = "Will include \"${dragged.work.title}\"",
                ),
                activeCollectionId,
            )
            is LibraryShelfItem.CollectionTile -> onRequestNewCollection(
                PendingDragCollection(
                    childCollectionIds = listOf(dragged.summary.collection.id),
                    subtitle = "Will nest \"${dragged.summary.collection.name}\" inside",
                ),
                activeCollectionId,
            )
        }
        is LibraryDropTarget.MoveOutDock -> viewModel.moveItemOutOfActiveCollection(dragged)
        null -> result.reorderedItems?.let(viewModel::commitShelfOrder)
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
    onCommitDrop: (LibraryDragResult) -> Unit,
    onOpenWork: (String) -> Unit,
    onOpenReader: (Work) -> Unit,
    onImportFile: () -> Unit,
    onImportFolder: () -> Unit,
) {
    val gridState = rememberLazyGridState()
    val dragState = rememberLibraryDragDropState()
    val haptics = LocalHapticFeedback.current
    val moveOutLabel = if (uiState.activeCollection != null) {
        uiState.activeParentCollectionName ?: "Library"
    } else {
        null
    }
    val currentDraggableItems = when {
        uiState.activeCollectionId != null -> uiState.activeCollectionItems
        uiState.selectedFilter == "Collections" ->
            uiState.rootCollections.map { LibraryShelfItem.CollectionTile(it) }
        uiState.selectedFilter == "All" && uiState.searchQuery.isBlank() -> uiState.homeShelfItems
        else -> emptyList()
    }
    val displayedDraggableItems = dragState.previewItems ?: currentDraggableItems

    LaunchedEffect(currentDraggableItems) {
        dragState.clearPendingPreviewIfNotDragging()
    }

    LibraryDragAutoScrollEffect(
        dragState = dragState,
        gridState = gridState,
        allCollections = uiState.allShelfCollections,
        moveOutLabel = moveOutLabel,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                dragState.containerTopLeft = coords.positionInRoot()
                dragState.containerSize = coords.size
            }
            .libraryDragAndDropGesture(
                enabled = uiState.isDragOrganizeEnabled,
                visibleItems = currentDraggableItems,
                dragState = dragState,
                allCollections = uiState.allShelfCollections,
                moveOutLabel = moveOutLabel,
                haptics = haptics,
                onCommitDrop = onCommitDrop,
            ),
    ) {
        LazyVerticalGrid(
            state = gridState,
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
            val continueWork = uiState.continueWork
            if (continueWork != null && uiState.searchQuery.isBlank() && !uiState.isInCollectionView) {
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

            if (uiState.isInCollectionView) {
                libraryCollectionSection(
                    uiState = uiState,
                    displayedItems = displayedDraggableItems,
                    dragState = dragState,
                    onOpenCollection = onOpenCollection,
                    onCreateCollection = onCreateCollection,
                    onEditActiveCollection = onEditActiveCollection,
                    onDeleteActiveCollection = onDeleteActiveCollection,
                    onAddWorksToActiveCollection = onAddWorksToActiveCollection,
                    onOpenWork = onOpenWork,
                )
            } else {
                libraryShelfOrFilteredSection(
                    uiState = uiState,
                    displayedHomeItems = displayedDraggableItems,
                    dragState = dragState,
                    onResetFilter = onResetFilter,
                    onOpenCollection = { onOpenCollection(it) },
                    onOpenWork = onOpenWork,
                    onImportFile = onImportFile,
                    onImportFolder = onImportFolder,
                )
            }
        }

        LibraryDragTopDock(
            dragState = dragState,
            moveOutLabel = moveOutLabel,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        )

        LibraryDragFloatingPreview(dragState = dragState)
    }
}

@Composable
private fun LibraryDragAutoScrollEffect(
    dragState: LibraryDragDropState,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    allCollections: List<ReadingCollection>,
    moveOutLabel: String?,
) {
    val density = LocalDensity.current
    LaunchedEffect(dragState.isDragging) {
        if (!dragState.isDragging) return@LaunchedEffect
        val topScrollBand = with(density) { 128.dp.toPx() }
        val dockHeight = with(density) { 64.dp.toPx() }
        val bottomScrollBand = with(density) { 96.dp.toPx() }
        val scrollStep = with(density) { 11.dp.toPx() }
        while (dragState.isDragging) {
            withFrameNanos { _ -> }
            dragState.tickHoverDwell(
                allCollections = allCollections,
                moveOutLabel = moveOutLabel,
            )
            val pointerY = dragState.pointerInContainer.y
            val containerH = dragState.containerSize.height.toFloat()
            if (containerH > 0f) {
                if (pointerY in dockHeight..topScrollBand) {
                    gridState.scrollBy(-scrollStep)
                } else if (pointerY > containerH - bottomScrollBand) {
                    gridState.scrollBy(scrollStep)
                }
            }
        }
    }
}

private fun LazyGridScope.libraryCollectionSection(
    uiState: LibraryUiState,
    displayedItems: List<LibraryShelfItem>,
    dragState: LibraryDragDropState,
    onOpenCollection: (String?) -> Unit,
    onCreateCollection: (String?) -> Unit,
    onEditActiveCollection: () -> Unit,
    onDeleteActiveCollection: () -> Unit,
    onAddWorksToActiveCollection: () -> Unit,
    onOpenWork: (String) -> Unit,
) {
    item(
        key = "collection_browser_header",
        span = { GridItemSpan(maxLineSpan) },
    ) {
        CollectionBrowserHeader(
            breadcrumbs = uiState.collectionBreadcrumbs,
            activeCollection = uiState.activeCollection,
            rootLabel = if (uiState.selectedFilter == "Collections") "Collections" else "Library",
            onNavigateToCollection = onOpenCollection,
            onCreateSubCollection = { onCreateCollection(uiState.activeCollectionId) },
            onManageBooksInCollection = onAddWorksToActiveCollection,
            onEditCollection = onEditActiveCollection,
            onDeleteCollection = onDeleteActiveCollection,
        )
    }
    if (displayedItems.isEmpty()) {
        item(
            key = "collections_empty_hint",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            EmptyCollectionGridHint(inSubCollection = uiState.activeCollection != null)
        }
    } else {
        draggableShelfItems(
            items = displayedItems,
            dragState = dragState,
            onOpenCollection = { onOpenCollection(it) },
            onOpenWork = onOpenWork,
        )
    }
}

private fun LazyGridScope.libraryShelfOrFilteredSection(
    uiState: LibraryUiState,
    displayedHomeItems: List<LibraryShelfItem>,
    dragState: LibraryDragDropState,
    onResetFilter: () -> Unit,
    onOpenCollection: (String) -> Unit,
    onOpenWork: (String) -> Unit,
    onImportFile: () -> Unit,
    onImportFolder: () -> Unit,
) {
    val isHomeShelf = uiState.selectedFilter == "All" && uiState.searchQuery.isBlank()
    if (isHomeShelf) {
        if (displayedHomeItems.isEmpty()) {
            item(key = "empty_state", span = { GridItemSpan(maxLineSpan) }) {
                LibraryEmptyStateCard(
                    hasSearchQuery = false,
                    selectedFilter = uiState.selectedFilter,
                    onResetFilter = onResetFilter,
                    onImportFile = onImportFile,
                    onImportFolder = onImportFolder,
                )
            }
        } else {
            draggableShelfItems(
                items = displayedHomeItems,
                dragState = dragState,
                onOpenCollection = onOpenCollection,
                onOpenWork = onOpenWork,
            )
        }
        return
    }
    if (uiState.filteredWorks.isEmpty()) {
        item(key = "empty_state", span = { GridItemSpan(maxLineSpan) }) {
            LibraryEmptyStateCard(
                hasSearchQuery = uiState.searchQuery.isNotBlank(),
                selectedFilter = uiState.selectedFilter,
                onResetFilter = onResetFilter,
                onImportFile = onImportFile,
                onImportFolder = onImportFolder,
            )
        }
    } else {
        items(items = uiState.filteredWorks, key = { it.id }) { work ->
            LibraryCoverGridCard(work = work, onClick = { onOpenWork(work.id) })
        }
    }
}

private fun LazyGridScope.draggableShelfItems(
    items: List<LibraryShelfItem>,
    dragState: LibraryDragDropState,
    onOpenCollection: (String) -> Unit,
    onOpenWork: (String) -> Unit,
) {
    items(
        items = items,
        key = { it.gridKey },
    ) { shelfItem ->
        DraggableShelfCardSlot(
            item = shelfItem,
            dragState = dragState,
            modifier = Modifier.animateItem(),
        ) {
            when (shelfItem) {
                is LibraryShelfItem.CollectionTile -> CollectionFolderCard(
                    summary = shelfItem.summary,
                    onClick = {
                        if (!dragState.isDragging) onOpenCollection(shelfItem.summary.collection.id)
                    },
                )
                is LibraryShelfItem.WorkTile -> LibraryCoverGridCard(
                    work = shelfItem.work,
                    onClick = {
                        if (!dragState.isDragging) onOpenWork(shelfItem.work.id)
                    },
                )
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
                "Tap Add Books above, or hold and drag books into this collection from Library."
            } else {
                "Hold and drag one book onto another on Library Home, or tap New Collection above."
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
