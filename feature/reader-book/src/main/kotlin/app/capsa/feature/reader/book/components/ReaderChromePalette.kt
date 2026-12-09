package app.capsa.feature.reader.book.components

import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.BookReaderTheme

internal data class ReaderChromePalette(
    val canvasBg: Color,
    val overviewBg: Color,
    val hudSurface: Color,
    val surfaceElevated: Color,
    val onSurface: Color,
    val muted: Color,
    val border: Color,
    val accent: Color,
    val onAccent: Color,
)

@Composable
internal fun rememberReaderChromePalette(
    theme: BookReaderTheme,
    nightModeWarmth: Float = 0f,
): ReaderChromePalette {
    val capsaAccent = LocalCapsaColors.current.accent
    return remember(theme, capsaAccent, nightModeWarmth) {
        val base = when (theme) {
            BookReaderTheme.LIGHT -> ReaderChromePalette(
                canvasBg = Color(0xFFFAFAFB),
                overviewBg = Color(0xFFE4E4EA),
                hudSurface = Color(0xFFF5F5F8),
                surfaceElevated = Color(0xFFEBEBF0),
                onSurface = Color(0xFF111113),
                muted = Color(0xFF6B6B76),
                border = Color(0xFFD6D6DF),
                accent = Color(0xFF111113),
                onAccent = Color(0xFFFFFFFF),
            )
            BookReaderTheme.SEPIA -> ReaderChromePalette(
                canvasBg = Color(0xFFF4ECD8),
                overviewBg = Color(0xFFDFD3B9),
                hudSurface = Color(0xFFEFE4CC),
                surfaceElevated = Color(0xFFE6D8BA),
                onSurface = Color(0xFF33261A),
                muted = Color(0xFF786550),
                border = Color(0xFFD1C1A1),
                accent = Color(0xFF4A3520),
                onAccent = Color(0xFFFAF3E3),
            )
            BookReaderTheme.DARK -> ReaderChromePalette(
                canvasBg = Color(0xFF09090B),
                overviewBg = Color(0xFF1B1C22),
                hudSurface = Color(0xFF1B1C22),
                surfaceElevated = Color(0xFF25262E),
                onSurface = Color(0xFFFAFAFA),
                muted = Color(0xFF9495A0),
                border = Color(0xFF2D2E38),
                accent = Color(0xFFFFFFFF),
                onAccent = Color(0xFF09090B),
            )
            BookReaderTheme.AMOLED -> ReaderChromePalette(
                canvasBg = Color(0xFF000000),
                overviewBg = Color(0xFF16171B),
                hudSurface = Color(0xFF16171B),
                surfaceElevated = Color(0xFF202127),
                onSurface = Color(0xFFFAFAFA),
                muted = Color(0xFF92939E),
                border = Color(0xFF282931),
                accent = Color(0xFFFFFFFF),
                onAccent = Color(0xFF000000),
            )
        }
        if (nightModeWarmth <= 0.001f) {
            base
        } else {
            ReaderChromePalette(
                canvasBg = applyWarmthToColor(base.canvasBg, nightModeWarmth),
                overviewBg = applyWarmthToColor(base.overviewBg, nightModeWarmth),
                hudSurface = applyWarmthToColor(base.hudSurface, nightModeWarmth),
                surfaceElevated = applyWarmthToColor(base.surfaceElevated, nightModeWarmth),
                onSurface = applyWarmthToColor(base.onSurface, nightModeWarmth),
                muted = applyWarmthToColor(base.muted, nightModeWarmth),
                border = applyWarmthToColor(base.border, nightModeWarmth),
                accent = applyWarmthToColor(base.accent, nightModeWarmth),
                onAccent = applyWarmthToColor(base.onAccent, nightModeWarmth),
            )
        }
    }
}

@Composable
internal fun readerTextFieldColors(palette: ReaderChromePalette) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = palette.onSurface,
    unfocusedTextColor = palette.onSurface,
    focusedBorderColor = palette.accent,
    unfocusedBorderColor = palette.border,
    cursorColor = palette.accent,
    focusedContainerColor = palette.surfaceElevated,
    unfocusedContainerColor = palette.surfaceElevated,
)
