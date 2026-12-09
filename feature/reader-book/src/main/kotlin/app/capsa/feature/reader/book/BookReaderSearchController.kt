package app.capsa.feature.reader.book

import app.capsa.core.model.BookSearchHit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class BookReaderSearchController(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<BookReaderUiState>,
    private val onDismissOverlays: () -> Unit,
    private val onNavigateToChapter: (Int) -> Unit,
) {
    private var searchJob: Job? = null

    fun open(initialQuery: String = "") {
        onDismissOverlays()
        uiState.update {
            it.copy(
                hudVisible = true,
                activeSheet = ReaderSheetMode.NONE,
                activeInlineNote = null,
                isSearchExpanded = true,
                searchQuery = initialQuery,
            )
        }
        if (initialQuery.trim().length >= MIN_SEARCH_QUERY_LEN) {
            updateQuery(initialQuery)
        }
    }

    fun close() {
        searchJob?.cancel()
        uiState.update {
            it.copy(
                isSearchExpanded = false,
                searchQuery = "",
                searchHits = emptyList(),
                isSearching = false,
            )
        }
    }

    fun cancelPending() {
        searchJob?.cancel()
    }

    fun updateQuery(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < MIN_SEARCH_QUERY_LEN) {
            uiState.update {
                it.copy(searchQuery = query, searchHits = emptyList(), isSearching = false)
            }
            return
        }
        uiState.update { it.copy(searchQuery = query, isSearching = true) }
        searchJob = scope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val hits = searchInBook(trimmed)
            uiState.update { it.copy(searchHits = hits, isSearching = false) }
        }
    }

    fun selectResult(chapterIndex: Int) {
        close()
        onNavigateToChapter(chapterIndex)
    }

    suspend fun searchInBook(query: String): List<BookSearchHit> {
        val engine = (uiState.value.activeContent as? ActiveBookContent.Epub)?.engine
        return engine?.search(query).orEmpty()
    }

    private companion object {
        const val MIN_SEARCH_QUERY_LEN = 2
        const val SEARCH_DEBOUNCE_MS = 160L
    }
}
