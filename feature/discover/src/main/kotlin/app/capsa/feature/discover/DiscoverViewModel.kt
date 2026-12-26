package app.capsa.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.MediaType
import app.capsa.core.model.Work
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

internal data class DiscoverUiState(
    /** Which side is open; null until the last choice has loaded. */
    val showComics: Boolean? = null,
    val searchQuery: String = "",
    val catalogItems: List<CatalogSearchItem> = emptyList(),
    val catalogRows: List<List<CatalogSearchItem>> = emptyList(),
    val existingWorkByKey: Map<String, Work> = emptyMap(),
    val wishlistCount: Int = 0,
    val isSearching: Boolean = false,
    val statusNote: String? = null,
    val selectedCatalogItem: CatalogSearchItem? = null,
    val isLoadingSummary: Boolean = false,
)

internal class DiscoverViewModel(
    private val repository: CapsaRepository,
    private val catalogClient: PublicCatalogClient = PublicCatalogClient(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiscoverUiState())
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var summaryJob: Job? = null

    init {
        viewModelScope.launch {
            repository.preferencesStore.discoverShowsComics.collect { comics ->
                if (comics == _uiState.value.showComics) return@collect
                _uiState.update {
                    it.copy(showComics = comics, catalogItems = emptyList(), catalogRows = emptyList())
                }
                onSearchQueryChange(_uiState.value.searchQuery)
            }
        }
        viewModelScope.launch {
            repository.observeAllWorks().collect { works ->
                val lookup = buildWorkLookupMap(works)
                _uiState.update { it.copy(existingWorkByKey = lookup) }
            }
        }
        viewModelScope.launch {
            repository.observeWishlistWorks().collect { wishlist ->
                _uiState.update { it.copy(wishlistCount = wishlist.size) }
            }
        }
    }

    fun onSelectMedium(comics: Boolean) {
        viewModelScope.launch { repository.preferencesStore.setDiscoverShowsComics(comics) }
    }

    fun onSearchQueryChange(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()

        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    searchQuery = query,
                    catalogItems = emptyList(),
                    catalogRows = emptyList(),
                    isSearching = false,
                    statusNote = null,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                searchQuery = query,
                isSearching = true,
            )
        }

        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val comics = _uiState.value.showComics == true
            val items = searchCatalog(trimmed, comics)
            _uiState.update {
                it.copy(
                    catalogItems = items.orEmpty(),
                    catalogRows = items.orEmpty().chunked(3),
                    statusNote = if (items == null) {
                        "Offline · Unable to reach ${if (comics) "AniList" else "Open Library"}"
                    } else {
                        null
                    },
                    isSearching = false,
                )
            }
        }
    }

    /** Null when the catalog could not be reached. */
    private suspend fun searchCatalog(query: String, comics: Boolean): List<CatalogSearchItem>? = try {
        if (comics) {
            catalogClient.searchAniList(query, CATALOG_RESULT_COUNT)
        } else {
            catalogClient.searchOpenLibrary(query, CATALOG_RESULT_COUNT)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    fun onSelectCatalogItem(item: CatalogSearchItem?) {
        summaryJob?.cancel()
        val needsSummary = item != null && item.description == null && item.provider == "Open Library"
        _uiState.update { it.copy(selectedCatalogItem = item, isLoadingSummary = needsSummary) }
        if (item == null || !needsSummary) return
        summaryJob = viewModelScope.launch {
            val summary = catalogClient.fetchOpenLibrarySummary(item.externalId)
            _uiState.update {
                if (it.selectedCatalogItem == item) {
                    it.copy(selectedCatalogItem = item.copy(description = summary), isLoadingSummary = false)
                } else {
                    it
                }
            }
        }
    }

    fun addToWishlist(
        item: CatalogSearchItem,
        dismissSheet: Boolean = false,
    ) {
        viewModelScope.launch {
            repository.addCatalogItemToWishlist(item)
            if (dismissSheet) {
                _uiState.update { it.copy(selectedCatalogItem = null) }
            }
        }
    }

    fun findExistingWork(item: CatalogSearchItem): Work? {
        val map = _uiState.value.existingWorkByKey
        return map[item.externalId.lowercase(Locale.ROOT)]
            // A book and its manga often share a title.
            ?: map[item.title.trim().lowercase(Locale.ROOT)]?.takeIf { it.mediaType.isComic == item.mediaType.isComic }
    }

    companion object {
        // Open Library allows one request a second and AniList thirty a minute.
        private const val SEARCH_DEBOUNCE_MS = 600L
        private const val CATALOG_RESULT_COUNT = 18

        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    DiscoverViewModel(repository) as T
            }
    }
}

internal fun buildWorkLookupMap(works: List<Work>): Map<String, Work> = buildMap {
    works.forEach { work ->
        work.externalIds.values.forEach { extId ->
            put(extId.lowercase(Locale.ROOT), work)
        }
        put(work.title.trim().lowercase(Locale.ROOT), work)
    }
}

internal fun MediaType.shortBadge(): String = when (this) {
    MediaType.BOOK -> "BOOK"
    MediaType.MANGA -> "MANGA"
    MediaType.WEBTOON -> "WEBTOON"
    MediaType.AUDIOBOOK -> "AUDIO"
}

internal fun buildBookSearchQuery(title: String, author: String? = null): String =
    listOfNotNull(title, author).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

internal val MediaType.isComic: Boolean
    get() = this == MediaType.MANGA || this == MediaType.WEBTOON

/** An author helps to find a book, but mostly narrows a comic down to shops. */
internal fun buildBrowserQuery(title: String, author: String?, mediaType: MediaType): String =
    if (mediaType.isComic) title.trim() else buildBookSearchQuery(title, author)

/** What looking for a title in the browser is called: books are downloaded there, comics are read. */
internal val MediaType.findLabel: String
    get() = if (isComic) "Read online" else "Find in Browser"
