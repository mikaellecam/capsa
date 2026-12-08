package app.capsa.feature.reader.book.components

import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.BookReaderTheme

internal data class ReaderChromePalette(
    val canvasBg: Color,
    val hudSurface: Color,
    val surfaceElevated: Color,
    val onSurface: Color,
    val muted: Color,
    val border: Color,
    val accent: Color,
    val onAccent: Color,
)

@Composable
internal fun rememberReaderChromePalette(theme: BookReaderTheme): ReaderChromePalette {
    val capsaAccent = LocalCapsaColors.current.accent
    return remember(theme, capsaAccent) {
        when (theme) {
            BookReaderTheme.LIGHT -> ReaderChromePalette(
                canvasBg = Color(0xFFFAFAFB),
                hudSurface = Color(0xF5FFFFFF),
                surfaceElevated = Color(0xFFF0F0F4),
                onSurface = Color(0xFF111113),
                muted = Color(0xFF6B6B76),
                border = Color(0xFFE4E4E9),
                accent = Color(0xFF111113),
                onAccent = Color(0xFFFFFFFF),
            )
            BookReaderTheme.SEPIA -> ReaderChromePalette(
                canvasBg = Color(0xFFF4ECD8),
                hudSurface = Color(0xF5EFE4CC),
                surfaceElevated = Color(0xFFE6D8BA),
                onSurface = Color(0xFF33261A),
                muted = Color(0xFF786550),
                border = Color(0xFFD6C7AA),
                accent = Color(0xFF4A3520),
                onAccent = Color(0xFFFAF3E3),
            )
            BookReaderTheme.DARK -> ReaderChromePalette(
                canvasBg = Color(0xFF09090B),
                hudSurface = Color(0xF2141416),
                surfaceElevated = Color(0xFF1C1C20),
                onSurface = Color(0xFFFAFAFA),
                muted = Color(0xFF8A8A94),
                border = Color(0xFF232328),
                accent = Color(0xFFFFFFFF),
                onAccent = Color(0xFF09090B),
            )
            BookReaderTheme.AMOLED -> ReaderChromePalette(
                canvasBg = Color(0xFF000000),
                hudSurface = Color(0xF50B0B0D),
                surfaceElevated = Color(0xFF16161A),
                onSurface = Color(0xFFFAFAFA),
                muted = Color(0xFF8A8A94),
                border = Color(0xFF1E1E24),
                accent = Color(0xFFFFFFFF),
                onAccent = Color(0xFF000000),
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
