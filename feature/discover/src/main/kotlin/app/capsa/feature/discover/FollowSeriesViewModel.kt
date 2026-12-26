package app.capsa.feature.discover

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.CatalogSearchItem
import app.capsa.core.model.Work
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class FollowSeriesUiState(
    /** The series name read from the page, which the user can correct. Also what is searched. */
    val title: String = "",
    val chapterLabel: String = "",
    val siteCover: String? = null,
    val isSearching: Boolean = false,
    val results: List<CatalogSearchItem> = emptyList(),
    val message: String? = null,
    val isSaving: Boolean = false,
    /** Set once the series is in the library. */
    val followed: Work? = null,
)

internal class FollowSeriesViewModel(
    private val onlineWorkId: String,
    private val repository: CapsaRepository,
    private val coversDir: File,
    private val catalog: PublicCatalogClient = PublicCatalogClient(),
) : ViewModel() {
    private val store = WebSeriesStore(repository)
    private val _uiState = MutableStateFlow(FollowSeriesUiState())
    val uiState: StateFlow<FollowSeriesUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            val work = repository.online.getWork(onlineWorkId)
            if (work == null) {
                _uiState.update { it.copy(message = CHAPTER_GONE) }
            } else {
                _uiState.update {
                    it.copy(
                        title = work.title,
                        chapterLabel = work.currentChapterLabel.orEmpty(),
                        siteCover = work.coverLocalPath,
                    )
                }
                search()
            }
        }
    }

    fun onTitleChange(title: String) {
        _uiState.update { it.copy(title = title) }
    }

    fun search() {
        val query = _uiState.value.title.trim()
        if (query.isEmpty()) return
        searchJob?.cancel()
        _uiState.update { it.copy(isSearching = true, message = null) }
        searchJob = viewModelScope.launch {
            try {
                val results = catalog.searchAniList(query)
                val message = if (results.isEmpty()) "AniList has no series by that name." else null
                _uiState.update { it.copy(isSearching = false, results = results, message = message) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isSearching = false, results = emptyList(), message = "AniList could not be reached.")
                }
            }
        }
    }

    /** Without a [match] the series is saved under the title typed, with the picture from the site. */
    fun follow(match: CatalogSearchItem?) {
        val title = _uiState.value.title.trim()
        if (_uiState.value.isSaving || (match == null && title.isEmpty())) return
        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val work = withContext(Dispatchers.IO) { store.follow(onlineWorkId, title, match, coversDir) }
                ?.let { repository.getWork(it) }
            _uiState.update {
                it.copy(isSaving = false, followed = work, message = if (work == null) CHAPTER_GONE else it.message)
            }
        }
    }

    companion object {
        private const val CHAPTER_GONE = "This chapter is no longer open. Open it again from the website to follow it."

        fun factory(context: Context, onlineWorkId: String, repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    FollowSeriesViewModel(onlineWorkId, repository, File(context.filesDir, "covers")) as T
            }
    }
}
