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
import java.net.URLEncoder
import java.util.Locale

internal data class DiscoverUiState(
    val searchQuery: String = "",
    val catalogItems: List<CatalogSearchItem> = emptyList(),
    val catalogRows: List<List<CatalogSearchItem>> = emptyList(),
    val existingWorkByKey: Map<String, Work> = emptyMap(),
    val wishlistCount: Int = 0,
    val isSearching: Boolean = false,
    val statusNote: String? = null,
    val selectedCatalogItem: CatalogSearchItem? = null,
    val isLoadingSummary: Boolean = false,
    /** Null until the stored value has loaded. */
    val onboardingSkipped: Boolean? = null,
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
            repository.preferencesStore.discoverOnboardingSkipped.collect { skipped ->
                _uiState.update { it.copy(onboardingSkipped = skipped) }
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
            val result = catalogClient.searchAll(query = trimmed)
            _uiState.update {
                it.copy(
                    catalogItems = result.items,
                    catalogRows = result.items.chunked(3),
                    statusNote = result.statusNote,
                    isSearching = false,
                )
            }
        }
    }

    fun setOnboardingSkipped(skipped: Boolean) {
        _uiState.update { it.copy(onboardingSkipped = skipped) }
        viewModelScope.launch {
            repository.preferencesStore.setDiscoverOnboardingSkipped(skipped)
        }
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
            ?: map[item.title.trim().lowercase(Locale.ROOT)]
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 340L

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

internal fun buildSmartBrowserSearchUrl(title: String, author: String? = null): String {
    val cleanQuery = listOfNotNull(
        title.trim().takeIf { it.isNotEmpty() },
        author?.trim()?.takeIf { it.isNotEmpty() },
    ).joinToString(" ")
    if (cleanQuery.isBlank()) return "https://standardebooks.org/ebooks"
    val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
    return "https://standardebooks.org/ebooks?query=$encoded"
}
