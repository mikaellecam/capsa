package app.capsa.feature.reader.book

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalVolumeKeyInterceptor
import app.capsa.core.designsystem.fonts.CapsaFontManager
import app.capsa.core.designsystem.fonts.InstalledFont
import app.capsa.core.model.Annotation
import app.capsa.core.model.BookReaderPreferences
import app.capsa.feature.reader.book.components.PaginatedEpubController
import app.capsa.feature.reader.book.components.PaginatedEpubWebView
import app.capsa.feature.reader.book.components.ReaderBottomHud
import app.capsa.feature.reader.book.components.ReaderBottomStatusBar
import app.capsa.feature.reader.book.components.ReaderChromePalette
import app.capsa.feature.reader.book.components.ReaderNightModeState
import app.capsa.feature.reader.book.components.ReaderNotePopover
import app.capsa.feature.reader.book.components.ReaderSelectionMenu
import app.capsa.feature.reader.book.components.ReaderTopBar
import app.capsa.feature.reader.book.components.ReaderTranslationPopover
import app.capsa.feature.reader.book.components.SelectionNoteDialog
import app.capsa.feature.reader.book.components.StaticPdfCanvas
import app.capsa.feature.reader.book.components.rememberReaderChromePalette
import app.capsa.feature.reader.book.components.rememberReaderNightModeState
import app.capsa.feature.reader.book.dictionary.ExternalDictionaryLauncher
import app.capsa.feature.reader.book.sheets.NightModeWarmthSheet
import app.capsa.feature.reader.book.sheets.OfflineDictionarySheet
import app.capsa.feature.reader.book.sheets.TocAndSearchSheet
import app.capsa.feature.reader.book.sheets.TypographySettingsSheet

/**
 * Full-featured EPUB & PDF Book Reader matching the Capsa Monochrome design.
 *
 * - EPUB & sample works render inside a strict network-isolated Android WebView using nonce-gated
 *   CSS multi-column virtual pagination and live `applyStyle` reflow.
 * - PDF works render statically via [StaticPdfRenderer] with pinch-zoom, pan, swipe, and tap zones.
 * - Persists reading progress and records a reading session in [CapsaRepository] upon leaving.
 */
@Composable
fun BookReaderScreen(
    workId: String,
    initialChapterIndex: Int = -1,
    repository: CapsaRepository,
    onBack: () -> Unit,
    onOpenEbookReadingSettings: () -> Unit = {},
    onOpenNightModeSettings: () -> Unit = onOpenEbookReadingSettings,
    onOpenDictionaries: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: BookReaderViewModel = viewModel(
        key = "book_reader_$workId",
        factory = BookReaderViewModel.provideFactory(
            appContext = context.applicationContext,
            workId = workId,
            initialChapterIndex = initialChapterIndex,
            repository = repository,
        ),
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var appearancePreviewPrefs by remember { mutableStateOf<BookReaderPreferences?>(null) }
    val nightMode = rememberReaderNightModeState(
        config = uiState.readerPrefs.nightMode,
        isNightSheetOpen = uiState.activeSheet == ReaderSheetMode.NIGHT_MODE,
        onUpdateNightMode = { transform ->
            viewModel.updatePreferences { prefs ->
                prefs.copy(nightMode = transform(prefs.nightMode))
            }
        },
    )
    val isPreviewingAppearance = appearancePreviewPrefs != null &&
        uiState.activeSheet == ReaderSheetMode.TYPOGRAPHY
    val effectiveReaderPrefs = appearancePreviewPrefs ?: uiState.readerPrefs
    val effectiveHudOverview = uiState.hudVisible && !isPreviewingAppearance && !nightMode.isPreviewingWarmth
    val palette = rememberReaderChromePalette(effectiveReaderPrefs.theme, nightMode.animatedWarmth)
    val epubController = remember(workId) { PaginatedEpubController() }
    val fontManager = remember(context) { CapsaFontManager.getInstance(context) }
    val installedFonts by fontManager.installedFonts.collectAsStateWithLifecycle()
    var readerContainerSize by remember { mutableStateOf(IntSize.Zero) }
    var epubZoomScale by remember(workId) { mutableFloatStateOf(1f) }

    LaunchedEffect(uiState.activeSheet) {
        if (uiState.activeSheet != ReaderSheetMode.TYPOGRAPHY) {
            appearancePreviewPrefs = null
        }
    }

    BackHandler(enabled = uiState.isSearchExpanded) {
        viewModel.closeInlineSearch()
    }
    BackHandler(enabled = uiState.activeSheet == ReaderSheetMode.TOC_AND_SEARCH) {
        viewModel.setActiveSheet(ReaderSheetMode.NONE)
    }

    BookReaderSideEffects(
        workId = workId,
        uiState = uiState,
        effectiveReaderPrefs = effectiveReaderPrefs,
        effectiveNightWarmth = nightMode.animatedWarmth,
        effectiveHudOverview = effectiveHudOverview,
        installedFonts = installedFonts,
        fontManager = fontManager,
        epubController = epubController,
        viewModel = viewModel,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { readerContainerSize = it }
            .background(if (effectiveHudOverview) palette.overviewBg else palette.canvasBg),
    ) {
        ReaderCanvasContent(
            uiState = uiState,
            effectiveHudOverview = effectiveHudOverview,
            nightModeWarmth = nightMode.animatedWarmth,
            palette = palette,
            epubController = epubController,
            viewModel = viewModel,
            onZoomChanged = { epubZoomScale = it },
        )

        val isEpubZoomed = epubZoomScale > 1.04f && uiState.activeContent is ActiveBookContent.Epub
        val showMinimalFooter = !uiState.hudVisible &&
            !isEpubZoomed &&
            uiState.activeSelection == null &&
            uiState.activeInlineNote == null &&
            uiState.activeTranslation == null &&
            uiState.hasReadableContent
        if (showMinimalFooter) {
            ReaderBottomStatusBar(
                uiState = uiState,
                palette = palette,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        if (isEpubZoomed) {
            ReaderZoomResetPill(
                zoomScale = epubZoomScale,
                palette = palette,
                onReset = { epubController.resetZoom(animated = true) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp),
            )
        }

        ReaderAnnotationOverlays(
            uiState = uiState,
            readerContainerSize = readerContainerSize,
            palette = palette,
            context = context,
            epubController = epubController,
            viewModel = viewModel,
        )

        AnimatedVisibility(
            visible = effectiveHudOverview,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ReaderTopBar(
                bookTitle = uiState.bookTitle,
                isBookmarked = uiState.isBookmarked,
                canSearch = uiState.canSearchInBook,
                isSearchExpanded = uiState.isSearchExpanded,
                searchQuery = uiState.searchQuery,
                searchHits = uiState.searchHits,
                isSearching = uiState.isSearching,
                palette = palette,
                onBack = {
                    viewModel.persistSessionAndProgress()
                    onBack()
                },
                onOpenSearch = { viewModel.openInlineSearch() },
                onCloseSearch = viewModel::closeInlineSearch,
                onSearchQueryChange = viewModel::updateSearchQuery,
                onSelectSearchResult = viewModel::selectSearchResult,
                onOpenToc = { viewModel.setActiveSheet(ReaderSheetMode.TOC_AND_SEARCH) },
                onToggleBookmark = viewModel.annotations::toggleBookmark,
                onOpenSettings = onOpenEbookReadingSettings,
            )
        }

        AnimatedVisibility(
            visible = uiState.statusFeedback != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 66.dp),
        ) {
            uiState.statusFeedback?.let { message ->
                StatusFeedbackPill(message = message, palette = palette)
            }
        }

        AnimatedVisibility(
            visible = effectiveHudOverview,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            ReaderBottomHud(
                unitLabel = uiState.unitLabel,
                isPdf = uiState.isPdf,
                progressBarMode = uiState.readerPrefs.progressBarMode,
                currentChapterIndex = uiState.currentIndex,
                totalChapters = uiState.totalUnits,
                currentVirtualPage = uiState.currentVirtualPage,
                totalVirtualPages = uiState.totalVirtualPages,
                chapterPageCounts = uiState.chapterPageCounts,
                tocEntries = uiState.tocEntries,
                overallProgressFraction = uiState.overallProgressFraction,
                palette = palette,
                isNightModeActive = nightMode.isActive,
                onSeekChapterPage = { target ->
                    if (uiState.isPdf) {
                        viewModel.selectUnit(target)
                    } else {
                        epubController.goToPage(target, animated = false)
                    }
                },
                onSeekBookPosition = { chapterIdx, fraction ->
                    epubController.clearQueuedPageTurns()
                    viewModel.seekToBookPosition(chapterIdx, fraction)
                },
                onDecreaseFont = {
                    viewModel.updatePreferences { prefs ->
                        prefs.copy(fontSizeSp = (prefs.fontSizeSp - 1.5f).coerceIn(12f, 32f))
                    }
                },
                onIncreaseFont = {
                    viewModel.updatePreferences { prefs ->
                        prefs.copy(fontSizeSp = (prefs.fontSizeSp + 1.5f).coerceIn(12f, 32f))
                    }
                },
                onToggleNightMode = nightMode.toggle,
                onOpenNightModeWarmth = { viewModel.setActiveSheet(ReaderSheetMode.NIGHT_MODE) },
                onOpenAppearance = { viewModel.setActiveSheet(ReaderSheetMode.TYPOGRAPHY) },
            )
        }

        AnimatedVisibility(
            visible = uiState.activeSheet == ReaderSheetMode.TOC_AND_SEARCH,
            enter = slideInHorizontally(animationSpec = tween(durationMillis = 240)) { it },
            exit = slideOutHorizontally(animationSpec = tween(durationMillis = 240)) { it },
            modifier = Modifier.fillMaxSize(),
        ) {
            TocAndSearchSheet(
                bookTitle = uiState.bookTitle,
                chapters = uiState.tocEntries,
                chapterPageCounts = uiState.chapterPageCounts,
                currentIndex = uiState.currentIndex,
                currentChapterLabel = uiState.unitLabel,
                annotations = uiState.annotations,
                palette = palette,
                onSelectChapter = viewModel::selectUnit,
                onJumpToAnnotation = viewModel::jumpToAnnotation,
                onAddAnnotation = viewModel.annotations::addAnnotation,
                onDeleteAnnotation = viewModel.annotations::deleteAnnotation,
                onDismiss = { viewModel.setActiveSheet(ReaderSheetMode.NONE) },
            )
        }
    }

    ReaderModalSheets(
        uiState = uiState,
        effectiveReaderPrefs = effectiveReaderPrefs,
        nightMode = nightMode,
        palette = palette,
        context = context,
        viewModel = viewModel,
        onPreviewPreferences = { preview -> appearancePreviewPrefs = preview },
        onCommitPreviewPreferences = { committed ->
            appearancePreviewPrefs = null
            viewModel.updatePreferences { committed }
        },
        onCancelPreviewPreferences = { appearancePreviewPrefs = null },
        onOpenNightModeSettings = onOpenNightModeSettings,
        onOpenDictionaries = onOpenDictionaries,
    )
}

@Composable
private fun BookReaderSideEffects(
    workId: String,
    uiState: BookReaderUiState,
    effectiveReaderPrefs: BookReaderPreferences,
    effectiveNightWarmth: Float,
    effectiveHudOverview: Boolean,
    installedFonts: List<InstalledFont>,
    fontManager: CapsaFontManager,
    epubController: PaginatedEpubController,
    viewModel: BookReaderViewModel,
) {
    LaunchedEffect(effectiveReaderPrefs, effectiveNightWarmth, installedFonts) {
        if (uiState.activeContent is ActiveBookContent.Epub && uiState.styledHtml != null) {
            val installedFont = fontManager.findInstalledFont(effectiveReaderPrefs.fontFamily)
            val fontFaceCss = fontManager.buildReaderFontFaceCss(effectiveReaderPrefs.fontFamily)
            epubController.applyStyle(
                preferences = effectiveReaderPrefs,
                installedFont = installedFont,
                fontFaceCss = fontFaceCss,
                nightModeWarmth = effectiveNightWarmth,
            )
        }
    }

    LaunchedEffect(effectiveHudOverview) {
        if (uiState.activeContent is ActiveBookContent.Epub && uiState.styledHtml != null) {
            epubController.setHudOverview(active = effectiveHudOverview, animated = true)
        }
    }

    val volumeKeyInterceptor = LocalVolumeKeyInterceptor.current
    DisposableEffect(
        volumeKeyInterceptor,
        uiState.readerPrefs.volumeKeysTurnPages,
        uiState.activeSheet,
        uiState.isPdf,
        uiState.currentIndex,
        uiState.totalUnits,
    ) {
        val enabled = uiState.readerPrefs.volumeKeysTurnPages &&
            uiState.activeSheet == ReaderSheetMode.NONE
        volumeKeyInterceptor.setHandler(
            if (!enabled) {
                null
            } else {
                { isVolumeUp ->
                    if (uiState.isPdf) {
                        val target = if (isVolumeUp) uiState.currentIndex - 1 else uiState.currentIndex + 1
                        if (target in 0 until uiState.totalUnits) viewModel.selectUnit(target)
                    } else {
                        if (isVolumeUp) epubController.prevPage() else epubController.nextPage()
                    }
                    true
                }
            },
        )
        onDispose { volumeKeyInterceptor.setHandler(null) }
    }

    DisposableEffect(workId) {
        onDispose { viewModel.persistSessionAndProgress() }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.dictionary.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

private data class PendingSelectionNote(
    val selection: ReaderTextSelection,
    val existingAnnotation: Annotation?,
)

@Composable
private fun ReaderAnnotationOverlays(
    uiState: BookReaderUiState,
    readerContainerSize: IntSize,
    palette: ReaderChromePalette,
    context: Context,
    epubController: PaginatedEpubController,
    viewModel: BookReaderViewModel,
) {
    var pendingNote by remember { mutableStateOf<PendingSelectionNote?>(null) }
    var editingInlineNote by remember { mutableStateOf<Annotation?>(null) }

    val activeSelection = uiState.activeSelection
    if (activeSelection != null && uiState.activeTranslation == null) {
        ReaderSelectionMenu(
            selection = activeSelection,
            activeHighlightCssClass = activeSelection.activeHighlightCssClass,
            containerSize = readerContainerSize,
            palette = palette,
            onHighlight = { swatch ->
                val result = viewModel.annotations.toggleOrRecolorSelectionHighlight(
                    selection = activeSelection,
                    targetCssClass = swatch.cssClass,
                    targetColorHex = swatch.colorHex,
                )
                if (result.applied) {
                    epubController.highlightSelection(
                        cssClass = swatch.cssClass,
                        annotationId = result.annotationId,
                        hasNote = result.hasNote,
                    )
                } else {
                    epubController.removeHighlightSelection()
                }
                viewModel.onSelectionChanged(null)
            },
            onAddNote = {
                val existing = viewModel.annotations.findExistingAnnotationForSelection(activeSelection)
                pendingNote = PendingSelectionNote(
                    selection = activeSelection,
                    existingAnnotation = existing,
                )
            },
            onDefine = {
                epubController.clearSelection()
                viewModel.lookupWord(activeSelection.cleanLookupWord)
            },
            onTranslate = {
                viewModel.translation.translate(activeSelection)
            },
            onCopy = {
                copyToClipboard(context, activeSelection.text)
                epubController.clearSelection()
                viewModel.onSelectionChanged(null)
                viewModel.showFeedback("Copied to clipboard")
            },
            onSearchInBook = {
                val searchPhrase = activeSelection.text.take(60)
                epubController.clearSelection()
                viewModel.onSelectionChanged(null)
                viewModel.openInlineSearch(initialQuery = searchPhrase)
            },
        )
    }

    val activeInlineNote = uiState.activeInlineNote
    if (activeInlineNote != null) {
        ReaderNotePopover(
            inlineNote = activeInlineNote,
            containerSize = readerContainerSize,
            palette = palette,
            onEdit = { editingInlineNote = it },
            onDelete = { annotation ->
                epubController.removeAnnotationById(annotation.id)
                viewModel.annotations.deleteInlineNote(annotation.id)
            },
            onDismiss = viewModel::dismissInlineNote,
        )
    }

    val activeTranslation = uiState.activeTranslation
    if (activeTranslation != null) {
        ReaderTranslationPopover(
            popover = activeTranslation,
            containerSize = readerContainerSize,
            palette = palette,
            onSelectTargetLanguage = viewModel.translation::changeTargetLanguage,
            onRetry = viewModel.translation::retry,
            onSaveAsNote = { translatedText ->
                val existing = viewModel.annotations.findExistingAnnotationForSelection(
                    activeTranslation.selection,
                )
                val colorHex = existing?.colorHex ?: "#818CF8"
                val newId = viewModel.annotations.addSelectionNote(
                    selection = activeTranslation.selection,
                    quote = activeTranslation.selection.text,
                    note = translatedText,
                    colorHex = colorHex,
                )
                epubController.highlightSelection(
                    cssClass = highlightColorHexToCssClass(colorHex),
                    annotationId = newId,
                    hasNote = true,
                )
                viewModel.translation.dismiss()
                viewModel.onSelectionChanged(null)
            },
            onCopy = { translatedText ->
                copyToClipboard(context, translatedText)
                viewModel.showFeedback("Translation copied")
            },
            onOpenExternal = {
                val launched = ExternalDictionaryLauncher.launchTranslation(
                    context = context,
                    rawText = activeTranslation.selection.text,
                )
                if (!launched) viewModel.showFeedback("No translator app installed")
                viewModel.translation.dismiss()
                epubController.clearSelection()
                viewModel.onSelectionChanged(null)
            },
            onDismiss = {
                viewModel.translation.dismiss()
                epubController.clearSelection()
                viewModel.onSelectionChanged(null)
            },
        )
    }

    pendingNote?.let { target ->
        val existing = target.existingAnnotation
        val hasExistingNote = !existing?.noteText.isNullOrBlank()
        SelectionNoteDialog(
            selectedQuote = existing?.quoteText?.takeIf { it.isNotBlank() } ?: target.selection.text,
            palette = palette,
            title = if (hasExistingNote) "Edit Note" else "Add Note",
            initialNoteText = existing?.noteText.orEmpty(),
            initialColorHex = existing?.colorHex,
            onSave = { noteText, colorHex ->
                if (existing != null && hasExistingNote) {
                    viewModel.annotations.updateInlineNote(
                        annotation = existing,
                        newNoteText = noteText,
                        newColorHex = colorHex,
                    )
                    epubController.updateAnnotationStyle(
                        annotationId = existing.id,
                        cssClass = highlightColorHexToCssClass(colorHex),
                        hasNote = true,
                    )
                    epubController.clearSelection()
                } else {
                    val newId = viewModel.annotations.addSelectionNote(
                        selection = target.selection,
                        quote = target.selection.text,
                        note = noteText,
                        colorHex = colorHex,
                    )
                    epubController.highlightSelection(
                        cssClass = highlightColorHexToCssClass(colorHex),
                        annotationId = newId,
                        hasNote = true,
                    )
                }
                viewModel.onSelectionChanged(null)
                pendingNote = null
            },
            onDismiss = { pendingNote = null },
        )
    }

    editingInlineNote?.let { annotation ->
        SelectionNoteDialog(
            selectedQuote = annotation.quoteText.orEmpty(),
            palette = palette,
            title = "Edit Note",
            initialNoteText = annotation.noteText.orEmpty(),
            initialColorHex = annotation.colorHex,
            onSave = { noteText, colorHex ->
                viewModel.annotations.updateInlineNote(
                    annotation = annotation,
                    newNoteText = noteText,
                    newColorHex = colorHex,
                )
                epubController.updateAnnotationStyle(
                    annotationId = annotation.id,
                    cssClass = highlightColorHexToCssClass(colorHex),
                    hasNote = true,
                )
                editingInlineNote = null
            },
            onDismiss = { editingInlineNote = null },
        )
    }
}

@Composable
private fun ReaderCanvasContent(
    uiState: BookReaderUiState,
    effectiveHudOverview: Boolean,
    nightModeWarmth: Float,
    palette: ReaderChromePalette,
    epubController: PaginatedEpubController,
    viewModel: BookReaderViewModel,
    onZoomChanged: (Float) -> Unit,
) {
    when (val content = uiState.activeContent) {
        ActiveBookContent.Loading -> Box(modifier = Modifier.fillMaxSize().background(palette.canvasBg))
        is ActiveBookContent.Unavailable -> UnavailableBookNotice(
            message = content.message,
            palette = palette,
        )
        is ActiveBookContent.Epub -> {
            val html = uiState.styledHtml
            if (html != null) {
                PaginatedEpubWebView(
                    html = html,
                    canvasColor = if (effectiveHudOverview) palette.overviewBg else palette.canvasBg,
                    controller = epubController,
                    isHudVisible = uiState.hudVisible,
                    hasActiveSelection = uiState.activeSelection != null,
                    resourceProvider = content.engine::readResource,
                    onToggleHud = viewModel::toggleHud,
                    onPaginationChanged = viewModel::onPaginationChanged,
                    onChangeChapter = viewModel::changeChapter,
                    onLookupWord = viewModel::lookupWord,
                    onSelectionChanged = viewModel::onSelectionChanged,
                    onTapNote = viewModel::onTapInlineNote,
                    onZoomChanged = onZoomChanged,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().background(palette.canvasBg))
            }
        }
        is ActiveBookContent.Pdf -> {
            StaticPdfCanvas(
                renderer = content.renderer,
                pageIndex = uiState.currentIndex,
                canvasBg = palette.canvasBg,
                nightModeWarmth = nightModeWarmth,
                onToggleHud = viewModel::toggleHud,
                onPrevPage = {
                    if (uiState.currentIndex > 0) viewModel.selectUnit(uiState.currentIndex - 1)
                },
                onNextPage = {
                    if (uiState.currentIndex < uiState.totalUnits - 1) {
                        viewModel.selectUnit(uiState.currentIndex + 1)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun UnavailableBookNotice(
    message: String,
    palette: ReaderChromePalette,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "File Unavailable",
                color = palette.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = message,
                color = palette.muted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ReaderZoomResetPill(
    zoomScale: Float,
    palette: ReaderChromePalette,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = "%.1f× · Tap to reset".format(java.util.Locale.ROOT, zoomScale)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(palette.hudSurface.copy(alpha = 0.94f))
            .border(1.dp, palette.border, CircleShape)
            .clickable(onClick = onReset)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.ZoomOutMap,
            contentDescription = "Reset zoom",
            tint = palette.accent,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            color = palette.onSurface,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun StatusFeedbackPill(
    message: String,
    palette: ReaderChromePalette,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(999.dp))
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text = message,
            color = palette.onSurface,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun ReaderModalSheets(
    uiState: BookReaderUiState,
    effectiveReaderPrefs: BookReaderPreferences,
    nightMode: ReaderNightModeState,
    palette: ReaderChromePalette,
    context: Context,
    viewModel: BookReaderViewModel,
    onPreviewPreferences: (BookReaderPreferences) -> Unit,
    onCommitPreviewPreferences: (BookReaderPreferences) -> Unit,
    onCancelPreviewPreferences: () -> Unit,
    onOpenNightModeSettings: () -> Unit,
    onOpenDictionaries: () -> Unit,
) {
    when (uiState.activeSheet) {
        ReaderSheetMode.NONE,
        ReaderSheetMode.TOC_AND_SEARCH,
        -> Unit
        ReaderSheetMode.TYPOGRAPHY -> {
            TypographySettingsSheet(
                preferences = effectiveReaderPrefs,
                palette = palette,
                onUpdatePreferences = { updated -> viewModel.updatePreferences { updated } },
                onPreviewPreferences = onPreviewPreferences,
                onCommitPreviewPreferences = onCommitPreviewPreferences,
                onCancelPreviewPreferences = onCancelPreviewPreferences,
                onDismiss = {
                    onCancelPreviewPreferences()
                    viewModel.setActiveSheet(ReaderSheetMode.NONE)
                },
            )
        }
        ReaderSheetMode.NIGHT_MODE -> {
            NightModeWarmthSheet(
                config = uiState.readerPrefs.nightMode,
                isNightModeActive = nightMode.isActive,
                palette = palette,
                onToggleNightMode = nightMode.toggle,
                onPreviewWarmth = nightMode.previewWarmth,
                onCommitWarmth = nightMode.commitWarmth,
                onCancelPreview = nightMode.cancelPreview,
                onOpenSettings = onOpenNightModeSettings,
                onDismiss = {
                    nightMode.cancelPreview()
                    viewModel.setActiveSheet(ReaderSheetMode.NONE)
                },
            )
        }
        ReaderSheetMode.DICTIONARY -> {
            OfflineDictionarySheet(
                initialQuery = uiState.dictionaryQuery,
                installedPacks = uiState.installedDictionaries,
                bookGlossary = uiState.bookGlossary,
                palette = palette,
                onLookup = viewModel.dictionary::lookup,
                onConfigureDictionaries = onOpenDictionaries,
                onSaveGlossaryTerm = viewModel.dictionary::saveGlossaryTerm,
                onDeleteGlossaryTerm = viewModel.annotations::deleteAnnotation,
                onOpenExternalDictionary = { word ->
                    val launched = ExternalDictionaryLauncher.launchLookup(context, word)
                    if (!launched) {
                        viewModel.showFeedback("No external dictionary app installed")
                    }
                },
                onHighlightWord = { word, definition ->
                    viewModel.annotations.saveDictionaryAnnotation(word, definition, asHighlight = true)
                },
                onAddNoteWord = { word, definition ->
                    viewModel.annotations.saveDictionaryAnnotation(word, definition, asHighlight = false)
                },
                onCopyWord = { word ->
                    copyToClipboard(context, word)
                    viewModel.showFeedback("Copied '$word'")
                },
                onDismiss = { viewModel.setActiveSheet(ReaderSheetMode.NONE) },
            )
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Capsa Dictionary", text))
}
