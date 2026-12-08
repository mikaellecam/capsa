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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.BookReaderTheme
import app.capsa.feature.reader.book.components.ReaderChromePalette
import java.util.Locale
import kotlin.math.roundToInt

private val FontFamilyChoices = listOf("Literata", "Serif", "Inter", "Monospace")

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
                palette = palette,
                onSelectFamily = { onUpdatePreferences(preferences.copy(fontFamily = it)) },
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
}

@Composable
private fun TypefaceSelectorSection(
    selectedFamily: String,
    palette: ReaderChromePalette,
    onSelectFamily: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "TYPEFACE",
            style = MaterialTheme.typography.labelMedium,
            color = palette.muted,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FontFamilyChoices.forEach { family ->
                val selected = selectedFamily.equals(family, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) palette.accent else palette.surfaceElevated)
                        .border(
                            width = 1.dp,
                            color = if (selected) palette.accent else palette.border,
                            shape = RoundedCornerShape(999.dp),
                        )
                        .clickable { onSelectFamily(family) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = family,
                        color = if (selected) palette.onAccent else palette.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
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
