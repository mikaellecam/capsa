package app.capsa.feature.library

import app.capsa.core.model.CollectionEntry
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.Work

data class LibraryUiState(
    val isLoaded: Boolean = false,
    val searchExpanded: Boolean = false,
    val searchQuery: String = "",
    val wishlistCount: Int = 0,
    val continueWork: Work? = null,
    val allLibraryWorks: List<Work> = emptyList(),
    val searchResults: List<Work> = emptyList(),
    val homeShelfItems: List<LibraryShelfItem> = emptyList(),
    val allShelfCollections: List<ReadingCollection> = emptyList(),
    val rootCollections: List<CollectionNodeSummary> = emptyList(),
    val activeCollectionId: String? = null,
    val activeCollection: ReadingCollection? = null,
    val activeParentCollectionName: String? = null,
    val collectionBreadcrumbs: List<ReadingCollection> = emptyList(),
    val activeCollectionItems: List<LibraryShelfItem> = emptyList(),
    val activeCollectionWorkIds: Set<String> = emptySet(),
    val activeSecurityReport: SecurityReport? = null,
    val lastImportedWorkId: String? = null,
    val volumeLabels: Map<String, String> = emptyMap(),
) {
    val isInCollectionView: Boolean
        get() = activeCollectionId != null

    val isDragOrganizeEnabled: Boolean
        get() = searchQuery.isBlank()
}

internal data class LibraryControlState(
    val searchExpanded: Boolean = false,
    val searchQuery: String = "",
    val activeCollectionId: String? = null,
    val activeSecurityReport: SecurityReport? = null,
    val lastImportedWorkId: String? = null,
)

internal fun buildLibraryUiState(
    allWorks: List<Work>,
    workIdsWithFile: Set<String>,
    shelves: List<ReadingCollection>,
    entries: List<CollectionEntry>,
    control: LibraryControlState,
): LibraryUiState {
    val libraryWorks = allWorks.filter { it.isInLibrary(workIdsWithFile) }
    val worksById = allWorks.associateBy { it.id }
    val shelvesById = shelves.associateBy { it.id }
    val validActiveId = control.activeCollectionId?.takeIf { it in shelvesById }
    val activeCollection = validActiveId?.let { shelvesById[it] }
    val rootCollections = buildChildCollectionSummaries(shelves, entries, worksById, parentId = null)
    val childCollections = buildChildCollectionSummaries(shelves, entries, worksById, parentId = validActiveId)
    val shelfEntries = entries.filter { it.collectionId in shelvesById }
    val collectedWorkIds = shelfEntries.mapTo(HashSet()) { it.workId }
    val directEntries = if (validActiveId != null) {
        shelfEntries.filter { it.collectionId == validActiveId }
    } else {
        emptyList()
    }
    val directWorkIds = directEntries.mapTo(linkedSetOf()) { it.workId }
    val query = control.searchQuery.trim()
    val homeShelfItems = buildHomeShelfItems(
        rootCollections = rootCollections,
        libraryWorks = libraryWorks,
        collectedWorkIds = collectedWorkIds,
    )
    val activeCollectionItems = buildCollectionShelfItems(
        childCollections = childCollections,
        directEntries = directEntries,
        worksById = worksById,
        query = query,
    )
    val parentName = activeCollection?.parentCollectionId?.let { shelvesById[it]?.name }

    return LibraryUiState(
        isLoaded = true,
        searchExpanded = control.searchExpanded,
        searchQuery = control.searchQuery,
        wishlistCount = allWorks.count { it.status == ReadingStatus.PLAN_TO_READ },
        continueWork = selectContinueWork(libraryWorks),
        allLibraryWorks = libraryWorks,
        searchResults = if (query.isEmpty()) {
            libraryWorks
        } else {
            libraryWorks.filter { it.matchesQuery(query) }
        },
        homeShelfItems = homeShelfItems,
        allShelfCollections = shelves,
        rootCollections = rootCollections,
        activeCollectionId = validActiveId,
        activeCollection = activeCollection,
        activeParentCollectionName = parentName,
        collectionBreadcrumbs = buildCollectionBreadcrumbs(shelves, validActiveId),
        activeCollectionItems = activeCollectionItems,
        activeCollectionWorkIds = directWorkIds,
        activeSecurityReport = control.activeSecurityReport,
        lastImportedWorkId = control.lastImportedWorkId,
    )
}

internal fun isImportedReport(report: SecurityReport): Boolean =
    report.status == SecurityStatus.VERIFIED || report.status == SecurityStatus.SANITIZED

internal fun selectContinueWork(libraryWorks: List<Work>): Work? =
    libraryWorks.firstOrNull { it.status == ReadingStatus.READING && it.progressPercent > 0f }
        ?: libraryWorks.firstOrNull { it.status == ReadingStatus.READING }
        ?: libraryWorks.firstOrNull()

private fun Work.matchesQuery(query: String): Boolean =
    title.contains(query, ignoreCase = true) ||
        authors.any { it.contains(query, ignoreCase = true) } ||
        tags.any { it.contains(query, ignoreCase = true) }
