package app.capsa.feature.reader.book

import android.content.Context
import android.net.Uri
import app.capsa.core.model.BookChapterEntry
import app.capsa.core.model.BookReaderEngine
import app.capsa.core.model.BookResource
import app.capsa.core.model.BookSearchHit
import app.capsa.core.security.EpubMarkupSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin local EPUB reader engine implementing [BookReaderEngine].
 *
 * Parses `META-INF/container.xml`, OPF `<manifest>` + `<spine>`, and EPUB2 NCX / EPUB3 Nav
 * tables of contents with XXE-safe XML parsing, Zip Slip path validation, script/tracker
 * sanitization, and offline synthetic-origin image streaming (`https://capsa.local/epub-res/`).
 */
class LocalEpubReaderEngine private constructor(
    private val zipFile: ZipFile,
    private val tempFileToDelete: File?,
    override val bookTitle: String,
    override val chapters: List<BookChapterEntry>,
    override val language: String?,
) : BookReaderEngine {

    private val zipLock = Any()
    private val entryLookup: Map<String, ZipEntry> = EpubArchiveLoader.indexZipEntries(zipFile)
    private val chapterPlainTextCache = mutableMapOf<Int, String>()
    private val chapterImageCountCache = mutableMapOf<Int, Int>()
    private val chapterHtmlCache = object : LinkedHashMap<Int, String>(CHAPTER_HTML_CACHE_CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, String>?): Boolean =
            size > MAX_CACHED_CHAPTER_HTML
    }

    override suspend fun loadChapterHtml(chapterIndex: Int): String = withContext(Dispatchers.IO) {
        if (chapters.isEmpty()) {
            return@withContext "<p>This EPUB archive does not contain readable chapters.</p>"
        }
        val safeIndex = chapterIndex.coerceIn(0, chapters.lastIndex)
        synchronized(chapterHtmlCache) {
            chapterHtmlCache[safeIndex]?.let { return@withContext it }
        }
        val entry = chapters[safeIndex]
        val zipEntry = findEntry(entry.href)
            ?: return@withContext "<p>Chapter content could not be located inside the EPUB archive.</p>"

        val rawHtml = readEntryText(zipEntry, MAX_CHAPTER_BYTES)
        val bodyHtml = EpubXmlParsers.extractBodyHtml(rawHtml)
        val baseDir = entry.href.substringBeforeLast('/', missingDelimiterValue = "")
        // Sanitize first: it blanks remote URLs, and rewritten local images use an https:// origin.
        val sanitized = rewriteLocalImageUrls(EpubXmlParsers.sanitizeChapterHtml(bodyHtml), baseDir)
        synchronized(chapterHtmlCache) {
            chapterHtmlCache[safeIndex] = sanitized
        }
        sanitized
    }

    override fun readResource(archivePath: String): BookResource? {
        val normalized = EpubXmlParsers.normalizeArchivePath(archivePath) ?: return null
        val mime = EpubXmlParsers.imageMimeTypeForPath(normalized) ?: return null
        val zipEntry = findEntry(normalized) ?: return null
        val bytes = readEntryBytes(zipEntry, MAX_RESOURCE_BYTES) ?: return null
        if (bytes.isEmpty()) return null
        return BookResource(mimeType = mime, bytes = bytes)
    }

    override suspend fun search(query: String): List<BookSearchHit> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val needleLower = trimmed.lowercase(Locale.ROOT)
        val results = mutableListOf<BookSearchHit>()

        for (chapter in chapters) {
            val remaining = MAX_SEARCH_HITS - results.size
            if (remaining <= 0) break
            results += searchSingleChapter(chapter, needleLower, trimmed.length, remaining)
        }
        results
    }

    /**
     * Estimates virtual page count per spine chapter from visible text length (~1150 chars/page)
     * and embedded full-page images (e.g. Cover, Title Page, Map), matching mobile EPUB pagination
     * before Chromium measures the exact font layout.
     */
    fun estimateChapterPageCount(chapterIndex: Int): Int {
        val chapter = chapters.getOrNull(chapterIndex) ?: return 1
        val plain = readChapterPlainText(chapter)
        val imageCount = chapterImageCountCache[chapter.index] ?: 0
        if (plain.length < IMAGE_CHAPTER_TEXT_THRESHOLD && imageCount > 0) {
            return imageCount.coerceAtLeast(1)
        }
        if (plain.isBlank()) return 1
        return ((plain.length + CHARS_PER_VIRTUAL_PAGE - 1) / CHARS_PER_VIRTUAL_PAGE).coerceAtLeast(1)
    }

    override fun close() {
        synchronized(zipLock) {
            runCatching { zipFile.close() }
        }
        tempFileToDelete?.let { runCatching { it.delete() } }
    }

    private fun searchSingleChapter(
        chapter: BookChapterEntry,
        needleLower: String,
        queryLength: Int,
        maxHits: Int,
    ): List<BookSearchHit> {
        val plain = readChapterPlainText(chapter)
        if (plain.isEmpty()) return emptyList()

        val lowerPlain = plain.lowercase(Locale.ROOT)
        val chapterLimit = min(MAX_HITS_PER_CHAPTER, maxHits)
        val hits = mutableListOf<BookSearchHit>()
        var searchFrom = 0

        while (searchFrom < lowerPlain.length && hits.size < chapterLimit) {
            val matchIdx = lowerPlain.indexOf(needleLower, startIndex = searchFrom)
            if (matchIdx < 0) break
            hits += BookSearchHit(
                chapterIndex = chapter.index,
                chapterTitle = chapter.title,
                snippet = buildSearchSnippet(plain, matchIdx, queryLength),
            )
            searchFrom = matchIdx + queryLength
        }
        return hits
    }

    private fun readChapterPlainText(chapter: BookChapterEntry): String =
        chapterPlainTextCache.getOrPut(chapter.index) {
            val zipEntry = findEntry(chapter.href) ?: return@getOrPut ""
            val rawHtml = readEntryText(zipEntry, MAX_CHAPTER_BYTES)
            val bodyHtml = EpubXmlParsers.extractBodyHtml(rawHtml)
            chapterImageCountCache[chapter.index] = EpubArchiveLoader.countImageElements(bodyHtml)
            EpubXmlParsers.stripHtmlToPlainText(bodyHtml)
        }

    private fun buildSearchSnippet(plain: String, matchIdx: Int, queryLength: Int): String {
        val start = max(0, matchIdx - 48)
        val end = min(plain.length, matchIdx + queryLength + 72)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < plain.length) "…" else ""
        return (prefix + plain.substring(start, end).trim() + suffix)
            .replace(Regex("\\s+"), " ")
    }

    private fun findEntry(href: String): ZipEntry? {
        val normalized = EpubXmlParsers.resolveRelativePath("", href) ?: return null
        return entryLookup[normalized] ?: entryLookup[normalized.lowercase(Locale.ROOT)]
    }

    private fun readEntryText(entry: ZipEntry, maxBytes: Int): String {
        val bytes = readEntryBytes(entry, maxBytes) ?: return ""
        return EpubMarkupSanitizer.decodeMarkup(bytes)
    }

    private fun readEntryBytes(entry: ZipEntry, maxBytes: Int): ByteArray? {
        if (entry.size > maxBytes) return null
        return synchronized(zipLock) {
            runCatching {
                zipFile.getInputStream(entry).use { input ->
                    EpubXmlParsers.readBoundedBytes(input, maxBytes)
                }
            }.getOrNull()
        }
    }

    private fun rewriteLocalImageUrls(html: String, baseDir: String): String {
        val imgRegex = Regex(
            pattern = """(<(?:img|image)\b[^>]*?\b(?:src|xlink:href|href)\s*=\s*)(["'])([^"']+)\2""",
            option = RegexOption.IGNORE_CASE,
        )
        return imgRegex.replace(html) { match ->
            resolveLocalImageUrlMatch(
                fullMatch = match.value,
                prefix = match.groupValues[1],
                quote = match.groupValues[2],
                rawSrc = match.groupValues[3].trim(),
                baseDir = baseDir,
            )
        }
    }

    private fun resolveLocalImageUrlMatch(
        fullMatch: String,
        prefix: String,
        quote: String,
        rawSrc: String,
        baseDir: String,
    ): String {
        if (rawSrc.startsWith("data:", ignoreCase = true)) return fullMatch
        if (isRemoteImageUrl(rawSrc)) return "$prefix$quote$quote"

        val resolved = EpubXmlParsers.resolveRelativePath(baseDir, rawSrc)
        val imgEntry = resolved?.let { findEntry(it) }
        val mime = resolved?.let { EpubXmlParsers.imageMimeTypeForPath(it) }
        if (resolved != null && imgEntry != null && mime != null) {
            val encodedPath = EpubArchiveLoader.encodeArchivePathForUrl(resolved)
            return "$prefix$quote$EPUB_RESOURCE_BASE_URL$encodedPath$quote"
        }
        return "$prefix$quote$quote"
    }

    private fun isRemoteImageUrl(src: String): Boolean =
        src.startsWith("http://", ignoreCase = true) ||
            src.startsWith("https://", ignoreCase = true) ||
            src.startsWith("//")

    companion object {
        internal const val EPUB_RESOURCE_BASE_URL = "https://capsa.local/epub-res/"
        private const val MAX_CHAPTER_BYTES = 5 * 1024 * 1024
        private const val MAX_RESOURCE_BYTES = 20 * 1024 * 1024
        private const val IMAGE_CHAPTER_TEXT_THRESHOLD = 40
        private const val CHARS_PER_VIRTUAL_PAGE = 1150
        private const val MAX_SEARCH_HITS = 60
        private const val MAX_HITS_PER_CHAPTER = 4
        private const val MAX_CACHED_CHAPTER_HTML = 8
        private const val CHAPTER_HTML_CACHE_CAPACITY = 12

        fun open(
            file: File,
            fallbackTitle: String,
            deleteOnClose: Boolean = false,
        ): LocalEpubReaderEngine {
            val zip = ZipFile(file)
            return try {
                val parsed = EpubArchiveLoader.parseStructure(zip, fallbackTitle)
                LocalEpubReaderEngine(
                    zipFile = zip,
                    tempFileToDelete = if (deleteOnClose) file else null,
                    bookTitle = parsed.title,
                    chapters = parsed.chapters,
                    language = parsed.language,
                )
            } catch (t: Throwable) {
                runCatching { zip.close() }
                if (deleteOnClose) runCatching { file.delete() }
                throw t
            }
        }

        suspend fun openFromPathOrUri(
            context: Context,
            pathOrUri: String,
            fallbackTitle: String,
        ): LocalEpubReaderEngine? = openOnIo {
            if (pathOrUri.isBlank()) return@openOnIo null

            val resolvedLocalFile = resolveLocalFile(pathOrUri)
            if (resolvedLocalFile != null) {
                return@openOnIo openLocalFile(resolvedLocalFile, fallbackTitle)
            }
            if (pathOrUri.startsWith("content://")) {
                return@openOnIo openContentUri(context, Uri.parse(pathOrUri), fallbackTitle)
            }
            null
        }

        private fun resolveLocalFile(pathOrUri: String): File? = when {
            pathOrUri.startsWith("file://") -> Uri.parse(pathOrUri).path?.let { File(it) }
            !pathOrUri.contains("://") -> File(pathOrUri)
            else -> null
        }

        private fun openLocalFile(file: File, fallbackTitle: String): LocalEpubReaderEngine? {
            if (!file.exists() || !file.isFile) return null
            return runCatching { open(file, fallbackTitle) }.getOrNull()
        }

        private fun openContentUri(
            context: Context,
            uri: Uri,
            fallbackTitle: String,
        ): LocalEpubReaderEngine? {
            val tempFile = File.createTempFile("capsa_epub_", ".epub", context.cacheDir)
            val copied = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                    true
                } ?: false
            }.getOrDefault(false)

            if (!copied) {
                runCatching { tempFile.delete() }
                return null
            }
            return runCatching {
                open(tempFile, fallbackTitle, deleteOnClose = true)
            }.getOrNull()
        }
    }
}
