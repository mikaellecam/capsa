package app.capsa.feature.reader.book

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.feature.reader.book.dictionary.CatalogDictionaryPack
import app.capsa.feature.reader.book.dictionary.DictionaryPackKind
import app.capsa.feature.reader.book.dictionary.InstalledDictionaryPack
import app.capsa.feature.reader.book.dictionary.OfflineDictionaryManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class OfflineDictionariesUiState(
    val installedPacks: List<InstalledDictionaryPack> = emptyList(),
    val downloadingPackId: String? = null,
    val downloadProgress: Float = 0f,
    val filterQuery: String = "",
    val selectedKind: DictionaryPackKind? = null,
    val feedbackMessage: String? = null,
)

internal class OfflineDictionariesViewModel(
    private val appContext: Context,
) : ViewModel() {

    private val manager = OfflineDictionaryManager(appContext)
    private val _uiState = MutableStateFlow(OfflineDictionariesUiState())
    val uiState: StateFlow<OfflineDictionariesUiState> = _uiState.asStateFlow()

    private var feedbackJob: Job? = null

    init {
        refreshPacks()
    }

    fun setFilterQuery(query: String) {
        _uiState.update { it.copy(filterQuery = query) }
    }

    fun setSelectedKind(kind: DictionaryPackKind?) {
        _uiState.update { it.copy(selectedKind = kind) }
    }

    fun downloadCatalogPack(pack: CatalogDictionaryPack) {
        if (_uiState.value.downloadingPackId != null) return
        _uiState.update { it.copy(downloadingPackId = pack.id, downloadProgress = 0f) }
        viewModelScope.launch {
            val result = manager.installFromCatalogPack(pack) { progress ->
                _uiState.update { it.copy(downloadProgress = progress) }
            }
            _uiState.update { it.copy(downloadingPackId = null, downloadProgress = 0f) }
            result.onSuccess { installed ->
                refreshPacks()
                showFeedback("Installed ${pack.title} (${installed.wordCount} entries)")
            }.onFailure { err ->
                showFeedback(err.message ?: "Could not download ${pack.title}")
            }
        }
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val result = manager.importFromUris(appContext, uris)
            result.onSuccess { pack ->
                refreshPacks()
                showFeedback("Imported ${pack.name} (${pack.wordCount} entries)")
            }.onFailure { err ->
                showFeedback(err.message ?: "Could not import StarDict pack")
            }
        }
    }

    fun deletePack(packId: String) {
        viewModelScope.launch {
            manager.deletePack(packId)
            refreshPacks()
            showFeedback("Dictionary removed")
        }
    }

    override fun onCleared() {
        manager.close()
        super.onCleared()
    }

    private fun refreshPacks() {
        viewModelScope.launch {
            val packs = manager.listPacks()
            _uiState.update { it.copy(installedPacks = packs) }
        }
    }

    private fun showFeedback(message: String) {
        feedbackJob?.cancel()
        _uiState.update { it.copy(feedbackMessage = message) }
        feedbackJob = viewModelScope.launch {
            delay(FEEDBACK_DURATION_MS)
            _uiState.update { it.copy(feedbackMessage = null) }
        }
    }

    companion object {
        private const val FEEDBACK_DURATION_MS = 2800L

        fun provideFactory(appContext: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    OfflineDictionariesViewModel(appContext.applicationContext) as T
            }
    }
}
