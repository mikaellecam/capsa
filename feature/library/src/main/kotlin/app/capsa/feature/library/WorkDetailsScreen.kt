package app.capsa.feature.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.LocalCoverTransitionHolder
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SourceType
import app.capsa.core.model.Work
import app.capsa.feature.library.components.ChapterListRow
import app.capsa.feature.library.components.ChapterPartRow
import app.capsa.feature.library.components.KeepFileButton
import app.capsa.feature.library.components.KeepOnDevice
import app.capsa.feature.library.components.KeepOnDeviceRow
import app.capsa.feature.library.components.WorkChaptersEmptyCard
import app.capsa.feature.library.components.WorkChaptersHeader
import app.capsa.feature.library.components.WorkDetailsActionsSection
import app.capsa.feature.library.components.WorkDetailsHeroSection
import app.capsa.feature.library.components.WorkDetailsSecurityOverlay
import app.capsa.feature.library.components.WorkDetailsTopBar
import app.capsa.feature.library.components.WorkSynopsisAndTagsSection
import app.capsa.feature.library.dialogs.CompleteWorkPromptDialog
import app.capsa.feature.library.dialogs.ConfirmDeleteWorkDialog
import app.capsa.feature.library.dialogs.CoverZoomOverlay
import app.capsa.feature.library.dialogs.CreateOrEditCollectionDialog
import app.capsa.feature.library.dialogs.EditProgressDialog
import app.capsa.feature.library.dialogs.ManageWorkCollectionsDialog
import app.capsa.feature.library.dialogs.PersonalRatingDialog
import app.capsa.feature.library.dialogs.ReadingStatusPickerDialog
import app.capsa.feature.library.dialogs.SourceSecurityDialog
import app.capsa.source.local.ImportableMimeTypes
import kotlin.math.roundToInt

@Composable
fun WorkDetailsScreen(
    workId: String,
    repository: CapsaRepository,
    onBack: () -> Unit,
    onOpenReader: (Work, Int) -> Unit,
    onOpenWebsite: (Work) -> Unit,
    keepOnDevice: KeepOnDevice,
) {
    val colors = LocalCapsaColors.current
    val context = LocalContext.current
    val viewModel: WorkDetailsViewModel = viewModel(
        key = "work_details_$workId",
        factory = WorkDetailsViewModel.factory(workId = workId, repository = repository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isDeleted by viewModel.isDeleted.collectAsStateWithLifecycle()
    LaunchedEffect(isDeleted) {
        if (isDeleted) onBack()
    }

    var synopsisExpanded by rememberSaveable(workId) { mutableStateOf(false) }
    var showStatusDialog by remember { mutableStateOf(false) }
    var showCompletePromptDialog by remember { mutableStateOf(false) }
    var showProgressDialog by remember { mutableStateOf(false) }
    var showRatingDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCollectionsDialog by remember { mutableStateOf(false) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }
    var showCoverZoomOverlay by remember { mutableStateOf(false) }
    val boundsHolder = remember { CoverBoundsHolder() }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.linkLocalFile(context, uri)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords -> boundsHolder.rootTopLeft = coords.positionInRoot() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
        ) {
            WorkDetailsTopBar(
                work = uiState.work,
                sources = uiState.sources,
                collectionPaths = uiState.collectionPaths,
                onBack = onBack,
                onToggleNextReads = viewModel::toggleNextReads,
                onManageCollections = { showCollectionsDialog = true },
                onImportFile = { filePickerLauncher.launch(ImportableMimeTypes) },
                onInspectSecurity = { showSecurityDialog = true },
                onOpenWebsite = { uiState.work?.let(onOpenWebsite) },
                onDeleteWork = { showDeleteDialog = true },
            )

            val previewWork = LocalCoverTransitionHolder.current.previewWork?.takeIf { it.id == workId }
            val currentWork = uiState.work ?: previewWork
            if (currentWork == null) {
                WorkDetailsLoadingState()
            } else {
                Box(modifier = Modifier.weight(1f)) {
                    WorkDetailsBody(
                        work = currentWork,
                        uiState = uiState,
                        isLoaded = uiState.work != null,
                        synopsisExpanded = synopsisExpanded,
                        hideCoverForZoom = showCoverZoomOverlay,
                        onCoverBoundsChanged = { boundsHolder.heroCoverBoundsInRoot = it },
                        onToggleSynopsis = { synopsisExpanded = !synopsisExpanded },
                        onOpenCoverZoom = { showCoverZoomOverlay = true },
                        onOpenStatusPicker = { showStatusDialog = true },
                        onOpenRatingDialog = { showRatingDialog = true },
                        onOpenProgressDialog = { showProgressDialog = true },
                        onImportFile = { filePickerLauncher.launch(ImportableMimeTypes) },
                        onOpenReader = onOpenReader,
                        keepOnDevice = keepOnDevice,
                    )

                    WorkDetailsSecurityOverlay(
                        report = uiState.linkSecurityReport,
                        onDismiss = viewModel::dismissSecurityReport,
                        onOpenReader = {
                            viewModel.dismissSecurityReport()
                            onOpenReader(currentWork, RESUME)
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }

                if (showStatusDialog) {
                    ReadingStatusPickerDialog(
                        currentStatus = currentWork.status,
                        onSelect = { newStatus ->
                            showStatusDialog = false
                            val hasIncomplete = currentWork.progressPercent < 0.999f ||
                                uiState.chapters.any { !it.isRead }
                            if (newStatus == ReadingStatus.COMPLETED && hasIncomplete) {
                                showCompletePromptDialog = true
                            } else {
                                viewModel.updateStatus(newStatus)
                            }
                        },
                        onDismiss = { showStatusDialog = false },
                    )
                }

                if (showCompletePromptDialog) {
                    CompleteWorkPromptDialog(
                        workTitle = currentWork.title,
                        currentPercent = (currentWork.progressPercent.coerceIn(0f, 1f) * 100f).roundToInt(),
                        chapterCount = uiState.chapters.size,
                        onSetFullCompletion = {
                            showCompletePromptDialog = false
                            viewModel.updateManualProgress(
                                progressFraction = 1f,
                                syncChapters = true,
                                markCompletedAtFull = true,
                            )
                        },
                        onKeepCurrentProgress = {
                            showCompletePromptDialog = false
                            viewModel.updateStatus(ReadingStatus.COMPLETED)
                        },
                        onDismiss = { showCompletePromptDialog = false },
                    )
                }

                if (showProgressDialog) {
                    EditProgressDialog(
                        workTitle = currentWork.title,
                        initialProgressPercent = currentWork.progressPercent,
                        chapterCount = uiState.chapters.size,
                        onSave = { fraction, syncChapters, markCompletedAtFull ->
                            showProgressDialog = false
                            viewModel.updateManualProgress(
                                progressFraction = fraction,
                                syncChapters = syncChapters,
                                markCompletedAtFull = markCompletedAtFull,
                            )
                        },
                        onDismiss = { showProgressDialog = false },
                    )
                }

                if (showCollectionsDialog) {
                    ManageWorkCollectionsDialog(
                        workTitle = currentWork.title,
                        flattenedCollections = uiState.flattenedCollections,
                        memberCollectionIds = uiState.memberCollectionIds,
                        onToggleMembership = viewModel::toggleCollectionMembership,
                        onCreateNewCollection = {
                            showCollectionsDialog = false
                            showCreateCollectionDialog = true
                        },
                        onDismiss = { showCollectionsDialog = false },
                    )
                }

                if (showCreateCollectionDialog) {
                    CreateOrEditCollectionDialog(
                        editingCollection = null,
                        initialParentId = null,
                        parentOptions = uiState.flattenedCollections,
                        onSave = { name, description, parentId ->
                            showCreateCollectionDialog = false
                            viewModel.createCollectionAndAddWork(name, description, parentId)
                        },
                        onDismiss = { showCreateCollectionDialog = false },
                    )
                }

                if (showRatingDialog) {
                    PersonalRatingDialog(
                        workTitle = currentWork.title,
                        initialRating = currentWork.personalRating,
                        onSave = { newRating ->
                            showRatingDialog = false
                            viewModel.updateRating(newRating)
                        },
                        onDismiss = { showRatingDialog = false },
                    )
                }

                if (showDeleteDialog) {
                    ConfirmDeleteWorkDialog(
                        workTitle = currentWork.title,
                        onConfirm = {
                            showDeleteDialog = false
                            viewModel.deleteWork(context)
                        },
                        onDismiss = { showDeleteDialog = false },
                    )
                }

                if (showSecurityDialog) {
                    SourceSecurityDialog(
                        workTitle = currentWork.title,
                        sources = uiState.sources,
                        latestReport = uiState.linkSecurityReport,
                        onImportFile = {
                            showSecurityDialog = false
                            filePickerLauncher.launch(ImportableMimeTypes)
                        },
                        onSetPrimarySource = viewModel::setPrimarySource,
                        onRemoveSource = { source -> viewModel.removeSource(context, source) },
                        onDismiss = { showSecurityDialog = false },
                    )
                }
            }
        }

        val zoomWork = uiState.work
        if (showCoverZoomOverlay && zoomWork != null) {
            CoverZoomOverlay(
                work = zoomWork,
                sourceBoundsInContainer = boundsHolder.heroCoverBoundsInRoot?.translate(-boundsHolder.rootTopLeft),
                onDismissed = { showCoverZoomOverlay = false },
            )
        }
    }
}

private class CoverBoundsHolder {
    var rootTopLeft: Offset = Offset.Zero
    var heroCoverBoundsInRoot: Rect? = null
}

@Composable
private fun WorkDetailsLoadingState() {
    val colors = LocalCapsaColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = colors.accent,
            strokeWidth = 2.dp,
        )
    }
}

@Composable
private fun WorkDetailsBody(
    work: Work,
    uiState: WorkDetailsUiState,
    isLoaded: Boolean,
    synopsisExpanded: Boolean,
    hideCoverForZoom: Boolean,
    onCoverBoundsChanged: (Rect) -> Unit,
    onToggleSynopsis: () -> Unit,
    onOpenCoverZoom: () -> Unit,
    onOpenStatusPicker: () -> Unit,
    onOpenRatingDialog: () -> Unit,
    onOpenProgressDialog: () -> Unit,
    onImportFile: () -> Unit,
    onOpenReader: (Work, Int) -> Unit,
    keepOnDevice: KeepOnDevice,
) {
    val downloads by keepOnDevice.downloads.collectAsStateWithLifecycle()
    val serverFiles = remember(uiState.sources) { uiState.sources.filter { it.sourceType == SourceType.CAPSA_SERVER } }
    val childrenByParent = remember(uiState.chapters, uiState.chapterParentMap) {
        uiState.chapters.indices
            .filter { idx -> uiState.chapterParentMap[idx] != null }
            .groupBy { idx -> uiState.chapterParentMap[idx]!! }
    }
    val initialExpandedParts = remember(work.id, uiState.chapterParentMap, uiState.resumeChapterIndex) {
        buildSet {
            uiState.chapterParentMap[uiState.resumeChapterIndex]?.let(::add)
            if (childrenByParent.containsKey(uiState.resumeChapterIndex)) {
                add(uiState.resumeChapterIndex)
            }
        }
    }
    var expandedParts by remember(work.id, initialExpandedParts) {
        mutableStateOf(initialExpandedParts)
    }
    val visibleChapterRows = remember(uiState.chapters, uiState.chapterParentMap, expandedParts) {
        buildVisibleWorkChapterRows(
            chaptersCount = uiState.chapters.size,
            parentMap = uiState.chapterParentMap,
            childrenByParent = childrenByParent,
            expandedParts = expandedParts,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 48.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "hero_section") {
            WorkDetailsHeroSection(
                work = work,
                primarySource = uiState.primarySource,
                hideCoverForZoom = hideCoverForZoom,
                showFormatBadge = isLoaded,
                onCoverBoundsChanged = onCoverBoundsChanged,
                onCoverClick = onOpenCoverZoom,
                onOpenStatusPicker = onOpenStatusPicker,
                onOpenRatingDialog = onOpenRatingDialog,
            )
        }

        // Only the hero is known while the rest of the screen's data is still loading.
        if (!isLoaded) return@LazyColumn

        item(key = "actions_section") {
            WorkDetailsActionsSection(
                work = work,
                hasStarted = uiState.hasStarted,
                onPrimaryAction = {
                    if (uiState.sources.isNotEmpty()) {
                        onOpenReader(work, RESUME)
                    } else {
                        onImportFile()
                    }
                },
                onOpenProgressDialog = onOpenProgressDialog,
            )
        }

        if (serverFiles.isNotEmpty()) {
            item(key = "keep_on_device") { KeepOnDeviceRow(serverFiles, downloads, keepOnDevice) }
        }

        if (!work.description.isNullOrBlank() || work.tags.isNotEmpty()) {
            item(key = "synopsis_and_tags") {
                WorkSynopsisAndTagsSection(
                    description = work.description,
                    tags = work.tags,
                    synopsisExpanded = synopsisExpanded,
                    onToggleSynopsis = onToggleSynopsis,
                )
            }
        }

        item(key = "chapters_header") {
            WorkChaptersHeader(
                totalCount = uiState.chapters.size,
                readCount = uiState.readChaptersCount,
            )
        }

        if (uiState.chapters.isEmpty()) {
            item(key = "chapters_empty") {
                WorkChaptersEmptyCard(hasSources = uiState.sources.isNotEmpty())
            }
        } else {
            items(
                items = visibleChapterRows,
                key = { row -> uiState.chapters[row.index].id },
            ) { row ->
                val chapter = uiState.chapters[row.index]
                val childIndices = childrenByParent[row.index].orEmpty()
                if (childIndices.isNotEmpty()) {
                    val isExpanded = row.index in expandedParts
                    val readChildren = childIndices.count { uiState.chapters[it].isRead }
                    val hasInProgressChild = childIndices.any { idx ->
                        val child = uiState.chapters[idx]
                        !child.isRead && child.currentPage > 0
                    }
                    ChapterPartRow(
                        partChapter = chapter,
                        childCount = childIndices.size,
                        readChildCount = readChildren,
                        hasInProgressChild = hasInProgressChild,
                        isExpanded = isExpanded,
                        onToggleExpand = {
                            expandedParts = if (isExpanded) {
                                expandedParts - row.index
                            } else {
                                expandedParts + row.index
                            }
                        },
                    )
                } else {
                    ChapterListRow(
                        chapter = chapter,
                        onClick = { onOpenReader(work, row.index) },
                        modifier = Modifier.padding(start = if (row.isChild) 18.dp else 0.dp),
                        trailing = serverFiles.firstOrNull { it.id == chapter.sourceId }?.let { file ->
                            { KeepFileButton(file, downloads[file.id], keepOnDevice) }
                        },
                    )
                }
            }
        }

        item(key = "bottom_nav_spacer") {
            Spacer(modifier = Modifier.navigationBarsPadding())
        }
    }
}

private data class WorkChapterRow(
    val index: Int,
    val isChild: Boolean,
)

private fun buildVisibleWorkChapterRows(
    chaptersCount: Int,
    parentMap: Map<Int, Int>,
    childrenByParent: Map<Int, List<Int>>,
    expandedParts: Set<Int>,
): List<WorkChapterRow> = buildList {
    for (idx in 0 until chaptersCount) {
        val parent = parentMap[idx]
        if (parent != null && parent in 0 until chaptersCount) continue
        add(WorkChapterRow(index = idx, isChild = false))
        if (idx in expandedParts) {
            childrenByParent[idx].orEmpty().forEach { childIdx ->
                add(WorkChapterRow(index = childIdx, isChild = true))
            }
        }
    }
}

/** Instead of a chapter: the reader finds the place itself, as it may still arrive from another device. */
private const val RESUME = -1
