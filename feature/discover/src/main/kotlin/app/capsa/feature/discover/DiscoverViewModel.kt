package app.capsa.feature.discover

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.ui.graphics.vector.ImageVector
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

internal val DiscoverFilterOptions = listOf(
    "All",
    "Smart Browser",
    "Plugins",
    "OPDS & Servers",
)

internal data class SourceStripCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val category: String,
    val icon: ImageVector,
    val browserUrl: String? = null,
    val opensSources: Boolean = false,
)

internal val DefaultSourceStripCards = listOf(
    SourceStripCard(
        id = "standard_ebooks",
        title = "Standard Ebooks OPDS",
        subtitle = "Public domain EPUBs",
        badge = "OPDS",
        category = "OPDS & Servers",
        icon = Icons.AutoMirrored.Rounded.MenuBook,
        browserUrl = "https://standardebooks.org/ebooks",
    ),
    SourceStripCard(
        id = "local_saf",
        title = "Local SAF Folder",
        subtitle = "Device files · Security Gate",
        badge = "LOCAL",
        category = "OPDS & Servers",
        icon = Icons.Rounded.FolderOpen,
        opensSources = true,
    ),
    SourceStripCard(
        id = "self_hosted",
        title = "Kavita · Komga · Suwayomi",
        subtitle = "Connect personal servers",
        badge = "SERVER",
        category = "OPDS & Servers",
        icon = Icons.Rounded.Dns,
        opensSources = true,
    ),
    SourceStripCard(
        id = "quickjs_plugins",
        title = "QuickJS Plugins",
        subtitle = "Sandboxed · Allowlisted",
        badge = "PLUGIN",
        category = "Plugins",
        icon = Icons.Rounded.Extension,
        opensSources = true,
    ),
    SourceStripCard(
        id = "manage_sources",
        title = "+ Manage Sources",
        subtitle = "Add OPDS, folders & plugins",
        badge = "CLEAN",
        category = "All",
        icon = Icons.Rounded.Add,
        opensSources = true,
    ),
)

internal data class DiscoverUiState(
    val searchQuery: String = "",
    val selectedFilter: String = DiscoverFilterOptions.first(),
    val catalogItems: List<CatalogSearchItem> = emptyList(),
    val catalogRows: List<List<CatalogSearchItem>> = emptyList(),
    val filteredSources: List<SourceStripCard> = DefaultSourceStripCards,
    val existingWorkByKey: Map<String, Work> = emptyMap(),
    val wishlistCount: Int = 0,
    val isSearching: Boolean = false,
    val statusNote: String? = null,
    val selectedCatalogItem: CatalogSearchItem? = null,
)

internal class DiscoverViewModel(
    private val repository: CapsaRepository,
    private val catalogClient: PublicCatalogClient = PublicCatalogClient(),
) : ViewModel() {

    private val initialCatalog = catalogClient.featuredCatalog()
    private val _uiState = MutableStateFlow(
        DiscoverUiState(
            catalogItems = initialCatalog,
            catalogRows = initialCatalog.chunked(3),
        ),
    )
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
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
        val sources = filterSources(_uiState.value.selectedFilter, query)

        if (trimmed.isEmpty()) {
            val featured = catalogClient.featuredCatalog()
            _uiState.update {
                it.copy(
                    searchQuery = query,
                    filteredSources = sources,
                    catalogItems = featured,
                    catalogRows = featured.chunked(3),
                    isSearching = false,
                    statusNote = null,
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                searchQuery = query,
                filteredSources = sources,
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

    fun onSelectFilter(filter: String) {
        val sources = filterSources(filter, _uiState.value.searchQuery)
        _uiState.update {
            it.copy(
                selectedFilter = filter,
                filteredSources = sources,
            )
        }
    }

    fun onSelectCatalogItem(item: CatalogSearchItem?) {
        _uiState.update { it.copy(selectedCatalogItem = item) }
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

    private fun filterSources(
        selectedFilter: String,
        query: String,
    ): List<SourceStripCard> {
        val needle = query.trim()
        return DefaultSourceStripCards.filter { source ->
            matchesSourceFilter(source, selectedFilter) && matchesSourceQuery(source, needle)
        }
    }

    private fun matchesSourceFilter(
        source: SourceStripCard,
        selectedFilter: String,
    ): Boolean {
        if (selectedFilter == "All" || source.category == "All") return true
        return source.category == selectedFilter
    }

    private fun matchesSourceQuery(
        source: SourceStripCard,
        needle: String,
    ): Boolean {
        if (needle.isEmpty()) return true
        if (source.title.contains(needle, ignoreCase = true)) return true
        return source.subtitle.contains(needle, ignoreCase = true) ||
            source.badge.contains(needle, ignoreCase = true)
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
