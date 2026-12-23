package app.capsa.feature.rankings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.AccentPreset
import app.capsa.core.model.BaseThemeMode
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class ProfileUiState(
    val libraryCount: Int = 0,
    val wishlistCount: Int = 0,
    val metrics: ReadingMetricsSummary = ReadingMetricsSummary(),
    val themeSubtitle: String = "Dark · Pure Monochrome",
    val statsSubtitle: String = "0 sessions · 0m (90d)",
    val useMaterialYou: Boolean = false,
    val showAboutDialog: Boolean = false,
)

internal class ProfileViewModel(
    private val repository: CapsaRepository,
) : ViewModel() {

    private val showAboutDialog = MutableStateFlow(false)

    val uiState: StateFlow<ProfileUiState> = combine(
        repository.observeAllWorks(),
        repository.observeWorkIdsWithFile(),
        repository.observeReadingSessions(),
        repository.themePreferences,
        showAboutDialog,
    ) { works, workIdsWithFile, sessions, themePrefs, aboutVisible ->
        val libraryCount = works.count { it.isInLibrary(workIdsWithFile) }
        val wishlistCount = works.count { it.status == ReadingStatus.PLAN_TO_READ }
        val metrics = computeReadingMetrics(sessions, works, windowDays = 91)
        val duration = formatDurationMinutes(metrics.totalMinutes)
        ProfileUiState(
            libraryCount = libraryCount,
            wishlistCount = wishlistCount,
            metrics = metrics,
            themeSubtitle = buildThemeSubtitle(themePrefs),
            statsSubtitle = "${metrics.totalSessions} sessions · $duration (90d)",
            useMaterialYou = themePrefs.useMaterialYou,
            showAboutDialog = aboutVisible,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ProfileUiState(),
    )

    fun setMaterialYouEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesStore.updateTheme { current ->
                current.copy(
                    useMaterialYou = enabled,
                    accentPreset = when {
                        enabled -> AccentPreset.MATERIAL_YOU
                        current.accentPreset == AccentPreset.MATERIAL_YOU -> AccentPreset.PURE_MONO
                        else -> current.accentPreset
                    },
                )
            }
        }
    }

    fun openAboutDialog() {
        showAboutDialog.value = true
    }

    fun dismissAboutDialog() {
        showAboutDialog.value = false
    }

    private fun buildThemeSubtitle(themePrefs: ThemePreferences): String {
        val modeLabel = when (themePrefs.baseMode) {
            BaseThemeMode.DARK -> "Dark"
            BaseThemeMode.AMOLED -> "AMOLED"
            BaseThemeMode.LIGHT -> "Light"
        }
        val accentLabel = if (themePrefs.useMaterialYou) {
            "Material You"
        } else {
            themePrefs.accentPreset.label
        }
        return "$modeLabel · $accentLabel"
    }

    companion object {
        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ProfileViewModel(repository) as T
            }
    }
}
