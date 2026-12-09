package app.capsa.feature.reader.book

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.ReaderStatusBarConfig
import app.capsa.core.model.ReaderStatusBarItem
import app.capsa.core.model.ReaderStatusBarSlot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ReaderStatusBarSettingsUiState(
    val config: ReaderStatusBarConfig = ReaderStatusBarConfig(),
    val selectedSlot: ReaderStatusBarSlot = ReaderStatusBarSlot.LEFT,
)

internal class ReaderStatusBarSettingsViewModel(
    private val repository: CapsaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderStatusBarSettingsUiState())
    val uiState: StateFlow<ReaderStatusBarSettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.bookReaderPreferences.collect { prefs ->
                _uiState.update { it.copy(config = prefs.statusBar) }
            }
        }
    }

    fun selectSlot(slot: ReaderStatusBarSlot) {
        _uiState.update { it.copy(selectedSlot = slot) }
    }

    fun setEnabled(enabled: Boolean) {
        updateConfig { it.copy(enabled = enabled) }
    }

    fun applyPreset(config: ReaderStatusBarConfig) {
        updateConfig { config }
    }

    fun resetToDefault() {
        updateConfig { ReaderStatusBarConfig() }
    }

    fun addItemToSelectedSlot(item: ReaderStatusBarItem) {
        val slot = _uiState.value.selectedSlot
        updateConfig { current ->
            val targetItems = current.itemsFor(slot)
            if (item in targetItems) {
                current
            } else {
                // Move cleanly if already placed in another slot so there are no duplicates.
                val cleaned = ReaderStatusBarConfig(
                    enabled = true,
                    leftItems = current.leftItems.filterNot { it == item },
                    centerItems = current.centerItems.filterNot { it == item },
                    rightItems = current.rightItems.filterNot { it == item },
                )
                cleaned.withSlotItems(slot, cleaned.itemsFor(slot) + item)
            }
        }
    }

    fun removeItem(slot: ReaderStatusBarSlot, item: ReaderStatusBarItem) {
        updateConfig { current ->
            current.withSlotItems(slot, current.itemsFor(slot).filterNot { it == item })
        }
    }

    fun moveItemWithinSlot(slot: ReaderStatusBarSlot, index: Int, delta: Int) {
        updateConfig { current ->
            val list = current.itemsFor(slot).toMutableList()
            val targetIndex = index + delta
            if (index !in list.indices || targetIndex !in list.indices) return@updateConfig current
            val moved = list.removeAt(index)
            list.add(targetIndex, moved)
            current.withSlotItems(slot, list)
        }
    }

    fun moveItemToSlot(
        fromSlot: ReaderStatusBarSlot,
        toSlot: ReaderStatusBarSlot,
        item: ReaderStatusBarItem,
    ) {
        if (fromSlot == toSlot) return
        updateConfig { current ->
            val withoutFrom = current.withSlotItems(
                fromSlot,
                current.itemsFor(fromSlot).filterNot { it == item },
            )
            val destination = withoutFrom.itemsFor(toSlot).filterNot { it == item } + item
            withoutFrom.withSlotItems(toSlot, destination)
        }
    }

    private fun updateConfig(transform: (ReaderStatusBarConfig) -> ReaderStatusBarConfig) {
        viewModelScope.launch {
            repository.preferencesStore.updateBookReader { prefs ->
                prefs.copy(statusBar = transform(prefs.statusBar))
            }
        }
    }

    companion object {
        fun provideFactory(
            repository: CapsaRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                ReaderStatusBarSettingsViewModel(repository) as T
        }
    }
}
