package app.capsa.feature.reader.book.sheets

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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

private enum class AppearanceSlider {
    FONT_SIZE,
    LINE_HEIGHT,
    SIDE_MARGINS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TypographySettingsSheet(
    preferences: BookReaderPreferences,
    palette: ReaderChromePalette,
    onUpdatePreferences: (BookReaderPreferences) -> Unit,
    onPreviewPreferences: (BookReaderPreferences) -> Unit,
    onCommitPreviewPreferences: (BookReaderPreferences) -> Unit,
    onCancelPreviewPreferences: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val fontManager = remember(context) { CapsaFontManager.getInstance(context) }
    val installedFonts by fontManager.installedFonts.collectAsStateWithLifecycle()
    var showFontCatalogSheet by remember { mutableStateOf(false) }
    var activeSlider by remember { mutableStateOf<AppearanceSlider?>(null) }
    var latestPreviewPrefs by remember { mutableStateOf<BookReaderPreferences?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    DisposableEffect(Unit) {
        onDispose { onCancelPreviewPreferences() }
    }

    val isPreviewing = activeSlider != null
    val sheetChromeAlpha by animateFloatAsState(
        targetValue = if (isPreviewing) 0f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "appearanceSheetChromeAlpha",
    )
    val previewPillAlpha by animateFloatAsState(
        targetValue = if (isPreviewing) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "appearancePreviewPillAlpha",
    )

    val beginSliderPreview: (AppearanceSlider, BookReaderPreferences) -> Unit = { slider, next ->
        activeSlider = slider
        latestPreviewPrefs = next
        onPreviewPreferences(next)
    }
    val finishSliderPreview: (AppearanceSlider) -> Unit = { slider ->
        if (activeSlider == slider) {
            activeSlider = null
            val toCommit = latestPreviewPrefs
            latestPreviewPrefs = null
            if (toCommit != null) {
                onCommitPreviewPreferences(toCommit)
            } else {
                onCancelPreviewPreferences()
            }
        }
    }

    val baseScrim = BottomSheetDefaults.ScrimColor
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.hudSurface.copy(alpha = sheetChromeAlpha),
        contentColor = palette.onSurface,
        scrimColor = baseScrim.copy(alpha = baseScrim.alpha * sheetChromeAlpha),
        tonalElevation = 0.dp,
        dragHandle = {
            Box(modifier = Modifier.graphicsLayer { alpha = sheetChromeAlpha }) {
                BottomSheetDefaults.DragHandle()
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Reading Appearance",
                style = MaterialTheme.typography.titleMedium,
                color = palette.onSurface,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .graphicsLayer { alpha = sheetChromeAlpha },
            )

            Box(
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .graphicsLayer { alpha = sheetChromeAlpha },
            ) {
                TypefaceSelectorSection(
                    selectedFamily = preferences.fontFamily,
                    installedFonts = installedFonts,
                    fontManager = fontManager,
                    palette = palette,
                    onSelectFamily = { onUpdatePreferences(preferences.copy(fontFamily = it)) },
                    onBrowseFonts = { showFontCatalogSheet = true },
                )
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .graphicsLayer { alpha = sheetChromeAlpha },
            ) {
                ThemeSelectorSection(
                    selectedTheme = preferences.theme,
                    palette = palette,
                    onSelectTheme = { onUpdatePreferences(preferences.copy(theme = it)) },
                )
            }

            SettingSliderRow(
                label = "Font Size",
                valueLabel = "${preferences.fontSizeSp.roundToInt()} sp",
                value = preferences.fontSizeSp,
                range = 12f..30f,
                palette = palette,
                isActivePreview = activeSlider == AppearanceSlider.FONT_SIZE,
                sheetChromeAlpha = sheetChromeAlpha,
                previewPillAlpha = previewPillAlpha,
                onDragStart = { beginSliderPreview(AppearanceSlider.FONT_SIZE, preferences) },
                onValueChange = {
                    beginSliderPreview(AppearanceSlider.FONT_SIZE, preferences.copy(fontSizeSp = it))
                },
                onDragEnd = { finishSliderPreview(AppearanceSlider.FONT_SIZE) },
            )

            SettingSliderRow(
                label = "Line Height",
                valueLabel = "%.2fx".format(Locale.ROOT, preferences.lineHeight),
                value = preferences.lineHeight,
                range = 1.2f..2.2f,
                palette = palette,
                isActivePreview = activeSlider == AppearanceSlider.LINE_HEIGHT,
                sheetChromeAlpha = sheetChromeAlpha,
                previewPillAlpha = previewPillAlpha,
                onDragStart = { beginSliderPreview(AppearanceSlider.LINE_HEIGHT, preferences) },
                onValueChange = {
                    beginSliderPreview(AppearanceSlider.LINE_HEIGHT, preferences.copy(lineHeight = it))
                },
                onDragEnd = { finishSliderPreview(AppearanceSlider.LINE_HEIGHT) },
            )

            SettingSliderRow(
                label = "Side Margins",
                valueLabel = "${preferences.horizontalMarginDp} dp",
                value = preferences.horizontalMarginDp.toFloat(),
                range = 10f..44f,
                palette = palette,
                isActivePreview = activeSlider == AppearanceSlider.SIDE_MARGINS,
                sheetChromeAlpha = sheetChromeAlpha,
                previewPillAlpha = previewPillAlpha,
                onDragStart = { beginSliderPreview(AppearanceSlider.SIDE_MARGINS, preferences) },
                onValueChange = {
                    beginSliderPreview(
                        AppearanceSlider.SIDE_MARGINS,
                        preferences.copy(horizontalMarginDp = it.roundToInt()),
                    )
                },
                onDragEnd = { finishSliderPreview(AppearanceSlider.SIDE_MARGINS) },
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
            verticalAlignment = Alignment.CenterVertically,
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

            FontAddPlaceholderChip(
                palette = palette,
                onClick = onBrowseFonts,
            )
        }
    }
}

@Composable
private fun FontAddPlaceholderChip(
    palette: ReaderChromePalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.surfaceElevated.copy(alpha = 0.55f))
            .border(
                width = 1.dp,
                color = palette.accent.copy(alpha = 0.55f),
                shape = RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = "Download / Import",
            color = palette.onSurface.copy(alpha = 0.88f),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
        )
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
    isActivePreview: Boolean,
    sheetChromeAlpha: Float,
    previewPillAlpha: Float,
    onDragStart: () -> Unit,
    onValueChange: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    var hadDrag by remember { mutableStateOf(false) }

    LaunchedEffect(isDragged) {
        if (isDragged) {
            hadDrag = true
            onDragStart()
        } else if (hadDrag) {
            hadDrag = false
            onDragEnd()
        }
    }

    val rowAlpha = if (isActivePreview) 1f else sheetChromeAlpha
    val pillAlpha = if (isActivePreview) previewPillAlpha else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = rowAlpha }
            .clip(RoundedCornerShape(14.dp))
            .background(palette.hudSurface.copy(alpha = 0.88f * pillAlpha))
            .border(1.dp, palette.border.copy(alpha = pillAlpha), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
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
                color = if (isActivePreview) palette.accent else palette.muted,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onDragEnd,
            valueRange = range,
            interactionSource = interactionSource,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.border,
            ),
        )
    }
}
