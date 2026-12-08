package app.capsa.feature.rankings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.AccentPreset
import app.capsa.core.model.BaseThemeMode
import app.capsa.core.model.ThemePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import android.graphics.Color as AndroidColor

internal val StudioAccentPresets = listOf(
    AccentPreset.PURE_MONO,
    AccentPreset.WARM_AMBER,
    AccentPreset.LINEAR_INDIGO,
    AccentPreset.ROMAN_CRIMSON,
    AccentPreset.MUTED_SAGE,
    AccentPreset.MATERIAL_YOU,
)

internal data class ThemeStudioUiState(
    val draft: ThemePreferences = ThemePreferences(),
    val customHue: Float = 225f,
    val customHueArgb: Long = hueToCalibratedArgb(225f, isLightMode = false),
    val customHueHex: String = formatArgbHex(hueToCalibratedArgb(225f, isLightMode = false)),
)

internal class ThemeStudioViewModel(
    private val repository: CapsaRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ThemeStudioUiState())
    val uiState: StateFlow<ThemeStudioUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val loaded = repository.themePreferences.first()
            val hue = argbToHue(loaded.customAccentArgb)
            val argb = hueToCalibratedArgb(hue, loaded.baseMode == BaseThemeMode.LIGHT)
            _uiState.value = ThemeStudioUiState(
                draft = loaded,
                customHue = hue,
                customHueArgb = argb,
                customHueHex = formatArgbHex(argb),
            )
        }
    }

    fun selectBaseMode(mode: BaseThemeMode) {
        _uiState.update { state ->
            val isLight = mode == BaseThemeMode.LIGHT
            val calibratedArgb = hueToCalibratedArgb(state.customHue, isLight)
            val updatedCustom = if (state.draft.accentPreset == AccentPreset.CUSTOM) {
                calibratedArgb
            } else {
                state.draft.customAccentArgb
            }
            state.copy(
                draft = state.draft.copy(
                    baseMode = mode,
                    customAccentArgb = updatedCustom,
                ),
                customHueArgb = calibratedArgb,
                customHueHex = formatArgbHex(calibratedArgb),
            )
        }
    }

    fun selectAccentPreset(preset: AccentPreset) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(
                    accentPreset = preset,
                    useMaterialYou = preset == AccentPreset.MATERIAL_YOU,
                ),
            )
        }
    }

    fun updateCustomHue(hue: Float) {
        _uiState.update { state ->
            val argb = hueToCalibratedArgb(hue, state.draft.baseMode == BaseThemeMode.LIGHT)
            state.copy(
                draft = state.draft.copy(
                    accentPreset = AccentPreset.CUSTOM,
                    useMaterialYou = false,
                    customAccentArgb = argb,
                ),
                customHue = hue,
                customHueArgb = argb,
                customHueHex = formatArgbHex(argb),
            )
        }
    }

    fun updateSurfaceTint(strength: Float) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(surfaceTintStrength = strength.coerceIn(0f, 0.15f)),
            )
        }
    }

    fun selectAppFont(fontId: String) {
        _uiState.update { state ->
            state.copy(
                draft = state.draft.copy(appFontId = fontId),
            )
        }
    }

    fun skipOnboarding(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.preferencesStore.updateTheme { it.copy(hasCompletedOnboarding = true) }
            onDone()
        }
    }

    fun saveTheme(onDone: () -> Unit) {
        val toSave = _uiState.value.draft.copy(hasCompletedOnboarding = true)
        viewModelScope.launch {
            repository.preferencesStore.updateTheme(toSave)
            onDone()
        }
    }

    companion object {
        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ThemeStudioViewModel(repository) as T
            }
    }
}

private fun hueToCalibratedArgb(hue: Float, isLightMode: Boolean): Long {
    val saturation = if (isLightMode) 0.68f else 0.56f
    val value = if (isLightMode) 0.58f else 0.92f
    val intColor = AndroidColor.HSVToColor(floatArrayOf(hue.coerceIn(0f, 360f), saturation, value))
    return intColor.toLong() and 0xFFFFFFFFL
}

private fun argbToHue(argb: Long): Float {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(argb.toInt(), hsv)
    return if (hsv[1] < 0.05f) 225f else hsv[0]
}

private fun formatArgbHex(argb: Long): String =
    String.format(Locale.ROOT, "#%06X", argb and 0xFFFFFFL)
