package app.capsa.feature.discover

import android.content.Context
import android.webkit.CookieManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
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

internal class WebChapterViewModel(private val loader: WebChapterLoader) : ViewModel() {
    private val _uiState = MutableStateFlow(WebChapterUiState())
    val uiState: StateFlow<WebChapterUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    fun onPageScanned(found: WebChapter?) {
        _uiState.update { state ->
            // A chapter being loaded stays as it was when it was tapped.
            if (state.isLoading || state.found == found) return
            state.copy(found = found, error = state.error.takeIf { state.found?.url == found?.url })
        }
    }

    fun read(isStrip: Boolean, userAgent: String?) {
        val chapter = _uiState.value.found ?: return
        if (_uiState.value.isLoading) return
        _uiState.update { it.copy(isLoading = true, loadedPages = 0, error = null) }
        loadJob = viewModelScope.launch {
            try {
                val workId = loader.load(chapter, userAgent, isStrip) { count ->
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
        fun factory(context: Context, repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val client = browserHttpClient { url ->
                        runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                    }
                    val loader = WebChapterLoader(context.applicationContext, client, repository.online)
                    return WebChapterViewModel(loader) as T
                }
            }
    }
}
