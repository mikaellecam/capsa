package app.capsa.feature.reader.book

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.BookPageTurnAnimation
import app.capsa.core.model.BookProgressBarMode
import app.capsa.core.model.BookReaderPreferences
import app.capsa.feature.reader.book.dictionary.OfflineDictionaryManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class EbookReadingSettingsUiState(
    val preferences: BookReaderPreferences = BookReaderPreferences(),
    val installedDictionaryCount: Int = 0,
)

internal class EbookReadingSettingsViewModel(
    appContext: Context,
    private val repository: CapsaRepository,
) : ViewModel() {

    private val dictionaryManager = OfflineDictionaryManager(appContext)
    private val _uiState = MutableStateFlow(EbookReadingSettingsUiState())
    val uiState: StateFlow<EbookReadingSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.bookReaderPreferences.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
        refreshDictionaryCount()
    }

    fun refreshDictionaryCount() {
        viewModelScope.launch {
            val count = dictionaryManager.listPacks().size
            _uiState.update { it.copy(installedDictionaryCount = count) }
        }
    }

    fun setVolumeKeysTurnPages(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesStore.updateBookReader {
                it.copy(volumeKeysTurnPages = enabled)
            }
        }
    }

    fun setPageTurnAnimation(animation: BookPageTurnAnimation) {
        viewModelScope.launch {
            repository.preferencesStore.updateBookReader {
                it.copy(pageTurnAnimation = animation)
            }
        }
    }

    fun setProgressBarMode(mode: BookProgressBarMode) {
        viewModelScope.launch {
            repository.preferencesStore.updateBookReader {
                it.copy(progressBarMode = mode)
            }
        }
    }

    fun setTranslationTargetLanguage(code: String) {
        viewModelScope.launch {
            repository.preferencesStore.updateBookReader {
                it.copy(translationTargetLanguage = code)
            }
        }
    }

    fun setNightModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesStore.updateBookReader {
                it.copy(nightMode = it.nightMode.copy(enabled = enabled))
            }
        }
    }

    fun setNightModeWarmth(warmth: Float) {
        viewModelScope.launch {
            repository.preferencesStore.updateBookReader {
                it.copy(nightMode = it.nightMode.copy(warmth = warmth))
            }
        }
    }

    fun setNightModeScheduleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesStore.updateBookReader {
                it.copy(nightMode = it.nightMode.copy(scheduleEnabled = enabled))
            }
        }
    }

    fun setNightModeScheduleTimes(startMinutes: Int, endMinutes: Int) {
        viewModelScope.launch {
            repository.preferencesStore.updateBookReader {
                it.copy(
                    nightMode = it.nightMode.copy(
                        startMinutes = startMinutes,
                        endMinutes = endMinutes,
                    ),
                )
            }
        }
    }

    override fun onCleared() {
        dictionaryManager.close()
        super.onCleared()
    }

    companion object {
        fun provideFactory(
            appContext: Context,
            repository: CapsaRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                EbookReadingSettingsViewModel(appContext.applicationContext, repository) as T
        }
    }
}
