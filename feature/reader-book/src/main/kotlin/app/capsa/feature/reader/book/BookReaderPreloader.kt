package app.capsa.feature.reader.book

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import androidx.annotation.MainThread
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.fonts.CapsaFontManager
import app.capsa.core.model.Annotation
import app.capsa.core.model.BookReaderEngine
import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import app.capsa.feature.reader.book.components.PrewarmedWebViewHandle
import app.capsa.feature.reader.book.components.createPrewarmedWebViewHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

internal data class LoadedChapterBundle(
    val rawHtml: String,
    val prevChapter: NeighborChapterPreview?,
    val nextChapter: NeighborChapterPreview?,
    val highlights: List<ChapterHighlightDecoration>,
    val styledHtml: String,
)

internal data class ChapterLoadRequest(
    val engine: BookReaderEngine,
    val safeIndex: Int,
    val totalUnits: Int,
    val unitLabel: String,
    val preferences: BookReaderPreferences,
    val annotations: List<Annotation>,
    val dbChapters: List<Chapter>,
    val fontManager: CapsaFontManager,
    val startAtEnd: Boolean = false,
    val initialPageFraction: Float = 0f,
    val initialPageOffset: Int = 0,
    val initialHudOverview: Boolean = false,
)

internal suspend fun loadStyledChapterBundle(
    request: ChapterLoadRequest,
): LoadedChapterBundle {
    val (rawHtml, prevChapter, nextChapter) = coroutineScope {
        val mainDeferred = async(Dispatchers.IO) {
            request.engine.loadChapterHtml(request.safeIndex)
        }
        val prevDeferred = if (request.safeIndex > 0) {
            async(Dispatchers.IO) {
                loadNeighborPreview(request, request.safeIndex - 1)
            }
        } else {
            null
        }
        val nextDeferred = if (request.safeIndex < request.totalUnits - 1) {
            async(Dispatchers.IO) {
                loadNeighborPreview(request, request.safeIndex + 1)
            }
        } else {
            null
        }
        Triple(mainDeferred.await(), prevDeferred?.await(), nextDeferred?.await())
    }
    val highlights = computeChapterHighlights(request.annotations, request.safeIndex, request.dbChapters)
    val installedFont = request.fontManager.findInstalledFont(request.preferences.fontFamily)
    val fontFaceCss = request.fontManager.buildReaderFontFaceCss(request.preferences.fontFamily)
    val styledHtml = withContext(Dispatchers.Default) {
        buildStyledReaderHtml(
            chapterTitle = request.unitLabel,
            chapterBodyHtml = rawHtml,
            preferences = request.preferences,
            highlights = highlights,
            startAtEnd = request.startAtEnd,
            initialPageFraction = request.initialPageFraction,
            initialPageOffset = request.initialPageOffset,
            installedFont = installedFont,
            customFontFaceCss = fontFaceCss,
            prevChapter = prevChapter,
            nextChapter = nextChapter,
            initialHudOverview = request.initialHudOverview,
        )
    }
    return LoadedChapterBundle(
        rawHtml = rawHtml,
        prevChapter = prevChapter,
        nextChapter = nextChapter,
        highlights = highlights,
        styledHtml = styledHtml,
    )
}

private suspend fun loadNeighborPreview(
    request: ChapterLoadRequest,
    neighborIndex: Int,
): NeighborChapterPreview? = runCatching {
    val title = request.engine.chapters.getOrNull(neighborIndex)?.title ?: "Ch. ${neighborIndex + 1}"
    NeighborChapterPreview(
        title = title,
        bodyHtml = request.engine.loadChapterHtml(neighborIndex),
        highlights = computeChapterHighlights(request.annotations, neighborIndex, request.dbChapters),
    )
}.getOrNull()

internal data class PreloadedBookSession(
    val work: Work,
    val primarySource: WorkSource,
    val dbChapters: List<Chapter>,
    val annotations: List<Annotation>,
    val preferences: BookReaderPreferences,
    val engine: LocalEpubReaderEngine,
    val resumeChapterIndex: Int,
    val resumePageOffset: Int,
    val unitLabel: String,
    val rawHtml: String,
    val prevChapter: NeighborChapterPreview?,
    val nextChapter: NeighborChapterPreview?,
    val highlights: List<ChapterHighlightDecoration>,
    val styledHtml: String,
    val cacheKey: PreloadCacheKey,
)

internal data class PreloadCacheKey(
    val workId: String,
    val sourceId: String,
    val chapterIndex: Int,
    val pageOffset: Int,
    val preferences: BookReaderPreferences,
    val annotationsHash: Int,
)

/**
 * Silently preloads the Library's "Continue Reading" EPUB engine, resume chapter HTML, and a
 * pre-rendered WebView container on app startup (and after returning to Library) so tapping the
 * Play button opens directly onto the exact resume page with zero spinner and zero cold-start lag.
 */
object BookReaderPreloader {
    private val prewarmMutex = Mutex()
    private val sessionRef = AtomicReference<PreloadedBookSession?>(null)
    private val webViewRef = AtomicReference<PrewarmedWebViewHandle?>(null)

    suspend fun prewarmContinueBook(
        appContext: Context,
        repository: CapsaRepository,
    ) {
        val ctx = appContext.applicationContext
        prewarmMutex.withLock {
            runCatching {
                val target = resolveContinueEpubTarget(repository) ?: return@withLock
                val existing = sessionRef.get()
                if (existing != null && existing.cacheKey == target.cacheKey && webViewRef.get() != null) {
                    return@withLock
                }
                val session = preloadSession(ctx, target) ?: return@withLock
                prewarmWebViewOnMain(ctx, session)
            }
        }
    }

    internal fun consumeSession(
        workId: String,
        requestedChapterIndex: Int,
    ): PreloadedBookSession? {
        val current = sessionRef.get() ?: return null
        if (current.work.id != workId) return null
        if (requestedChapterIndex >= 0) {
            // Reading from another chapter moves the resume position, so this session is out of date.
            clear()
            return null
        }
        return if (sessionRef.compareAndSet(current, null)) current else null
    }

    internal fun consumePrewarmedWebView(expectedHtml: String): PrewarmedWebViewHandle? {
        val current = webViewRef.get() ?: return null
        if (current.loadedHtml != expectedHtml) return null
        return if (webViewRef.compareAndSet(current, null)) current else null
    }

    @MainThread
    fun clear() {
        webViewRef.getAndSet(null)?.release()
        sessionRef.getAndSet(null)?.engine?.close()
    }

    /** Runs directly: the container is not attached to a window, so work posted to it would never run. */
    @MainThread
    private fun PrewarmedWebViewHandle.release() {
        container.releaseSnapshot()
        container.webView.stopLoading()
        container.webView.destroy()
    }

    private data class ContinueEpubTarget(
        val work: Work,
        val primarySource: WorkSource,
        val dbChapters: List<Chapter>,
        val annotations: List<Annotation>,
        val preferences: BookReaderPreferences,
        val resumeChapterIndex: Int,
        val resumePageOffset: Int,
        val cacheKey: PreloadCacheKey,
    )

    private suspend fun resolveContinueEpubTarget(
        repository: CapsaRepository,
    ): ContinueEpubTarget? = withContext(Dispatchers.IO) {
        val works = repository.observeLibraryWorks().first()
        val continueWork = works.firstOrNull { it.status == ReadingStatus.READING && it.progressPercent > 0f }
            ?: works.firstOrNull { it.status == ReadingStatus.READING }
            ?: works.firstOrNull()
            ?: return@withContext null
        if (continueWork.mediaType != MediaType.BOOK) return@withContext null

        val sources = repository.observeSourcesForWork(continueWork.id).first()
        val primarySource = selectPrimaryBookSource(sources) ?: return@withContext null
        if (primarySource.format != FileFormat.EPUB) return@withContext null
        val candidatePath = primarySource.localCachePath?.takeIf { it.isNotBlank() }
            ?: primarySource.uriOrRemoteId
        if (candidatePath.isBlank()) return@withContext null

        val dbChapters = repository.observeChaptersForWork(continueWork.id).first()
        val annotations = repository.observeAnnotationsForWork(continueWork.id).first()
        val prefs = repository.bookReaderPreferences.first()
        val totalUnits = dbChapters.size.coerceAtLeast(1)
        val (resumeIdx, resumePageOffset) = resolveInitialBookResume(
            requestedChapterIndex = -1,
            dbChapters = dbChapters,
            work = continueWork,
            totalUnits = totalUnits,
            isPdf = false,
        )
        val cacheKey = PreloadCacheKey(
            workId = continueWork.id,
            sourceId = primarySource.id,
            chapterIndex = resumeIdx,
            pageOffset = resumePageOffset,
            preferences = prefs,
            annotationsHash = annotations.hashCode(),
        )
        ContinueEpubTarget(
            work = continueWork,
            primarySource = primarySource,
            dbChapters = dbChapters,
            annotations = annotations,
            preferences = prefs,
            resumeChapterIndex = resumeIdx,
            resumePageOffset = resumePageOffset,
            cacheKey = cacheKey,
        )
    }

    /**
     * Stores the session itself instead of leaving that to the caller: a cancelled [withContext] drops
     * its result, which would leave the book file open with nothing left to close it.
     */
    private suspend fun preloadSession(
        appContext: Context,
        target: ContinueEpubTarget,
    ): PreloadedBookSession? = withContext(Dispatchers.IO) {
        val candidatePath = target.primarySource.localCachePath?.takeIf { it.isNotBlank() }
            ?: target.primarySource.uriOrRemoteId
        val engine = LocalEpubReaderEngine.openFromPathOrUri(
            context = appContext,
            pathOrUri = candidatePath,
            fallbackTitle = target.work.title,
        ) ?: return@withContext null
        var stored = false
        try {
            if (engine.chapters.isEmpty()) return@withContext null
            val session = buildSession(appContext, target, engine)
            ensureActive()
            sessionRef.getAndSet(session)?.engine?.close()
            stored = true
            session
        } finally {
            if (!stored) engine.close()
        }
    }

    private suspend fun buildSession(
        appContext: Context,
        target: ContinueEpubTarget,
        engine: LocalEpubReaderEngine,
    ): PreloadedBookSession {
        val totalUnits = engine.chapters.size
        val safeIndex = target.resumeChapterIndex.coerceIn(0, totalUnits - 1)
        val unitLabel = engine.chapters.getOrNull(safeIndex)?.title ?: "Ch. ${safeIndex + 1}"

        val bundle = loadStyledChapterBundle(
            ChapterLoadRequest(
                engine = engine,
                safeIndex = safeIndex,
                totalUnits = totalUnits,
                unitLabel = unitLabel,
                preferences = target.preferences,
                annotations = target.annotations,
                dbChapters = target.dbChapters,
                fontManager = CapsaFontManager.getInstance(appContext),
                startAtEnd = false,
                initialPageFraction = 0f,
                initialPageOffset = target.resumePageOffset,
                initialHudOverview = false,
            ),
        )

        return PreloadedBookSession(
            work = target.work,
            primarySource = target.primarySource,
            dbChapters = target.dbChapters,
            annotations = target.annotations,
            preferences = target.preferences,
            engine = engine,
            resumeChapterIndex = safeIndex,
            resumePageOffset = target.resumePageOffset,
            unitLabel = unitLabel,
            rawHtml = bundle.rawHtml,
            prevChapter = bundle.prevChapter,
            nextChapter = bundle.nextChapter,
            highlights = bundle.highlights,
            styledHtml = bundle.styledHtml,
            cacheKey = target.cacheKey,
        )
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun prewarmWebViewOnMain(
        appContext: Context,
        session: PreloadedBookSession,
    ) = withContext(Dispatchers.Main) {
        val wrapper = MutableContextWrapper(appContext)
        val metrics = appContext.resources.displayMetrics
        val palette = readerHtmlPalette(session.preferences.theme)
        val bgColorInt = android.graphics.Color.parseColor(palette.backgroundHex)
        val handle = createPrewarmedWebViewHandle(
            contextWrapper = wrapper,
            backgroundColorInt = bgColorInt,
            html = session.styledHtml,
            initialResourceProvider = session.engine::readResource,
            widthPx = metrics.widthPixels.coerceAtLeast(1),
            heightPx = metrics.heightPixels.coerceAtLeast(1),
        )
        webViewRef.getAndSet(handle)?.release()
    }
}
