package app.capsa.feature.reader.book.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.capsa.core.designsystem.fonts.CapsaFontIds
import app.capsa.core.designsystem.fonts.CapsaFontManager
import app.capsa.core.designsystem.fonts.CapsaFontPickerSheet
import app.capsa.core.designsystem.fonts.FontPickerMode
import app.capsa.core.designsystem.fonts.InstalledFont
import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.BookReaderTheme
import app.capsa.feature.reader.book.components.ReaderChromePalette
import java.util.Locale
import kotlin.math.roundToInt

private val BuiltInReaderFonts = listOf(
    Triple(CapsaFontIds.SYSTEM_SERIF, "System Serif", FontFamily.Serif),
    Triple(CapsaFontIds.SYSTEM_SANS, "System Sans", FontFamily.SansSerif),
    Triple(CapsaFontIds.SYSTEM_MONO, "System Mono", FontFamily.Monospace),
)

private val ReaderThemeChoices = listOf(
    BookReaderTheme.LIGHT to "Light",
    BookReaderTheme.SEPIA to "Sepia",
    BookReaderTheme.DARK to "Dark",
    BookReaderTheme.AMOLED to "AMOLED",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TypographySettingsSheet(
    preferences: BookReaderPreferences,
    palette: ReaderChromePalette,
    onUpdatePreferences: (BookReaderPreferences) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val fontManager = remember(context) { CapsaFontManager.getInstance(context) }
    val installedFonts by fontManager.installedFonts.collectAsStateWithLifecycle()
    var showFontCatalogSheet by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.hudSurface,
        contentColor = palette.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Typography & Layout",
                style = MaterialTheme.typography.titleMedium,
                color = palette.onSurface,
            )

            TypefaceSelectorSection(
                selectedFamily = preferences.fontFamily,
                installedFonts = installedFonts,
                fontManager = fontManager,
                palette = palette,
                onSelectFamily = { onUpdatePreferences(preferences.copy(fontFamily = it)) },
                onBrowseFonts = { showFontCatalogSheet = true },
            )

            ThemeSelectorSection(
                selectedTheme = preferences.theme,
                palette = palette,
                onSelectTheme = { onUpdatePreferences(preferences.copy(theme = it)) },
            )

            SettingSliderRow(
                label = "Font Size",
                valueLabel = "${preferences.fontSizeSp.roundToInt()} sp",
                value = preferences.fontSizeSp,
                range = 12f..30f,
                palette = palette,
                onValueChange = { onUpdatePreferences(preferences.copy(fontSizeSp = it)) },
            )

            SettingSliderRow(
                label = "Line Height",
                valueLabel = "%.2fx".format(Locale.ROOT, preferences.lineHeight),
                value = preferences.lineHeight,
                range = 1.2f..2.2f,
                palette = palette,
                onValueChange = { onUpdatePreferences(preferences.copy(lineHeight = it)) },
            )

            SettingSliderRow(
                label = "Side Margins",
                valueLabel = "${preferences.horizontalMarginDp} dp",
                value = preferences.horizontalMarginDp.toFloat(),
                range = 10f..44f,
                palette = palette,
                onValueChange = {
                    onUpdatePreferences(preferences.copy(horizontalMarginDp = it.roundToInt()))
                },
            )
        }
    }

    if (showFontCatalogSheet) {
        CapsaFontPickerSheet(
            selectedFontId = preferences.fontFamily,
            mode = FontPickerMode.BOOK_READER,
            onSelectFont = { fontId ->
                onUpdatePreferences(preferences.copy(fontFamily = fontId))
            },
            onDismiss = { showFontCatalogSheet = false },
        )
    }
}

@Composable
private fun TypefaceSelectorSection(
    selectedFamily: String,
    installedFonts: List<InstalledFont>,
    fontManager: CapsaFontManager,
    palette: ReaderChromePalette,
    onSelectFamily: (String) -> Unit,
    onBrowseFonts: () -> Unit,
) {
    val normalizedSelected = remember(selectedFamily) { CapsaFontIds.normalizeId(selectedFamily) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "TYPEFACE",
                style = MaterialTheme.typography.labelMedium,
                color = palette.muted,
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.surfaceElevated)
                    .border(0.75.dp, palette.border, RoundedCornerShape(999.dp))
                    .clickable(onClick = onBrowseFonts)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FontDownload,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "Download & Import",
                    color = palette.onSurface,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            installedFonts.forEach { installed ->
                val selected = normalizedSelected == installed.id
                val previewFamily = remember(installed.id) {
                    if (installed.supportsAppUi) fontManager.resolveComposeFontFamily(installed.id) else null
                }
                FontQuickChip(
                    label = installed.displayName,
                    previewFamily = previewFamily,
                    selected = selected,
                    palette = palette,
                    onClick = { onSelectFamily(installed.id) },
                )
            }

            BuiltInReaderFonts.forEach { (id, label, family) ->
                val selected = normalizedSelected == id ||
                    (id == CapsaFontIds.SYSTEM_SERIF && normalizedSelected == "literata" &&
                        installedFonts.none { it.id == "literata" })
                FontQuickChip(
                    label = label,
                    previewFamily = family,
                    selected = selected,
                    palette = palette,
                    onClick = { onSelectFamily(id) },
                )
            }
        }
    }
}

@Composable
private fun FontQuickChip(
    label: String,
    previewFamily: FontFamily?,
    selected: Boolean,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) palette.accent else palette.surfaceElevated)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else palette.border,
                shape = RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            color = if (selected) palette.onAccent else palette.onSurface,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = previewFamily ?: MaterialTheme.typography.labelLarge.fontFamily,
            ),
        )
    }
}

@Composable
private fun ThemeSelectorSection(
    selectedTheme: BookReaderTheme,
    palette: ReaderChromePalette,
    onSelectTheme: (BookReaderTheme) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "READING THEME",
            style = MaterialTheme.typography.labelMedium,
            color = palette.muted,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ReaderThemeChoices.forEach { (theme, label) ->
                val selected = selectedTheme == theme
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) palette.accent else palette.surfaceElevated)
                        .border(
                            width = 1.dp,
                            color = if (selected) palette.accent else palette.border,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelectTheme(theme) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) palette.onAccent else palette.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    palette: ReaderChromePalette,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onSurface,
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelSmall,
                color = palette.muted,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.border,
            ),
        )
    }
}
