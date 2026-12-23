package app.capsa.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.MediaType
import app.capsa.core.model.Work
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

internal val NextReadsFormatFilters = listOf("All", "Books", "Manga", "Webtoons")

internal data class NextReadsUiState(
    val searchQuery: String = "",
    val selectedFormat: String = NextReadsFormatFilters.first(),
    val searchResults: List<CatalogSearchItem> = emptyList(),
    val isSearching: Boolean = false,
    val searchStatusNote: String? = null,
    val totalWishlistCount: Int = 0,
    val upNextWork: Work? = null,
    val queuedRest: List<Work> = emptyList(),
    val canMoveUpNextDown: Boolean = false,
    val existingByKey: Map<String, Work> = emptyMap(),
    val workIdsWithFile: Set<String> = emptySet(),
)

internal class NextReadsViewModel(
    private val repository: CapsaRepository,
    private val catalogClient: PublicCatalogClient = PublicCatalogClient(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(NextReadsUiState())
    val uiState: StateFlow<NextReadsUiState> = _uiState.asStateFlow()

    private var allWishlistWorks: List<Work> = emptyList()
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observeWishlistWorks().collect { works ->
                allWishlistWorks = works
                updateFilteredWishlist(works, _uiState.value.selectedFormat)
            }
        }
        viewModelScope.launch {
            repository.observeWorkIdsWithFile().collect { ids ->
                _uiState.update { it.copy(workIdsWithFile = ids) }
            }
        }
        viewModelScope.launch {
            repository.observeAllWorks().collect { works ->
                val lookup = buildWorkLookupMap(works)
                _uiState.update { it.copy(existingByKey = lookup) }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        triggerSearch(query, _uiState.value.selectedFormat)
    }

    fun onSelectFormat(format: String) {
        _uiState.update { it.copy(selectedFormat = format) }
        updateFilteredWishlist(allWishlistWorks, format)
        if (_uiState.value.searchQuery.isNotBlank()) {
            triggerSearch(_uiState.value.searchQuery, format)
        }
    }

    fun addToWishlist(item: CatalogSearchItem) {
        viewModelScope.launch {
            repository.addCatalogItemToWishlist(item)
        }
    }

    fun removeWork(workId: String) {
        viewModelScope.launch {
            // A book that has a file goes back to the library: this list must not be a one-tap way to delete it.
            if (repository.getSourcesForWork(workId).isEmpty()) {
                repository.softDeleteWork(workId)
            } else {
                repository.getWork(workId)?.let { repository.updateWorkStatus(workId, it.statusOffNextReads()) }
            }
        }
    }

    fun findExistingWork(item: CatalogSearchItem): Work? {
        val map = _uiState.value.existingByKey
        return map[item.externalId.lowercase(Locale.ROOT)]
            ?: map[item.title.trim().lowercase(Locale.ROOT)]
    }

    fun moveItemInWishlist(
        workId: String,
        direction: Int,
    ) {
        val wishlist = allWishlistWorks
        val fullIds = wishlist.map { it.id }.toMutableList()
        val currentIdx = fullIds.indexOf(workId)
        if (currentIdx < 0) return

        val mediaFilter = selectedMediaType(_uiState.value.selectedFormat)
        val targetIdx = findSwapTargetIndex(wishlist, currentIdx, direction, mediaFilter)
        if (targetIdx !in fullIds.indices) return

        val moved = fullIds.removeAt(currentIdx)
        fullIds.add(targetIdx, moved)
        viewModelScope.launch {
            repository.reorderWishlist(fullIds)
        }
    }

    private fun triggerSearch(
        query: String,
        format: String,
    ) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    searchResults = emptyList(),
                    isSearching = false,
                    searchStatusNote = null,
                )
            }
            return
        }

        val mediaFilter = selectedMediaType(format)
        _uiState.update { it.copy(isSearching = true) }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val result = catalogClient.searchAll(
                query = trimmed,
                mediaFilter = mediaFilter,
                limitPerProvider = 8,
            )
            _uiState.update {
                it.copy(
                    searchResults = result.items,
                    searchStatusNote = result.statusNote,
                    isSearching = false,
                )
            }
        }
    }

    private fun updateFilteredWishlist(
        works: List<Work>,
        format: String,
    ) {
        val mediaFilter = selectedMediaType(format)
        val filtered = works.filter { mediaFilter == null || it.mediaType == mediaFilter }
        val upNext = filtered.firstOrNull()
        val rest = if (filtered.size > 1) filtered.drop(1) else emptyList()

        _uiState.update {
            it.copy(
                totalWishlistCount = works.size,
                upNextWork = upNext,
                queuedRest = rest,
                canMoveUpNextDown = filtered.size > 1,
            )
        }
    }

    private fun selectedMediaType(format: String): MediaType? = when (format) {
        "Books" -> MediaType.BOOK
        "Manga" -> MediaType.MANGA
        "Webtoons" -> MediaType.WEBTOON
        else -> null
    }

    private fun findSwapTargetIndex(
        wishlist: List<Work>,
        startIndex: Int,
        direction: Int,
        mediaFilter: MediaType?,
    ): Int {
        var targetIdx = startIndex + direction
        while (targetIdx in wishlist.indices) {
            val candidate = wishlist[targetIdx]
            if (mediaFilter == null || candidate.mediaType == mediaFilter) {
                return targetIdx
            }
            targetIdx += direction
        }
        return -1
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 320L

        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    NextReadsViewModel(repository) as T
            }
    }
}
