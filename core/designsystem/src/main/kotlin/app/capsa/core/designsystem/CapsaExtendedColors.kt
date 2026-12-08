package app.capsa.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import app.capsa.core.model.AccentPreset
import app.capsa.core.model.BaseThemeMode
import app.capsa.core.model.ThemePreferences

@Immutable
data class CapsaExtendedColors(
    val background: Color,
    val readerCanvas: Color,
    val surface: Color,
    val surfaceLow: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val onBackground: Color,
    val onSurface: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val border: Color,
    val borderStrong: Color,
    val verified: Color,
    val sanitized: Color,
    val blocked: Color,
    val isDark: Boolean,
    val heatmapSteps: List<Color>,
)

private data class BaseSurfacePalette(
    val background: Color,
    val readerCanvas: Color,
    val surfaceLow: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val onBackground: Color,
    val onSurface: Color,
    val muted: Color,
    val border: Color,
    val borderStrong: Color,
)

private val PureMonoDarkHeatmapSteps = listOf(
    Color(0xFF1C1C20),
    Color(0xFF3F3F46),
    Color(0xFF71717A),
    Color(0xFFD4D4D8),
    Color(0xFFFFFFFF),
)

private val PureMonoLightHeatmapSteps = listOf(
    Color(0xFFEAEAEF),
    Color(0xFFC8C8D0),
    Color(0xFF92929D),
    Color(0xFF52525B),
    Color(0xFF111113),
)

private val DarkBasePalette = BaseSurfacePalette(
    background = Color(0xFF09090B),
    readerCanvas = Color(0xFF050506),
    surfaceLow = Color(0xFF0C0C0E),
    surface = Color(0xFF141416),
    surfaceHigh = Color(0xFF1C1C20),
    surfaceHighest = Color(0xFF242429),
    onBackground = Color(0xFFFAFAFA),
    onSurface = Color(0xFFFAFAFA),
    muted = Color(0xFF8A8A94),
    border = Color(0xFF232328),
    borderStrong = Color(0xFF3F3F46),
)

private val AmoledBasePalette = BaseSurfacePalette(
    background = Color(0xFF000000),
    readerCanvas = Color(0xFF000000),
    surfaceLow = Color(0xFF070709),
    surface = Color(0xFF0D0D10),
    surfaceHigh = Color(0xFF16161A),
    surfaceHighest = Color(0xFF202026),
    onBackground = Color(0xFFFAFAFA),
    onSurface = Color(0xFFFAFAFA),
    muted = Color(0xFF8A8A94),
    border = Color(0xFF1E1E24),
    borderStrong = Color(0xFF383840),
)

private val LightBasePalette = BaseSurfacePalette(
    background = Color(0xFFFAFAFB),
    readerCanvas = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFF3F3F6),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFEEEEF2),
    surfaceHighest = Color(0xFFE4E4EA),
    onBackground = Color(0xFF111113),
    onSurface = Color(0xFF111113),
    muted = Color(0xFF6B6B76),
    border = Color(0xFFE4E4E9),
    borderStrong = Color(0xFFC8C8D2),
)

private val AccentPresetColors: Map<AccentPreset, Pair<Color, Color>> = mapOf(
    AccentPreset.PURE_MONO to (Color(0xFFFFFFFF) to Color(0xFF111113)),
    AccentPreset.WARM_AMBER to (Color(0xFFD4AF6A) to Color(0xFF9A6F26)),
    AccentPreset.LINEAR_INDIGO to (Color(0xFF818CF8) to Color(0xFF4F46E5)),
    AccentPreset.ROMAN_CRIMSON to (Color(0xFFE06C62) to Color(0xFFB9382E)),
    AccentPreset.MUTED_SAGE to (Color(0xFF7FA68E) to Color(0xFF3D6B51)),
    AccentPreset.MATERIAL_YOU to (Color(0xFFA6C8FF) to Color(0xFF2B5EA7)),
)

private val DefaultDarkCapsaColors = CapsaExtendedColors(
    background = DarkBasePalette.background,
    readerCanvas = DarkBasePalette.readerCanvas,
    surface = DarkBasePalette.surface,
    surfaceLow = DarkBasePalette.surfaceLow,
    surfaceHigh = DarkBasePalette.surfaceHigh,
    surfaceHighest = DarkBasePalette.surfaceHighest,
    onBackground = DarkBasePalette.onBackground,
    onSurface = DarkBasePalette.onSurface,
    muted = DarkBasePalette.muted,
    accent = Color(0xFFFFFFFF),
    onAccent = Color(0xFF09090B),
    border = DarkBasePalette.border,
    borderStrong = DarkBasePalette.borderStrong,
    verified = Color(0xFF4ADE80),
    sanitized = Color(0xFFFACC15),
    blocked = Color(0xFFF87171),
    isDark = true,
    heatmapSteps = PureMonoDarkHeatmapSteps,
)

val LocalCapsaColors = staticCompositionLocalOf<CapsaExtendedColors> {
    DefaultDarkCapsaColors
}

internal fun buildCapsaExtendedColors(
    preferences: ThemePreferences,
    dynamicAccent: Color?,
): CapsaExtendedColors {
    val isDark = preferences.baseMode != BaseThemeMode.LIGHT
    val isAmoled = preferences.baseMode == BaseThemeMode.AMOLED
    val isPureMono = dynamicAccent == null && preferences.accentPreset == AccentPreset.PURE_MONO
    val tintStrength = if (isPureMono) 0f else preferences.surfaceTintStrength.coerceIn(0f, 0.15f)

    val accent = resolveAccentColor(
        preferences = preferences,
        dynamicAccent = dynamicAccent,
        isDark = isDark,
    )
    val onAccent = if (accent.luminance() > 0.45f) Color(0xFF09090B) else Color(0xFFFAFAFA)
    val base = resolveBasePalette(preferences.baseMode)

    val surface = base.surface.applySurfaceTint(accent, tintStrength, 0.80f)
    val surfaceHigh = base.surfaceHigh.applySurfaceTint(accent, tintStrength, 1.00f)

    return CapsaExtendedColors(
        background = if (isAmoled) base.background else base.background.applySurfaceTint(accent, tintStrength, 0.45f),
        readerCanvas = if (isAmoled) {
            base.readerCanvas
        } else {
            base.readerCanvas.applySurfaceTint(accent, tintStrength, 0.25f)
        },
        surface = surface,
        surfaceLow = base.surfaceLow.applySurfaceTint(accent, tintStrength, 0.60f),
        surfaceHigh = surfaceHigh,
        surfaceHighest = base.surfaceHighest.applySurfaceTint(accent, tintStrength, 1.10f),
        onBackground = base.onBackground,
        onSurface = base.onSurface,
        muted = base.muted,
        accent = accent,
        onAccent = onAccent,
        border = base.border.applySurfaceTint(accent, tintStrength, 0.85f),
        borderStrong = base.borderStrong.applySurfaceTint(accent, tintStrength, 1.00f),
        verified = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D),
        sanitized = if (isDark) Color(0xFFFACC15) else Color(0xFFB45309),
        blocked = if (isDark) Color(0xFFF87171) else Color(0xFFDC2626),
        isDark = isDark,
        heatmapSteps = buildHeatmapSteps(
            isDark = isDark,
            isPureMono = isPureMono,
            accent = accent,
            surface = surface,
            surfaceHigh = surfaceHigh,
        ),
    )
}

private fun resolveBasePalette(baseMode: BaseThemeMode): BaseSurfacePalette = when (baseMode) {
    BaseThemeMode.DARK -> DarkBasePalette
    BaseThemeMode.AMOLED -> AmoledBasePalette
    BaseThemeMode.LIGHT -> LightBasePalette
}

private fun resolveAccentColor(
    preferences: ThemePreferences,
    dynamicAccent: Color?,
    isDark: Boolean,
): Color {
    if (dynamicAccent != null) return dynamicAccent
    if (preferences.accentPreset == AccentPreset.CUSTOM) {
        return Color(preferences.customAccentArgb or 0xFF000000L)
    }
    val (darkColor, lightColor) = AccentPresetColors[preferences.accentPreset]
        ?: (Color(0xFFFFFFFF) to Color(0xFF111113))
    return if (isDark) darkColor else lightColor
}

private fun Color.applySurfaceTint(
    accent: Color,
    tintStrength: Float,
    scale: Float,
): Color {
    val fraction = (tintStrength * scale).coerceIn(0f, 0.18f)
    return if (fraction <= 0f) this else lerp(this, accent, fraction)
}

private fun buildHeatmapSteps(
    isDark: Boolean,
    isPureMono: Boolean,
    accent: Color,
    surface: Color,
    surfaceHigh: Color,
): List<Color> {
    if (isPureMono) {
        return if (isDark) PureMonoDarkHeatmapSteps else PureMonoLightHeatmapSteps
    }
    return listOf(
        accent.copy(alpha = 0.05f).compositeOver(surfaceHigh),
        accent.copy(alpha = 0.24f).compositeOver(surface),
        accent.copy(alpha = 0.48f).compositeOver(surface),
        accent.copy(alpha = 0.74f).compositeOver(surface),
        accent,
    )
}

internal fun CapsaExtendedColors.toMaterialColorScheme(): ColorScheme {
    val primaryContainer = accent.copy(alpha = if (isDark) 0.18f else 0.14f).compositeOver(surfaceHigh)
    val errorContainer = blocked.copy(alpha = if (isDark) 0.20f else 0.12f).compositeOver(surface)

    return if (isDark) {
        toDarkMaterialColorScheme(primaryContainer, errorContainer)
    } else {
        toLightMaterialColorScheme(primaryContainer, errorContainer)
    }
}

private fun CapsaExtendedColors.toDarkMaterialColorScheme(
    primaryContainer: Color,
    errorContainer: Color,
): ColorScheme = darkColorScheme(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onSurface,
    secondary = Color(0xFFD4D4D8),
    onSecondary = Color(0xFF141416),
    secondaryContainer = surfaceHigh,
    onSecondaryContainer = Color(0xFFE4E4E7),
    tertiary = muted,
    onTertiary = background,
    tertiaryContainer = surfaceHigh,
    onTertiaryContainer = Color(0xFFD4D4D8),
    background = background,
    onBackground = onBackground,
    surface = surface,
    onSurface = onSurface,
    surfaceVariant = surfaceHigh,
    onSurfaceVariant = muted,
    surfaceTint = accent,
    surfaceContainerLowest = surfaceLow,
    surfaceContainerLow = surface,
    surfaceContainer = surfaceHigh,
    surfaceContainerHigh = surfaceHighest,
    surfaceContainerHighest = lerp(surfaceHighest, onSurface, 0.06f),
    inverseSurface = onSurface,
    inverseOnSurface = background,
    inversePrimary = background,
    outline = borderStrong,
    outlineVariant = border,
    error = blocked,
    onError = Color(0xFF2B0909),
    errorContainer = errorContainer,
    onErrorContainer = Color(0xFFFCA5A5),
)

private fun CapsaExtendedColors.toLightMaterialColorScheme(
    primaryContainer: Color,
    errorContainer: Color,
): ColorScheme = lightColorScheme(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onSurface,
    secondary = Color(0xFF3F3F46),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = surfaceHigh,
    onSecondaryContainer = onSurface,
    tertiary = muted,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = surfaceHigh,
    onTertiaryContainer = onSurface,
    background = background,
    onBackground = onBackground,
    surface = surface,
    onSurface = onSurface,
    surfaceVariant = surfaceHigh,
    onSurfaceVariant = muted,
    surfaceTint = accent,
    surfaceContainerLowest = surface,
    surfaceContainerLow = surfaceLow,
    surfaceContainer = surfaceHigh,
    surfaceContainerHigh = surfaceHighest,
    surfaceContainerHighest = lerp(surfaceHighest, onSurface, 0.06f),
    inverseSurface = onSurface,
    inverseOnSurface = background,
    inversePrimary = onAccent,
    outline = borderStrong,
    outlineVariant = border,
    error = blocked,
    onError = Color(0xFFFFFFFF),
    errorContainer = errorContainer,
    onErrorContainer = Color(0xFF7F1D1D),
)
