package app.capsa.feature.library

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Chapter
import app.capsa.core.model.CollectionEntry
import app.capsa.core.model.CollectionKind
import app.capsa.core.model.FileFormat
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import app.capsa.core.model.computeResumeChapterIndex
import app.capsa.source.local.EpubMetadataExtractor
import app.capsa.source.local.LibraryFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class WorkDetailsViewModel(
    private val workId: String,
    private val repository: CapsaRepository,
) : ViewModel() {

    private val linkSecurityReportFlow = MutableStateFlow<SecurityReport?>(null)
    private val chapterParentMapFlow = MutableStateFlow<Map<Int, Int>>(emptyMap())
    private val _isDeleted = MutableStateFlow(false)
    val isDeleted: StateFlow<Boolean> = _isDeleted.asStateFlow()
    private val syncedEpubSources = mutableSetOf<String>()

    init {
        observeAndBackfillStaleEpubChapters()
        viewModelScope.launch {
            // Here or, through a sync, on another device.
            repository.observeWork(workId).dropWhile { it == null }.first { it == null }
            _isDeleted.value = true
        }
    }

    private val collectionsSnapshotFlow = combine(
        repository.observeCollections(),
        repository.observeAllCollectionEntries(),
    ) { allCollections, allEntries ->
        val shelves = shelfCollectionsOnly(allCollections)
        val byId = shelves.associateBy { it.id }
        val memberIds = allEntries
            .filter { it.workId == workId && it.collectionId in byId }
            .mapTo(linkedSetOf()) { it.collectionId }
        val paths = memberIds.map { formatCollectionPath(it, byId) }.sorted()
        WorkCollectionsSnapshot(
            flattenedCollections = flattenCollectionHierarchy(shelves),
            memberCollectionIds = memberIds,
            collectionPaths = paths,
        )
    }

    val uiState: StateFlow<WorkDetailsUiState> = combine(
        combine(
            repository.observeWork(workId),
            repository.observeSourcesForWork(workId),
            repository.observeChaptersForWork(workId),
        ) { work, sources, chapters -> Triple(work, sources, chapters) },
        linkSecurityReportFlow,
        chapterParentMapFlow,
        collectionsSnapshotFlow,
    ) { (work, sources, chapters), linkReport, chapterParentMap, collectionsSnap ->
        WorkDetailsUiState(
            work = work,
            sources = sources,
            chapters = chapters,
            chapterParentMap = chapterParentMap,
            primarySource = sources.firstOrNull(),
            hasStarted = computeHasStarted(work, chapters),
            resumeChapterIndex = computeResumeChapterIndex(chapters),
            readChaptersCount = chapters.count { it.isRead },
            linkSecurityReport = linkReport,
            flattenedCollections = collectionsSnap.flattenedCollections,
            memberCollectionIds = collectionsSnap.memberCollectionIds,
            collectionPaths = collectionsSnap.collectionPaths,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkDetailsUiState(),
    )

    fun toggleNextReads() {
        val current = uiState.value.work ?: return
        val nextStatus = if (current.status == ReadingStatus.PLAN_TO_READ) {
            current.statusOffNextReads()
        } else {
            ReadingStatus.PLAN_TO_READ
        }
        viewModelScope.launch {
            repository.updateWorkStatus(current.id, nextStatus)
        }
    }

    fun updateStatus(status: ReadingStatus) {
        val current = uiState.value.work ?: return
        viewModelScope.launch {
            repository.updateWorkStatus(current.id, status)
        }
    }

    fun updateManualProgress(
        progressFraction: Float,
        syncChapters: Boolean,
        markCompletedAtFull: Boolean,
    ) {
        val current = uiState.value.work ?: return
        val statusOverride = when {
            markCompletedAtFull && progressFraction >= 0.999f -> ReadingStatus.COMPLETED
            progressFraction < 0.999f && current.status == ReadingStatus.COMPLETED -> ReadingStatus.READING
            else -> null
        }
        viewModelScope.launch {
            repository.setManualWorkProgress(
                workId = current.id,
                progressFraction = progressFraction,
                statusOverride = statusOverride,
                syncChapters = syncChapters,
            )
        }
    }

    fun toggleCollectionMembership(collectionId: String, include: Boolean) {
        viewModelScope.launch {
            if (include) {
                repository.upsertCollectionEntry(
                    CollectionEntry(
                        collectionId = collectionId,
                        workId = workId,
                        rankPosition = 0,
                    ),
                )
            } else {
                repository.deleteCollectionEntry(collectionId = collectionId, workId = workId)
            }
        }
    }

    fun createCollectionAndAddWork(name: String, description: String?, parentId: String?) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val collection = ReadingCollection(
            name = cleanName,
            description = description,
            kind = CollectionKind.SHELF,
            parentCollectionId = parentId,
        )
        viewModelScope.launch {
            repository.upsertCollection(collection)
            repository.upsertCollectionEntry(
                CollectionEntry(
                    collectionId = collection.id,
                    workId = workId,
                    rankPosition = 0,
                ),
            )
        }
    }

    fun updateRating(rating: Float?) {
        val current = uiState.value.work ?: return
        viewModelScope.launch {
            repository.updateWorkRating(current.id, rating)
        }
    }

    fun linkLocalFile(context: Context, uri: Uri) {
        val snapshot = uiState.value
        val currentWork = snapshot.work ?: return
        val appContext = context.applicationContext
        val existingChapterCount = snapshot.chapters.size

        viewModelScope.launch {
            linkSecurityReportFlow.value = SecurityReport(
                fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected file",
                detectedFormat = null,
                status = SecurityStatus.CHECKING,
                headline = "Scanning file in Security Gate…",
                summary = "Verifying format signature and sanitizing content " +
                    "before linking to ${currentWork.title}.",
            )
            linkSecurityReportFlow.value = linkLocalFileToWork(
                context = appContext,
                uri = uri,
                work = currentWork,
                existingChapterCount = existingChapterCount,
                repository = repository,
            )
        }
    }

    fun dismissSecurityReport() {
        linkSecurityReportFlow.value = null
    }

    fun setPrimarySource(source: WorkSource) {
        viewModelScope.launch {
            repository.upsertSource(source)
        }
    }

    fun removeSource(context: Context, source: WorkSource) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            repository.softDeleteSource(source.id)
            LibraryFiles.purgeRemoved(appContext, repository)
        }
    }

    fun deleteWork(context: Context) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            repository.softDeleteWork(workId)
            LibraryFiles.purgeRemoved(appContext, repository)
        }
    }

    private fun observeAndBackfillStaleEpubChapters() {
        viewModelScope.launch {
            combine(
                repository.observeSourcesForWork(workId),
                repository.observeChaptersForWork(workId),
            ) { sources, chapters -> sources to chapters }.collect { (sources, chapters) ->
                val epubSource = sources.firstOrNull {
                    it.format == FileFormat.EPUB && !it.localCachePath.isNullOrBlank()
                } ?: return@collect
                if (chapters.isEmpty() || !syncedEpubSources.add(epubSource.id)) return@collect
                val localPath = epubSource.localCachePath ?: return@collect
                delay(EPUB_BACKFILL_DELAY_MS)
                syncEpubStructureAndBackfill(localPath)
            }
        }
    }

    private suspend fun syncEpubStructureAndBackfill(localPath: String) {
        val summaries = withContext(Dispatchers.IO) {
            EpubMetadataExtractor.extractChapterSummaries(File(localPath))
        }
        if (summaries.isEmpty()) return
        chapterParentMapFlow.value = summaries
            .mapNotNull { s -> s.parentIndex?.let { parent -> s.index to parent } }
            .toMap()
        // Read after the slow parsing above, so pages turned meanwhile are not overwritten.
        val chapters = repository.getChaptersForWork(workId)
        if (!chaptersNeedEpubBackfill(chapters)) return
        val now = System.currentTimeMillis()
        val updated = chapters.mapIndexedNotNull { idx, chapter ->
            val summary = summaries.getOrNull(idx) ?: return@mapIndexedNotNull null
            val needsTitle = chapter.title.startsWith("Chapter ", ignoreCase = true) &&
                summary.title != chapter.title
            val targetPages = if (chapter.pageCount <= 1) {
                summary.pageCount.coerceAtLeast(1)
            } else {
                chapter.pageCount
            }
            val needsPages = targetPages != chapter.pageCount
            val shouldMarkRead = !chapter.isRead && chapter.currentPage >= targetPages && targetPages >= 1
            if (!needsTitle && !needsPages && !shouldMarkRead) return@mapIndexedNotNull null
            chapter.copy(
                title = if (needsTitle) summary.title else chapter.title,
                pageCount = targetPages,
                currentPage = chapter.currentPage.coerceIn(0, targetPages),
                isRead = chapter.isRead || shouldMarkRead,
                updatedAt = now,
            )
        }
        if (updated.isNotEmpty()) {
            repository.upsertChapters(updated)
        }
    }

    companion object {
        private const val EPUB_BACKFILL_DELAY_MS = 400L

        fun factory(
            workId: String,
            repository: CapsaRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                WorkDetailsViewModel(workId = workId, repository = repository) as T
        }
    }
}

private data class WorkCollectionsSnapshot(
    val flattenedCollections: List<FlattenedCollectionOption>,
    val memberCollectionIds: Set<String>,
    val collectionPaths: List<String>,
)

data class WorkDetailsUiState(
    val work: Work? = null,
    val sources: List<WorkSource> = emptyList(),
    val chapters: List<Chapter> = emptyList(),
    val chapterParentMap: Map<Int, Int> = emptyMap(),
    val primarySource: WorkSource? = null,
    val hasStarted: Boolean = false,
    val resumeChapterIndex: Int = 0,
    val readChaptersCount: Int = 0,
    val linkSecurityReport: SecurityReport? = null,
    val flattenedCollections: List<FlattenedCollectionOption> = emptyList(),
    val memberCollectionIds: Set<String> = emptySet(),
    val collectionPaths: List<String> = emptyList(),
)

private fun chaptersNeedEpubBackfill(chapters: List<Chapter>): Boolean =
    chapters.any { chapter ->
        chapter.title.startsWith("Chapter ", ignoreCase = true) ||
            chapter.pageCount <= 1 ||
            (!chapter.isRead && chapter.pageCount >= 1 && chapter.currentPage >= chapter.pageCount)
    }

private fun computeHasStarted(work: Work?, chapters: List<Chapter>): Boolean {
    if (work == null) return false
    return work.progressPercent > 0f || chapters.any { it.isRead || it.currentPage > 0 }
}
