package app.capsa.feature.reader.book

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.feature.reader.book.components.PaginatedEpubController
import app.capsa.feature.reader.book.components.PaginatedEpubWebView
import app.capsa.feature.reader.book.components.ReaderBottomHud
import app.capsa.feature.reader.book.components.ReaderChromePalette
import app.capsa.feature.reader.book.components.ReaderTopBar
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

    LaunchedEffect(uiState.readerPrefs) {
        if (uiState.activeContent is ActiveBookContent.Epub && uiState.styledHtml != null) {
            epubController.applyStyle(uiState.readerPrefs)
        }
    }

    DisposableEffect(workId) {
        onDispose { viewModel.persistSessionAndProgress() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvasBg),
    ) {
        ReaderCanvasContent(
            uiState = uiState,
            palette = palette,
            epubController = epubController,
            viewModel = viewModel,
        )

        if (!uiState.hudVisible &&
            uiState.activeContent !is ActiveBookContent.Loading &&
            uiState.activeContent !is ActiveBookContent.Unavailable
        ) {
            ReaderMinimalPageFooter(
                uiState = uiState,
                palette = palette,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        AnimatedVisibility(
            visible = uiState.hudVisible,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ReaderTopBar(
                bookTitle = uiState.bookTitle,
                unitLabel = uiState.unitLabel,
                isBookmarked = uiState.isBookmarked,
                palette = palette,
                onBack = {
                    viewModel.persistSessionAndProgress()
                    onBack()
                },
                onOpenToc = { viewModel.setActiveSheet(ReaderSheetMode.TOC_AND_SEARCH) },
                onToggleBookmark = viewModel::toggleBookmark,
                onOpenDictionary = { viewModel.setActiveSheet(ReaderSheetMode.DICTIONARY) },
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
                isPdf = uiState.isPdf,
                currentChapterIndex = uiState.currentIndex,
                totalChapters = uiState.totalUnits,
                currentVirtualPage = uiState.currentVirtualPage,
                totalVirtualPages = uiState.totalVirtualPages,
                overallProgressFraction = uiState.overallProgressFraction,
                preferences = uiState.readerPrefs,
                palette = palette,
                onSeekPage = { target ->
                    if (uiState.isPdf) {
                        viewModel.selectUnit(target)
                    } else {
                        epubController.goToPage(target, animated = false)
                    }
                },
                onPrevPage = {
                    if (uiState.isPdf) {
                        if (uiState.currentIndex > 0) viewModel.selectUnit(uiState.currentIndex - 1)
                    } else {
                        epubController.prevPage()
                    }
                },
                onNextPage = {
                    if (uiState.isPdf) {
                        if (uiState.currentIndex < uiState.totalUnits - 1) {
                            viewModel.selectUnit(uiState.currentIndex + 1)
                        }
                    } else {
                        epubController.nextPage()
                    }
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
                onSelectTheme = { theme ->
                    viewModel.updatePreferences { prefs -> prefs.copy(theme = theme) }
                },
                onOpenTypography = { viewModel.setActiveSheet(ReaderSheetMode.TYPOGRAPHY) },
                onOpenAnnotations = { viewModel.setActiveSheet(ReaderSheetMode.ANNOTATIONS) },
            )
        }
    }

    ReaderModalSheets(
        uiState = uiState,
        palette = palette,
        context = context,
        viewModel = viewModel,
    )
}

@Composable
private fun ReaderCanvasContent(
    uiState: BookReaderUiState,
    palette: ReaderChromePalette,
    epubController: PaginatedEpubController,
    viewModel: BookReaderViewModel,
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
                    canvasColor = palette.canvasBg,
                    controller = epubController,
                    resourceProvider = content.engine::readResource,
                    onToggleHud = viewModel::toggleHud,
                    onPaginationChanged = viewModel::onPaginationChanged,
                    onRequestNextChapter = viewModel::requestNextChapter,
                    onRequestPrevChapter = viewModel::requestPrevChapter,
                    onLookupWord = viewModel::lookupWord,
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
private fun ReaderMinimalPageFooter(
    uiState: BookReaderUiState,
    palette: ReaderChromePalette,
    modifier: Modifier = Modifier,
) {
    val pct = (uiState.overallProgressFraction * 100f).roundToInt().coerceIn(0, 100)
    val footerText = if (uiState.isPdf) {
        "Page ${uiState.currentIndex + 1} of ${uiState.totalUnits}  ·  $pct%"
    } else {
        val pagePart = "Page ${uiState.currentVirtualPage + 1} of ${uiState.totalVirtualPages}"
        val chapterPart = "Ch. ${uiState.currentIndex + 1}/${uiState.totalUnits}"
        "$pagePart  ·  $chapterPart  ·  $pct%"
    }
    Text(
        text = footerText,
        color = palette.muted.copy(alpha = 0.72f),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 10.dp, start = 20.dp, end = 20.dp),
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
) {
    when (uiState.activeSheet) {
        ReaderSheetMode.NONE -> Unit
        ReaderSheetMode.TOC_AND_SEARCH -> {
            TocAndSearchSheet(
                bookTitle = uiState.bookTitle,
                chapters = uiState.tocEntries,
                chapterPageCounts = uiState.chapterPageCounts,
                currentIndex = uiState.currentIndex,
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
                onAddAnnotation = viewModel::addAnnotation,
                onDeleteAnnotation = viewModel::deleteAnnotation,
                onDismiss = { viewModel.setActiveSheet(ReaderSheetMode.NONE) },
            )
        }
        ReaderSheetMode.DICTIONARY -> {
            val dictionaryPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments(),
            ) { uris ->
                if (uris.isNotEmpty()) {
                    viewModel.dictionary.importUris(uris)
                }
            }
            OfflineDictionarySheet(
                initialQuery = uiState.dictionaryQuery,
                installedPacks = uiState.installedDictionaries,
                bookGlossary = uiState.bookGlossary,
                palette = palette,
                onLookup = viewModel.dictionary::lookup,
                onImportPacks = { dictionaryPicker.launch(arrayOf("*/*")) },
                onDeletePack = viewModel.dictionary::deletePack,
                onSaveGlossaryTerm = viewModel.dictionary::saveGlossaryTerm,
                onDeleteGlossaryTerm = viewModel::deleteAnnotation,
                onOpenExternalDictionary = { word ->
                    val launched = ExternalDictionaryLauncher.launchLookup(context, word)
                    if (!launched) {
                        viewModel.showFeedback("No external dictionary app installed")
                    }
                },
                onHighlightWord = { word, definition ->
                    viewModel.saveDictionaryAnnotation(word, definition, asHighlight = true)
                },
                onAddNoteWord = { word, definition ->
                    viewModel.saveDictionaryAnnotation(word, definition, asHighlight = false)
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
