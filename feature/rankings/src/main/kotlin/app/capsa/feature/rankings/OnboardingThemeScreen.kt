package app.capsa.feature.rankings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.CapsaTheme
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.fonts.CapsaFontManager
import app.capsa.core.designsystem.fonts.CapsaFontPickerSheet
import app.capsa.core.designsystem.fonts.FontPickerMode
import app.capsa.core.model.AccentPreset
import app.capsa.feature.rankings.components.AccentPresetsGrid
import app.capsa.feature.rankings.components.AppFontSelectorCard
import app.capsa.feature.rankings.components.BaseSurfaceSelector
import app.capsa.feature.rankings.components.CustomHueCard
import app.capsa.feature.rankings.components.SurfaceTintCard
import app.capsa.feature.rankings.components.ThemeLivePreviewCard
import app.capsa.feature.rankings.components.ThemeStudioBottomBar
import app.capsa.feature.rankings.components.ThemeStudioHeader

@Composable
fun OnboardingThemeScreen(
    repository: CapsaRepository,
    isOnboarding: Boolean,
    onDone: () -> Unit,
) {
    val viewModelKey = if (isOnboarding) "theme_studio_onboarding" else "theme_studio_settings"
    val viewModel: ThemeStudioViewModel = viewModel(
        key = viewModelKey,
        factory = remember(repository) { ThemeStudioViewModel.factory(repository) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val draft = uiState.draft
    val context = LocalContext.current
    val fontManager = remember(context) { CapsaFontManager.getInstance(context) }
    val installedFonts by fontManager.installedFonts.collectAsStateWithLifecycle()
    var showFontPicker by remember { mutableStateOf(false) }

    CapsaTheme(preferences = draft) {
        val colors = LocalCapsaColors.current

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
        ) {
            ThemeStudioHeader(
                isOnboarding = isOnboarding,
                onBack = onDone,
                onSkip = { viewModel.skipOnboarding(onDone) },
            )

            HorizontalDivider(color = colors.border.copy(alpha = 0.7f), thickness = 1.dp)

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item(key = "live_preview") {
                    ThemeLivePreviewCard(draft = draft)
                }

                item(key = "base_mode") {
                    BaseSurfaceSelector(
                        selectedMode = draft.baseMode,
                        onSelectMode = viewModel::selectBaseMode,
                    )
                }

                item(key = "accent_presets") {
                    AccentPresetsGrid(
                        draft = draft,
                        onSelectPreset = viewModel::selectAccentPreset,
                    )
                }

                item(key = "custom_hue") {
                    val isCustomSelected = !draft.useMaterialYou &&
                        draft.accentPreset == AccentPreset.CUSTOM
                    CustomHueCard(
                        isCustomSelected = isCustomSelected,
                        customHue = uiState.customHue,
                        customHueArgb = uiState.customHueArgb,
                        customHueHex = uiState.customHueHex,
                        onHueChange = viewModel::updateCustomHue,
                    )
                }

                item(key = "surface_tint") {
                    val isMono = !draft.useMaterialYou &&
                        draft.accentPreset == AccentPreset.PURE_MONO
                    SurfaceTintCard(
                        tintStrength = draft.surfaceTintStrength,
                        isMono = isMono,
                        onTintChange = viewModel::updateSurfaceTint,
                    )
                }

                item(key = "app_font") {
                    val currentFontName = remember(draft.appFontId, installedFonts) {
                        fontManager.resolveDisplayName(draft.appFontId)
                    }
                    AppFontSelectorCard(
                        currentFontName = currentFontName,
                        installedCount = installedFonts.size,
                        onOpenFontPicker = { showFontPicker = true },
                    )
                }
            }

            ThemeStudioBottomBar(
                isOnboarding = isOnboarding,
                onSave = { viewModel.saveTheme(onDone) },
            )
        }

        if (showFontPicker) {
            CapsaFontPickerSheet(
                selectedFontId = draft.appFontId,
                mode = FontPickerMode.APP_UI,
                onSelectFont = { fontId ->
                    viewModel.selectAppFont(fontId)
                },
                onDismiss = { showFontPicker = false },
            )
        }
    }
}
