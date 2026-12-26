package app.capsa.feature.discover

import android.content.Context
import android.webkit.CookieManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.MediaType
import app.capsa.core.model.SourceType
import app.capsa.core.model.WorkSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class WebChapterUiState(
    /** The chapter on the open page, or null when it has none. */
    val found: WebChapter? = null,
    val isLoading: Boolean = false,
    val loadedPages: Int = 0,
    val error: String? = null,
    /** Set once a chapter is ready: its id, and whether it opens as one long strip. */
    val ready: Pair<String, Boolean>? = null,
)

/** [series] is the followed series the browser was opened for, if any. With [resume] its chapter opens by itself. */
internal class WebChapterViewModel(
    private val loader: WebChapterLoader,
    private val repository: CapsaRepository,
    private val series: String?,
    resume: Boolean,
) : ViewModel() {
    private val _uiState = MutableStateFlow(WebChapterUiState())
    val uiState: StateFlow<WebChapterUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    /** The series whose chapter still has to open by itself, and whether as one long strip. */
    private var toResume: Pair<WorkSource, Boolean>? = null

    init {
        if (series != null && resume) viewModelScope.launch { toResume = findChapterToResume(series) }
    }

    /** Null when the chapter was finished: the reader is here to go to the next one. */
    private suspend fun findChapterToResume(workId: String): Pair<WorkSource, Boolean>? {
        val work = repository.getWork(workId) ?: return null
        val source = repository.getSourcesForWork(workId).firstOrNull { it.sourceType == SourceType.WEB }
        val isFinished = repository.getChaptersForWork(workId).any { it.sourceId == source?.id && it.isRead }
        return source?.takeUnless { isFinished }?.let { it to (work.mediaType == MediaType.WEBTOON) }
    }

    fun onPageScanned(found: WebChapter?, isPageLoaded: Boolean, userAgent: String?) {
        val state = _uiState.value
        // A chapter being loaded stays as it was when it was tapped.
        if (state.isLoading) return
        if (state.found != found) {
            _uiState.update {
                it.copy(found = found, error = it.error.takeIf { state.found?.url == found?.url })
            }
        } else if (found != null && isPageLoaded) {
            // Two scans in a row found the same pages, so no more are on their way.
            resumeIfExpected(found, userAgent)
        }
    }

    private fun resumeIfExpected(found: WebChapter, userAgent: String?) {
        val (source, isStrip) = toResume ?: return
        if (findFollowedSeries(found, listOf(source), series) == null || !isSameChapter(found, source)) return
        read(isStrip, userAgent)
    }

    fun read(isStrip: Boolean, userAgent: String?) {
        val chapter = _uiState.value.found ?: return
        if (_uiState.value.isLoading) return
        toResume = null
        _uiState.update { it.copy(isLoading = true, loadedPages = 0, error = null) }
        loadJob = viewModelScope.launch {
            try {
                val workId = loader.load(chapter, userAgent, isStrip, openedFor = series) { count ->
                    _uiState.update { it.copy(loadedPages = maxOf(it.loadedPages, count)) }
                }
                _uiState.update { it.copy(isLoading = false, ready = workId to isStrip) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message ?: "This chapter could not be loaded.") }
            }
        }
    }

    fun cancel() {
        loadJob?.cancel()
        _uiState.update { it.copy(isLoading = false) }
    }

    fun onOpened() {
        _uiState.update { it.copy(ready = null) }
    }

    companion object {
        fun factory(
            context: Context,
            repository: CapsaRepository,
            series: String?,
            resume: Boolean,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val client = browserHttpClient { url ->
                        runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                    }
                    val loader = WebChapterLoader(context.applicationContext, client, WebSeriesStore(repository))
                    return WebChapterViewModel(loader, repository, series, resume) as T
                }
            }
    }
}
