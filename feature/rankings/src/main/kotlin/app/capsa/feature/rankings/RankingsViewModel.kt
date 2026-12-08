package app.capsa.feature.rankings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.CollectionEntry
import app.capsa.core.model.CollectionKind
import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.Work
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

internal val RankingsFormatFilters = listOf("All", "Books", "Manga", "Webtoons")

internal data class TierBucket(
    val label: String,
    val subtitle: String,
    val works: List<Work>,
)

internal data class RankingsUiState(
    val selectedFormat: String = "All",
    val useFiveStarScale: Boolean = false,
    val libraryWorks: List<Work> = emptyList(),
    val wishlistWorks: List<Work> = emptyList(),
    val rankedVisibleWorks: List<Work> = emptyList(),
    val tierBuckets: List<TierBucket> = emptyList(),
    val collections: List<ReadingCollection> = emptyList(),
    val showNewListDialog: Boolean = false,
    val editingRatingWork: Work? = null,
    val activeCollection: ReadingCollection? = null,
    val activeCollectionEntries: List<CollectionEntry> = emptyList(),
)

private data class RankingsControlState(
    val selectedFormat: String = "All",
    val useFiveStarScale: Boolean = false,
    val showNewListDialog: Boolean = false,
    val editingRatingWork: Work? = null,
    val activeCollection: ReadingCollection? = null,
    val localOrderOverride: List<String>? = null,
)

private data class RankingsRepositorySnapshot(
    val allWorks: List<Work>,
    val collections: List<ReadingCollection>,
    val tierEntries: List<CollectionEntry>,
    val rankedEntries: List<CollectionEntry>,
    val activeCollectionEntries: List<CollectionEntry>,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class RankingsViewModel(
    private val repository: CapsaRepository,
) : ViewModel() {

    private val controls = MutableStateFlow(RankingsControlState())
    private var latestOrderedIds: List<String> = emptyList()
    private var primaryRankedCollectionId: String? = null

    private val collectionsFlow = repository.observeCollections()

    private val tierEntriesFlow = collectionsFlow
        .map { list -> list.firstOrNull { it.kind == CollectionKind.TIER_LIST }?.id }
        .flatMapLatest { id -> id?.let { repository.observeCollectionEntries(it) } ?: flowOf(emptyList()) }

    private val rankedEntriesFlow = collectionsFlow
        .map { list -> list.firstOrNull { it.kind == CollectionKind.RANKED_LIST }?.id }
        .flatMapLatest { id -> id?.let { repository.observeCollectionEntries(it) } ?: flowOf(emptyList()) }

    private val activeCollectionEntriesFlow = controls
        .map { it.activeCollection?.id }
        .flatMapLatest { id -> id?.let { repository.observeCollectionEntries(it) } ?: flowOf(emptyList()) }

    private val repoSnapshotFlow = combine(
        repository.observeAllWorks(),
        collectionsFlow,
        tierEntriesFlow,
        rankedEntriesFlow,
        activeCollectionEntriesFlow,
    ) { works, collections, tierEntries, rankedEntries, activeEntries ->
        RankingsRepositorySnapshot(
            allWorks = works,
            collections = collections,
            tierEntries = tierEntries,
            rankedEntries = rankedEntries,
            activeCollectionEntries = activeEntries,
        )
    }

    val uiState: StateFlow<RankingsUiState> = combine(
        repoSnapshotFlow,
        controls,
    ) { snapshot, control ->
        buildUiState(snapshot, control)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RankingsUiState(),
    )

    fun selectFormat(format: String) {
        controls.update { it.copy(selectedFormat = format) }
    }

    fun toggleScoreScale() {
        controls.update { it.copy(useFiveStarScale = !it.useFiveStarScale) }
    }

    fun openNewListDialog() {
        controls.update { it.copy(showNewListDialog = true) }
    }

    fun dismissNewListDialog() {
        controls.update { it.copy(showNewListDialog = false) }
    }

    fun createCollection(name: String, description: String, kind: CollectionKind) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) return
        controls.update { it.copy(showNewListDialog = false) }
        viewModelScope.launch {
            repository.upsertCollection(
                ReadingCollection(
                    name = trimmedName,
                    description = description.trim().takeIf { it.isNotBlank() },
                    kind = kind,
                ),
            )
        }
    }

    fun openRatingEditor(work: Work) {
        controls.update { it.copy(editingRatingWork = work) }
    }

    fun dismissRatingEditor() {
        controls.update { it.copy(editingRatingWork = null) }
    }

    fun saveWorkRating(workId: String, rating: Float?) {
        controls.update { it.copy(editingRatingWork = null) }
        viewModelScope.launch {
            repository.updateWorkRating(workId, rating)
        }
    }

    fun openCollection(collection: ReadingCollection) {
        controls.update { it.copy(activeCollection = collection) }
    }

    fun dismissCollection() {
        controls.update { it.copy(activeCollection = null) }
    }

    fun addWorkToActiveCollection(workId: String) {
        val collection = controls.value.activeCollection ?: return
        val nextPosition = uiState.value.activeCollectionEntries.size
        val tierLabel = if (collection.kind == CollectionKind.TIER_LIST) "A" else null
        viewModelScope.launch {
            repository.upsertCollectionEntry(
                CollectionEntry(
                    collectionId = collection.id,
                    workId = workId,
                    rankPosition = nextPosition,
                    tierLabel = tierLabel,
                ),
            )
        }
    }

    fun removeWorkFromActiveCollection(workId: String) {
        val collectionId = controls.value.activeCollection?.id ?: return
        viewModelScope.launch {
            repository.deleteCollectionEntry(collectionId, workId)
        }
    }

    fun moveVisibleWork(index: Int, delta: Int) {
        val visible = uiState.value.rankedVisibleWorks
        val targetIndex = index + delta
        if (index !in visible.indices || targetIndex !in visible.indices) return
        val sourceWorkId = visible[index].id
        val targetWorkId = visible[targetIndex].id
        val mutableOrder = latestOrderedIds.toMutableList()
        val globalSource = mutableOrder.indexOf(sourceWorkId)
        val globalTarget = mutableOrder.indexOf(targetWorkId)
        if (globalSource < 0 || globalTarget < 0) return

        mutableOrder[globalSource] = targetWorkId
        mutableOrder[globalTarget] = sourceWorkId
        val updatedOrder = mutableOrder.toList()
        latestOrderedIds = updatedOrder
        controls.update { it.copy(localOrderOverride = updatedOrder) }
        persistOrder(updatedOrder)
    }

    private fun persistOrder(newIds: List<String>) {
        val targetCollectionId = primaryRankedCollectionId ?: return
        viewModelScope.launch {
            newIds.forEachIndexed { idx, workId ->
                repository.upsertCollectionEntry(
                    CollectionEntry(
                        collectionId = targetCollectionId,
                        workId = workId,
                        rankPosition = idx,
                        tierLabel = null,
                    ),
                )
            }
        }
    }

    private fun buildUiState(
        snapshot: RankingsRepositorySnapshot,
        control: RankingsControlState,
    ): RankingsUiState {
        primaryRankedCollectionId = snapshot.collections
            .firstOrNull { it.kind == CollectionKind.RANKED_LIST }
            ?.id

        val libraryWorks = snapshot.allWorks.filter { it.status != ReadingStatus.PLAN_TO_READ }
        val wishlistWorks = snapshot.allWorks
            .filter { it.status == ReadingStatus.PLAN_TO_READ }
            .sortedBy { it.wishlistOrder ?: Int.MAX_VALUE }
        val filteredWorks = filterWorksByFormat(libraryWorks, control.selectedFormat)

        val orderedIds = resolveOrderedIds(
            libraryWorks = libraryWorks,
            rankedEntries = snapshot.rankedEntries,
            localOverride = control.localOrderOverride,
        )
        latestOrderedIds = orderedIds

        val worksById = libraryWorks.associateBy { it.id }
        val allowedIds = filteredWorks.mapTo(HashSet()) { it.id }
        val orderedVisible = orderedIds
            .filter { it in allowedIds }
            .mapNotNull { worksById[it] }
        val remainder = filteredWorks.filter { it.id !in orderedIds }

        return RankingsUiState(
            selectedFormat = control.selectedFormat,
            useFiveStarScale = control.useFiveStarScale,
            libraryWorks = libraryWorks,
            wishlistWorks = wishlistWorks,
            rankedVisibleWorks = orderedVisible + remainder,
            tierBuckets = buildTierBuckets(filteredWorks, snapshot.tierEntries),
            collections = snapshot.collections,
            showNewListDialog = control.showNewListDialog,
            editingRatingWork = control.editingRatingWork,
            activeCollection = control.activeCollection,
            activeCollectionEntries = snapshot.activeCollectionEntries,
        )
    }

    companion object {
        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    RankingsViewModel(repository) as T
            }
    }
}

internal fun formatScore(score10: Float, useFiveStarScale: Boolean): String {
    val value = if (useFiveStarScale) score10 / 2f else score10
    return if (value % 1f == 0f) {
        String.format(Locale.ROOT, "%.0f", value)
    } else {
        String.format(Locale.ROOT, "%.1f", value)
    }
}

private fun filterWorksByFormat(works: List<Work>, format: String): List<Work> =
    when (format) {
        "Books" -> works.filter {
            it.mediaType == MediaType.BOOK || it.mediaType == MediaType.AUDIOBOOK
        }
        "Manga" -> works.filter { it.mediaType == MediaType.MANGA }
        "Webtoons" -> works.filter { it.mediaType == MediaType.WEBTOON }
        else -> works
    }

private fun resolveOrderedIds(
    libraryWorks: List<Work>,
    rankedEntries: List<CollectionEntry>,
    localOverride: List<String>?,
): List<String> {
    val rankLookup = rankedEntries.associate { it.workId to it.rankPosition }
    val defaultOrder = libraryWorks
        .sortedWith(
            compareBy<Work> { rankLookup[it.id] ?: Int.MAX_VALUE }
                .thenByDescending { it.personalRating ?: -1f }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
        .map { it.id }

    if (localOverride == null) return defaultOrder
    val validIds = libraryWorks.mapTo(HashSet()) { it.id }
    val preserved = localOverride.filter { it in validIds }
    val preservedSet = preserved.toHashSet()
    val appended = defaultOrder.filter { it !in preservedSet }
    return preserved + appended
}

private fun buildTierBuckets(
    filteredWorks: List<Work>,
    tierEntries: List<CollectionEntry>,
): List<TierBucket> {
    val entryTierByWorkId = tierEntries.mapNotNull { entry ->
        val label = entry.tierLabel?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        entry.workId to label.uppercase(Locale.ROOT)
    }.toMap()

    val sTier = mutableListOf<Work>()
    val aTier = mutableListOf<Work>()
    val bTier = mutableListOf<Work>()

    filteredWorks
        .sortedByDescending { it.personalRating ?: -1f }
        .forEach { work ->
            when (resolveTierLabel(work.personalRating, entryTierByWorkId[work.id])) {
                "S" -> sTier.add(work)
                "A" -> aTier.add(work)
                "B" -> bTier.add(work)
            }
        }
    return listOf(
        TierBucket("S", "Masterpiece · 9.3+", sTier),
        TierBucket("A", "Standout · 8.3–9.2", aTier),
        TierBucket("B", "Solid Read · < 8.3", bTier),
    )
}

private fun resolveTierLabel(rating: Float?, fallbackTier: String?): String? =
    when {
        rating != null && rating >= 9.3f -> "S"
        rating != null && rating >= 8.3f -> "A"
        rating != null -> "B"
        else -> fallbackTier
    }
