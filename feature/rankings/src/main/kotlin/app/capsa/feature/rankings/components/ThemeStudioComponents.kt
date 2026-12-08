package app.capsa.feature.rankings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.AccentPreset
import app.capsa.core.model.BaseThemeMode
import app.capsa.core.model.ThemePreferences
import app.capsa.feature.rankings.StudioAccentPresets

private val SwatchColorMap = mapOf(
    AccentPreset.PURE_MONO to (Color(0xFF111113) to Color(0xFFFFFFFF)),
    AccentPreset.WARM_AMBER to (Color(0xFF9A6F26) to Color(0xFFD4AF6A)),
    AccentPreset.LINEAR_INDIGO to (Color(0xFF4F46E5) to Color(0xFF818CF8)),
    AccentPreset.ROMAN_CRIMSON to (Color(0xFFB9382E) to Color(0xFFE06C62)),
    AccentPreset.MUTED_SAGE to (Color(0xFF3D6B51) to Color(0xFF7FA68E)),
    AccentPreset.MATERIAL_YOU to (Color(0xFF2B5EA7) to Color(0xFFA6C8FF)),
)

@Composable
internal fun ThemeStudioHeader(
    isOnboarding: Boolean,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (!isOnboarding) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.onBackground,
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(4.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isOnboarding) "Welcome to Capsa" else "Theme Studio",
                    color = colors.onBackground,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = if (isOnboarding) {
                        "Set your reading surface, accent & calm tint"
                    } else {
                        "Linear-minimal theme & monochrome controls"
                    },
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        if (isOnboarding) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onSkip)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "Skip",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
internal fun AppFontSelectorCard(
    currentFontName: String,
    installedCount: Int,
    onOpenFontPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "APP TYPOGRAPHY",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surface)
                .border(1.dp, colors.border, shape)
                .clickable(onClick = onOpenFontPicker)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceHigh)
                    .border(0.75.dp, colors.border, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.FontDownload,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = currentFontName,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (installedCount > 0) {
                        "$installedCount downloaded · Download more or import .ttf/.otf"
                    } else {
                        "Download Inter, Comic Neue & 1,600+ fonts or import .ttf/.otf"
                    },
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Choose app font",
                tint = colors.muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun BaseSurfaceSelector(
    selectedMode: BaseThemeMode,
    onSelectMode: (BaseThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val modes = listOf(
        BaseThemeMode.DARK to "Dark",
        BaseThemeMode.AMOLED to "AMOLED",
        BaseThemeMode.LIGHT to "Light",
    )
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "BASE SURFACE",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            modes.forEach { (mode, label) ->
                val selected = selectedMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) colors.accent else Color.Transparent)
                        .clickable { onSelectMode(mode) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) colors.onAccent else colors.muted,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AccentPresetsGrid(
    draft: ThemePreferences,
    onSelectPreset: (AccentPreset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val isLightMode = draft.baseMode == BaseThemeMode.LIGHT
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ACCENT PRESET",
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = if (draft.useMaterialYou) "Dynamic" else draft.accentPreset.label,
                color = colors.onSurface,
                style = MaterialTheme.typography.labelSmall,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StudioAccentPresets.chunked(3).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowPresets.forEach { preset ->
                        AccentSwatchButton(
                            preset = preset,
                            isLightMode = isLightMode,
                            selected = isPresetSelected(draft, preset),
                            onClick = { onSelectPreset(preset) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccentSwatchButton(
    preset: AccentPreset,
    isLightMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val swatchColor = resolveSwatchColor(preset, isLightMode, colors.accent)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) colors.surfaceHigh else colors.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(swatchColor)
                .border(1.dp, colors.borderStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            SwatchGlyph(preset = preset, isLightMode = isLightMode, selected = selected)
        }
        Text(
            text = preset.label,
            color = if (selected) colors.onSurface else colors.muted,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.SansSerif,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 11.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SwatchGlyph(
    preset: AccentPreset,
    isLightMode: Boolean,
    selected: Boolean,
) {
    val darkCheck = preset == AccentPreset.PURE_MONO && !isLightMode
    when {
        selected -> Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = "Selected",
            tint = if (darkCheck) Color(0xFF09090B) else Color.White,
            modifier = Modifier.size(14.dp),
        )
        preset == AccentPreset.MATERIAL_YOU -> Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = Color(0xFF09090B),
            modifier = Modifier.size(13.dp),
        )
    }
}

private fun isPresetSelected(draft: ThemePreferences, preset: AccentPreset): Boolean =
    if (preset == AccentPreset.MATERIAL_YOU) {
        draft.useMaterialYou || draft.accentPreset == AccentPreset.MATERIAL_YOU
    } else {
        !draft.useMaterialYou && draft.accentPreset == preset
    }

private fun resolveSwatchColor(
    preset: AccentPreset,
    isLightMode: Boolean,
    fallback: Color,
): Color {
    val pair = SwatchColorMap[preset] ?: return fallback
    return if (isLightMode) pair.first else pair.second
}
