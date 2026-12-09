package app.capsa.feature.reader.book

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import app.capsa.core.model.BookProgressBarMode
import app.capsa.feature.reader.book.components.PaginatedEpubController
import app.capsa.feature.reader.book.components.PaginatedEpubWebView
import app.capsa.feature.reader.book.components.ReaderBottomHud
import app.capsa.feature.reader.book.components.ReaderChromePalette
import app.capsa.feature.reader.book.components.ReaderNotePopover
import app.capsa.feature.reader.book.components.ReaderSelectionMenu
import app.capsa.feature.reader.book.components.ReaderTopBar
import app.capsa.feature.reader.book.components.ReaderTranslationPopover
import app.capsa.feature.reader.book.components.SelectionNoteDialog
import app.capsa.feature.reader.book.components.StaticPdfCanvas
import app.capsa.feature.reader.book.components.rememberReaderChromePalette
import app.capsa.feature.reader.book.dictionary.ExternalDictionaryLauncher
import app.capsa.feature.reader.book.sheets.AnnotationsSheet
import app.capsa.feature.reader.book.sheets.OfflineDictionarySheet
import app.capsa.feature.reader.book.sheets.TocAndSearchSheet
import app.capsa.feature.reader.book.sheets.TypographySettingsSheet
import kotlin.math.roundToInt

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
    initialChapterIndex: Int = 0,
    repository: CapsaRepository,
    onBack: () -> Unit,
    onOpenEbookReadingSettings: () -> Unit = {},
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
    val palette = rememberReaderChromePalette(uiState.readerPrefs.theme)
    val epubController = remember(workId) { PaginatedEpubController() }
    val fontManager = remember(context) { CapsaFontManager.getInstance(context) }
    val installedFonts by fontManager.installedFonts.collectAsStateWithLifecycle()
    var readerContainerSize by remember { mutableStateOf(IntSize.Zero) }
    var epubZoomScale by remember(workId) { mutableFloatStateOf(1f) }

    BookReaderSideEffects(
        workId = workId,
        uiState = uiState,
        installedFonts = installedFonts,
        fontManager = fontManager,
        epubController = epubController,
        viewModel = viewModel,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { readerContainerSize = it }
            .background(if (uiState.hudVisible) palette.overviewBg else palette.canvasBg),
    ) {
        ReaderCanvasContent(
            uiState = uiState,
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
            ReaderMinimalPageFooter(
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
            visible = uiState.hudVisible,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ReaderTopBar(
                bookTitle = uiState.bookTitle,
                isBookmarked = uiState.isBookmarked,
                palette = palette,
                onBack = {
                    viewModel.persistSessionAndProgress()
                    onBack()
                },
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
            visible = uiState.hudVisible,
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
                onOpenAppearance = { viewModel.setActiveSheet(ReaderSheetMode.TYPOGRAPHY) },
                onOpenAnnotations = { viewModel.setActiveSheet(ReaderSheetMode.ANNOTATIONS) },
            )
        }
    }

    ReaderModalSheets(
        uiState = uiState,
        palette = palette,
        context = context,
        viewModel = viewModel,
        onOpenDictionaries = onOpenDictionaries,
    )
}

@Composable
private fun BookReaderSideEffects(
    workId: String,
    uiState: BookReaderUiState,
    installedFonts: List<InstalledFont>,
    fontManager: CapsaFontManager,
    epubController: PaginatedEpubController,
    viewModel: BookReaderViewModel,
) {
    LaunchedEffect(uiState.readerPrefs, installedFonts) {
        if (uiState.activeContent is ActiveBookContent.Epub && uiState.styledHtml != null) {
            val installedFont = fontManager.findInstalledFont(uiState.readerPrefs.fontFamily)
            val fontFaceCss = fontManager.buildReaderFontFaceCss(uiState.readerPrefs.fontFamily)
            epubController.applyStyle(
                preferences = uiState.readerPrefs,
                installedFont = installedFont,
                fontFaceCss = fontFaceCss,
            )
        }
    }

    LaunchedEffect(uiState.hudVisible) {
        if (uiState.activeContent is ActiveBookContent.Epub && uiState.styledHtml != null) {
            epubController.setHudOverview(active = uiState.hudVisible, animated = true)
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
                viewModel.setActiveSheet(
                    mode = ReaderSheetMode.TOC_AND_SEARCH,
                    initialTocSearch = searchPhrase,
                )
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
    palette: ReaderChromePalette,
    epubController: PaginatedEpubController,
    viewModel: BookReaderViewModel,
    onZoomChanged: (Float) -> Unit,
) {
    when (val content = uiState.activeContent) {
        ActiveBookContent.Loading -> CenteredLoadingIndicator(palette = palette)
        is ActiveBookContent.Unavailable -> UnavailableBookNotice(
            message = content.message,
            palette = palette,
        )
        is ActiveBookContent.Epub -> {
            val html = uiState.styledHtml
            if (html != null) {
                PaginatedEpubWebView(
                    html = html,
                    canvasColor = if (uiState.hudVisible) palette.overviewBg else palette.canvasBg,
                    controller = epubController,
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
                CenteredLoadingIndicator(palette = palette)
            }
        }
        is ActiveBookContent.Pdf -> {
            StaticPdfCanvas(
                renderer = content.renderer,
                pageIndex = uiState.currentIndex,
                canvasBg = palette.canvasBg,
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
private fun CenteredLoadingIndicator(palette: ReaderChromePalette) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = palette.accent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(28.dp),
        )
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
private fun ReaderMinimalPageFooter(
    uiState: BookReaderUiState,
    palette: ReaderChromePalette,
    modifier: Modifier = Modifier,
) {
    val pct = (uiState.overallProgressFraction * 100f).roundToInt().coerceIn(0, 100)
    val footerText = when {
        uiState.isPdf -> "Page ${uiState.currentIndex + 1} of ${uiState.totalUnits}  ·  $pct%"
        uiState.readerPrefs.progressBarMode == BookProgressBarMode.BOOK -> {
            val totalBook = computeBookTotalPages(
                totalUnits = uiState.totalUnits,
                currentIndex = uiState.currentIndex,
                currentChapterPages = uiState.totalVirtualPages,
                chapterPageCounts = uiState.chapterPageCounts,
            )
            val currentBook = computeBookCurrentPageIndex(
                currentIndex = uiState.currentIndex,
                currentVirtualPage = uiState.currentVirtualPage,
                currentChapterPages = uiState.totalVirtualPages,
                chapterPageCounts = uiState.chapterPageCounts,
            )
            val bookPct = if (totalBook <= 1) {
                100
            } else {
                (((currentBook + 1).toFloat() / totalBook.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
            }
            "Page ${currentBook + 1} of $totalBook  ·  $bookPct%"
        }
        else -> {
            val pagePart = "Page ${uiState.currentVirtualPage + 1} of ${uiState.totalVirtualPages}"
            val chapterPart = "Ch. ${uiState.currentIndex + 1}/${uiState.totalUnits}"
            "$pagePart  ·  $chapterPart  ·  $pct%"
        }
    }
    Text(
        text = footerText,
        color = palette.muted.copy(alpha = 0.72f),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            fontFeatureSettings = "tnum",
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 8.dp, start = 16.dp, end = 16.dp)
            .background(palette.canvasBg)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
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
    palette: ReaderChromePalette,
    context: Context,
    viewModel: BookReaderViewModel,
    onOpenDictionaries: () -> Unit,
) {
    when (uiState.activeSheet) {
        ReaderSheetMode.NONE -> Unit
        ReaderSheetMode.TOC_AND_SEARCH -> {
            TocAndSearchSheet(
                bookTitle = uiState.bookTitle,
                chapters = uiState.tocEntries,
                chapterPageCounts = uiState.chapterPageCounts,
                currentIndex = uiState.currentIndex,
                initialSearchQuery = uiState.tocInitialSearchQuery,
                palette = palette,
                canSearch = uiState.canSearchInBook,
                onSearch = viewModel::searchInBook,
                onSelectChapter = viewModel::selectUnit,
                onDismiss = { viewModel.setActiveSheet(ReaderSheetMode.NONE) },
            )
        }
        ReaderSheetMode.TYPOGRAPHY -> {
            TypographySettingsSheet(
                preferences = uiState.readerPrefs,
                palette = palette,
                onUpdatePreferences = { updated -> viewModel.updatePreferences { updated } },
                onDismiss = { viewModel.setActiveSheet(ReaderSheetMode.NONE) },
            )
        }
        ReaderSheetMode.ANNOTATIONS -> {
            AnnotationsSheet(
                annotations = uiState.annotations,
                currentChapterLabel = uiState.unitLabel,
                palette = palette,
                onJumpToAnnotation = viewModel::jumpToAnnotation,
                onAddAnnotation = viewModel.annotations::addAnnotation,
                onDeleteAnnotation = viewModel.annotations::deleteAnnotation,
                onDismiss = { viewModel.setActiveSheet(ReaderSheetMode.NONE) },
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
