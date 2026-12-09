package app.capsa.feature.reader.book

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.BookPageTurnAnimation
import app.capsa.core.model.BookProgressBarMode
import app.capsa.feature.reader.book.components.NightModeSettingsCard
import app.capsa.feature.reader.book.components.ReaderStatusBarFormatter
import app.capsa.feature.reader.book.translation.TranslationCatalog
import kotlinx.coroutines.delay

const val EBOOK_SETTINGS_FOCUS_NIGHT_MODE = "night_mode"

private const val NIGHT_MODE_SECTION_INDEX = 4
private const val FOCUS_SCROLL_DELAY_MS = 260L
private const val HIGHLIGHT_PULSE_UP_MS = 320
private const val HIGHLIGHT_PULSE_DOWN_MS = 360
private const val HIGHLIGHT_PULSE_COUNT = 2

/**
 * Shared Ebook Reading settings screen accessible both from Global Settings and directly from
 * inside the EPUB reader top bar.
 */
@Composable
fun EbookReadingSettingsScreen(
    repository: CapsaRepository,
    onBack: () -> Unit,
    onOpenOfflineDictionaries: () -> Unit,
    onOpenStatusBarSettings: () -> Unit = {},
    focusSection: String? = null,
) {
    val context = LocalContext.current
    val colors = LocalCapsaColors.current
    val viewModel: EbookReadingSettingsViewModel = viewModel(
        factory = remember(context, repository) {
            EbookReadingSettingsViewModel.provideFactory(context, repository)
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showLanguageDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val nightModePulse = remember { Animatable(0f) }

    LaunchedEffect(focusSection) {
        if (focusSection == EBOOK_SETTINGS_FOCUS_NIGHT_MODE) {
            delay(FOCUS_SCROLL_DELAY_MS)
            listState.animateScrollToItem(index = NIGHT_MODE_SECTION_INDEX)
            repeat(HIGHLIGHT_PULSE_COUNT) {
                nightModePulse.animateTo(1f, animationSpec = tween(durationMillis = HIGHLIGHT_PULSE_UP_MS))
                nightModePulse.animateTo(0f, animationSpec = tween(durationMillis = HIGHLIGHT_PULSE_DOWN_MS))
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDictionaryCount()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val resolvedLang = TranslationCatalog.resolveTargetLanguage(
        uiState.preferences.translationTargetLanguage,
    )
    val langLabel = if (uiState.preferences.translationTargetLanguage.isBlank()) {
        "System default (${TranslationCatalog.labelForCode(resolvedLang)})"
    } else {
        TranslationCatalog.labelForCode(resolvedLang)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onSurface,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ebook Reading",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Dictionaries, translation & page controls",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "language_tools_header") {
                Text(
                    text = "DICTIONARY & TRANSLATION",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }

            item(key = "language_tools_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp)),
                ) {
                    val count = uiState.installedDictionaryCount
                    val dictSubtitle = if (count == 0) {
                        "Download free StarDict packs or import your own"
                    } else {
                        "$count offline ${if (count == 1) "pack" else "packs"} installed"
                    }
                    EbookSettingsNavRow(
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        title = "Offline Dictionaries",
                        subtitle = dictSubtitle,
                        onClick = onOpenOfflineDictionaries,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 60.dp),
                        color = colors.border,
                        thickness = 1.dp,
                    )
                    EbookSettingsNavRow(
                        icon = Icons.Rounded.Translate,
                        title = "Translation Language",
                        subtitle = langLabel,
                        onClick = { showLanguageDialog = true },
                    )
                }
            }

            item(key = "page_controls_header") {
                Text(
                    text = "NAVIGATION & MOTION",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            item(key = "page_controls_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp)),
                ) {
                    EbookSettingsToggleRow(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        title = "Use volume keys to turn pages",
                        subtitle = "Volume Down for next page, Volume Up for previous",
                        checked = uiState.preferences.volumeKeysTurnPages,
                        onCheckedChange = viewModel::setVolumeKeysTurnPages,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 60.dp),
                        color = colors.border,
                        thickness = 1.dp,
                    )
                    PageTurnAnimationPickerRow(
                        selected = uiState.preferences.pageTurnAnimation,
                        onSelect = viewModel::setPageTurnAnimation,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 60.dp),
                        color = colors.border,
                        thickness = 1.dp,
                    )
                    ProgressBarModePickerRow(
                        selected = uiState.preferences.progressBarMode,
                        onSelect = viewModel::setProgressBarMode,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 60.dp),
                        color = colors.border,
                        thickness = 1.dp,
                    )
                    EbookSettingsNavRow(
                        icon = Icons.Rounded.ViewColumn,
                        title = "Reading Status Bar",
                        subtitle = ReaderStatusBarFormatter.summarizeConfig(uiState.preferences.statusBar),
                        onClick = onOpenStatusBarSettings,
                    )
                }
            }

            item(key = "night_mode_header") {
                Text(
                    text = "NIGHT MODE & EYE PROTECTION",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }

            item(key = "night_mode_card") {
                NightModeSettingsCard(
                    config = uiState.preferences.nightMode,
                    highlightPulse = nightModePulse.value,
                    onToggleEnabled = viewModel::setNightModeEnabled,
                    onWarmthChange = viewModel::setNightModeWarmth,
                    onToggleSchedule = viewModel::setNightModeScheduleEnabled,
                    onScheduleTimesChange = viewModel::setNightModeScheduleTimes,
                )
            }
        }
    }

    if (showLanguageDialog) {
        TranslationLanguagePickerDialog(
            configuredCode = uiState.preferences.translationTargetLanguage,
            onSelect = { code ->
                viewModel.setTranslationTargetLanguage(code)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false },
        )
    }
}

@Composable
private fun EbookSettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsIconBadge(icon = icon)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun EbookSettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsIconBadge(icon = icon)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.muted,
                uncheckedTrackColor = colors.surfaceHigh,
                uncheckedBorderColor = colors.borderStrong,
            ),
        )
    }
}

@Composable
private fun PageTurnAnimationPickerRow(
    selected: BookPageTurnAnimation,
    onSelect: (BookPageTurnAnimation) -> Unit,
) {
    val colors = LocalCapsaColors.current
    val options = listOf(
        BookPageTurnAnimation.SLIDE to "Slide",
        BookPageTurnAnimation.CURL_3D to "3D Turn",
        BookPageTurnAnimation.FADE to "Fade",
        BookPageTurnAnimation.NONE to "None",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsIconBadge(icon = Icons.Rounded.AutoAwesomeMotion)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Page-turn animation",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Controls page motion and reader overview zoom animation",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (mode, label) ->
                val isSelected = selected == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) colors.accent else colors.surfaceHigh)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) colors.accent else colors.border,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelect(mode) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) colors.onAccent else colors.onSurface,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProgressBarModePickerRow(
    selected: BookProgressBarMode,
    onSelect: (BookProgressBarMode) -> Unit,
) {
    val colors = LocalCapsaColors.current
    val options = listOf(
        BookProgressBarMode.BOOK to "Whole Book",
        BookProgressBarMode.CHAPTER to "Current Chapter",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsIconBadge(icon = Icons.Rounded.LinearScale)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Reading progress bar",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Scrub across the entire book or only the current chapter",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (mode, label) ->
                val isSelected = selected == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) colors.accent else colors.surfaceHigh)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) colors.accent else colors.border,
                            shape = RoundedCornerShape(10.dp),
                        )
                        .clickable { onSelect(mode) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) colors.onAccent else colors.onSurface,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsIconBadge(icon: ImageVector) {
    val colors = LocalCapsaColors.current
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(colors.surfaceHigh)
            .border(0.75.dp, colors.border, RoundedCornerShape(9.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun TranslationLanguagePickerDialog(
    configuredCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val itemsList = remember {
        listOf("" to "System default") + TranslationCatalog.supportedLanguages.map { it.code to it.label }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            Text(
                text = "Translation Target Language",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(itemsList, key = { it.first.ifEmpty { "system" } }) { (code, label) ->
                    val isSelected = configuredCode.equals(code, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(code) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) colors.accent else colors.onSurface,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = colors.accent, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}
