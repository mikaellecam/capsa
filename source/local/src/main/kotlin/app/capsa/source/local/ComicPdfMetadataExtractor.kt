package app.capsa.source.local

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import app.capsa.core.model.MediaType
import app.capsa.core.security.PreImportSecurityGate
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlin.math.roundToInt

internal object ComicPdfMetadataExtractor {
    private const val MAX_XML_BYTES = 2L * 1024L * 1024L
    private const val IMAGE_HEADER_BYTES = 32
    private const val PDF_COVER_ASPECT_FACTOR = 1.5f

    private val WEBTOON_HINTS = listOf("webtoon", "manhwa", "long strip")
    private val BRACKET_TAG_REGEX = Regex("""(\[[^\]]*]|\([^)]*\))""")
    private val VOLUME_REGEX = Regex("""(?i)\b(?:vol\.?|volume|v)\s*0*(\d+(?:\.\d+)?)""")
    private val CHAPTER_REGEX = Regex("""(?i)(?:\b(?:ch\.?|chapter|ep\.?|episode|c)|#)\s*0*(\d+(?:\.\d+)?)""")
    private val TRAILING_SEPARATOR_REGEX = Regex("""[\s\-–—:]+$""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun extractCbz(
        cbzFile: File,
        displayName: String,
        coverTargetFile: File,
    ): ExtractedMetadata {
        val parsedName = parseComicFilename(displayName)
        return runCatching {
            ZipFile(cbzFile).use { zip ->
                extractCbzFromZip(zip, displayName, parsedName, coverTargetFile)
            }
        }.getOrElse {
            extractGenericComic(displayName)
        }
    }

    fun extractPdf(
        pdfFile: File,
        displayName: String,
        coverTargetFile: File,
    ): ExtractedMetadata {
        val title = LocalImportSupport.stripExtension(displayName)
        val (pageCount, savedCoverPath) = renderPdfInfo(pdfFile, coverTargetFile)
        return ExtractedMetadata(
            mediaType = MediaType.BOOK,
            title = title,
            coverLocalPath = savedCoverPath,
            pageCount = pageCount,
            initialChapterLabel = if (pageCount > 0) "1 / $pageCount pages" else "PDF Document",
        )
    }

    fun extractGenericComic(displayName: String): ExtractedMetadata {
        val parsed = parseComicFilename(displayName)
        val label = buildComicChapterLabel(parsed.volume, parsed.chapter ?: 1f, pageCount = 0)
        return ExtractedMetadata(
            mediaType = MediaType.MANGA,
            title = parsed.seriesTitle,
            chapterNumber = parsed.chapter ?: 1f,
            volumeNumber = parsed.volume,
            initialChapterLabel = label,
        )
    }

    fun parseComicFilename(fileName: String): ParsedComicFilename {
        val noExt = fileName.substringBeforeLast('.')
        val cleaned = noExt
            .replace(BRACKET_TAG_REGEX, " ")
            .replace('_', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

        val volMatch = VOLUME_REGEX.find(cleaned)
        val chMatch = CHAPTER_REGEX.find(cleaned)
        val volume = volMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()
        val chapter = chMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()

        var title = cleaned
        volMatch?.let { title = title.replace(it.value, " ") }
        chMatch?.let { title = title.replace(it.value, " ") }
        title = title
            .replace(TRAILING_SEPARATOR_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

        return ParsedComicFilename(
            seriesTitle = title.ifBlank { LocalImportSupport.stripExtension(fileName) },
            volume = volume,
            chapter = chapter,
        )
    }

    private fun extractCbzFromZip(
        zip: ZipFile,
        displayName: String,
        parsedName: ParsedComicFilename,
        coverTargetFile: File,
    ): ExtractedMetadata {
        val scan = scanCbzEntries(zip)
        val savedCoverPath = extractFirstImageCover(zip, scan.imageEntries.firstOrNull(), coverTargetFile)
        return buildCbzMetadata(
            displayName = displayName,
            parsedName = parsedName,
            comicInfo = scan.comicInfo,
            pageCount = scan.imageEntries.size,
            savedCoverPath = savedCoverPath,
        )
    }

    private fun scanCbzEntries(zip: ZipFile): CbzScanResult {
        var comicInfo: ComicInfoData? = null
        val imageEntries = mutableListOf<ZipEntry>()
        val entries = zip.entries().iterator().asSequence()
            .filter { !it.isDirectory && !PreImportSecurityGate.isZipSlipPath(it.name) }
            .sortedWith(compareBy(LocalImportSupport.naturalComparator) { it.name })
            .toList()

        for (entry in entries) {
            if (isComicInfoEntry(entry.name)) {
                comicInfo = readComicInfoIfSafe(zip, entry) ?: comicInfo
            } else if (isSupportedImageEntry(zip, entry)) {
                imageEntries.add(entry)
            }
        }
        return CbzScanResult(comicInfo = comicInfo, imageEntries = imageEntries)
    }

    private fun isComicInfoEntry(entryName: String): Boolean {
        val lower = entryName.lowercase(Locale.ROOT)
        return lower == "comicinfo.xml" || lower.endsWith("/comicinfo.xml")
    }

    private fun readComicInfoIfSafe(zip: ZipFile, entry: ZipEntry): ComicInfoData? {
        if (entry.size > MAX_XML_BYTES) return null
        return runCatching {
            zip.getInputStream(entry).use { parseComicInfoXml(it) }
        }.getOrNull()
    }

    private fun isSupportedImageEntry(zip: ZipFile, entry: ZipEntry): Boolean {
        val header = LocalImportSupport.readEntryHeader(zip, entry, IMAGE_HEADER_BYTES)
        return PreImportSecurityGate.isSupportedImageMagic(header)
    }

    private fun extractFirstImageCover(
        zip: ZipFile,
        firstImage: ZipEntry?,
        coverTargetFile: File,
    ): String? {
        if (firstImage == null || firstImage.size > LocalImportSupport.MAX_COVER_RAW_BYTES) {
            return null
        }
        val bytes = zip.getInputStream(firstImage).use { it.readBytes() }
        return if (LocalImportSupport.saveSafeCoverThumbnail(bytes, coverTargetFile)) {
            coverTargetFile.absolutePath
        } else {
            null
        }
    }

    private fun buildCbzMetadata(
        displayName: String,
        parsedName: ParsedComicFilename,
        comicInfo: ComicInfoData?,
        pageCount: Int,
        savedCoverPath: String?,
    ): ExtractedMetadata {
        val title = comicInfo?.series?.takeIf { it.isNotBlank() }
            ?: comicInfo?.title?.takeIf { it.isNotBlank() }
            ?: parsedName.seriesTitle
        val authors = extractComicAuthors(comicInfo)
        val tags = extractComicTags(comicInfo)
        val volume = comicInfo?.volume ?: parsedName.volume
        val number = comicInfo?.number ?: parsedName.chapter ?: 1f
        val chapterTitle = comicInfo?.title?.takeIf { it.isNotBlank() && it != title }
            ?: buildComicChapterLabel(volume, number, pageCount)

        return ExtractedMetadata(
            mediaType = detectComicMediaType(displayName, tags),
            title = title,
            authors = authors,
            description = comicInfo?.summary?.takeIf { it.isNotBlank() },
            tags = tags,
            coverLocalPath = savedCoverPath,
            pageCount = pageCount,
            chapterNumber = number,
            volumeNumber = volume,
            initialChapterLabel = chapterTitle,
        )
    }

    private fun extractComicAuthors(comicInfo: ComicInfoData?): List<String> = buildList {
        comicInfo?.writer?.takeIf { it.isNotBlank() }?.let { add(it) }
        comicInfo?.penciller?.takeIf { it.isNotBlank() }?.let { add(it) }
    }.distinct()

    private fun extractComicTags(comicInfo: ComicInfoData?): List<String> = comicInfo?.genres
        ?.split(',', ';')
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.distinct()
        .orEmpty()

    private fun detectComicMediaType(displayName: String, tags: List<String>): MediaType {
        val lowerHints = (displayName + " " + tags.joinToString(" ")).lowercase(Locale.ROOT)
        val isWebtoon = WEBTOON_HINTS.any { hint -> lowerHints.contains(hint) }
        return if (isWebtoon) MediaType.WEBTOON else MediaType.MANGA
    }

    private fun renderPdfInfo(pdfFile: File, coverTargetFile: File): Pair<Int, String?> =
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount
                    val cover = if (count > 0) {
                        renderPdfFirstPageOrNull(renderer, coverTargetFile)
                    } else {
                        null
                    }
                    count to cover
                }
            }
        }.getOrDefault(0 to null)

    private fun renderPdfFirstPageOrNull(renderer: PdfRenderer, coverTargetFile: File): String? =
        runCatching { renderPdfFirstPage(renderer, coverTargetFile) }.getOrNull()

    private fun renderPdfFirstPage(renderer: PdfRenderer, coverTargetFile: File): String =
        renderer.openPage(0).use { page ->
            val rawW = page.width.coerceAtLeast(1)
            val rawH = page.height.coerceAtLeast(1)
            val maxDim = LocalImportSupport.MAX_COVER_DIMENSION_PX
            val maxHeight = (maxDim * PDF_COVER_ASPECT_FACTOR).toInt()
            val scale = minOf(
                maxDim.toFloat() / rawW.toFloat(),
                maxHeight.toFloat() / rawH.toFloat(),
                2f,
            ).coerceAtLeast(0.1f)
            val targetW = (rawW * scale).roundToInt().coerceIn(1, maxDim)
            val targetH = (rawH * scale).roundToInt().coerceIn(1, maxHeight)
            renderPageBitmapToJpeg(page, targetW, targetH, coverTargetFile)
        }

    private fun renderPageBitmapToJpeg(
        page: PdfRenderer.Page,
        width: Int,
        height: Int,
        coverTargetFile: File,
    ): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).drawColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            FileOutputStream(coverTargetFile).use { out ->
                bitmap.compress(
                    Bitmap.CompressFormat.JPEG,
                    LocalImportSupport.COVER_JPEG_QUALITY,
                    out,
                )
            }
            return coverTargetFile.absolutePath
        } finally {
            bitmap.recycle()
        }
    }

    private fun parseComicInfoXml(input: InputStream): ComicInfoData {
        val parser = LocalImportSupport.createSafeXmlPullParser(input)
        val info = ComicInfoData()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                handleComicInfoTag(parser, info)
            }
            event = parser.next()
        }
        return info
    }

    private fun handleComicInfoTag(parser: XmlPullParser, info: ComicInfoData) {
        when (parser.name.substringAfter(':').lowercase(Locale.ROOT)) {
            "series" -> info.series = readTrimmed(parser)
            "title" -> info.title = readTrimmed(parser)
            "writer" -> info.writer = readTrimmed(parser)
            "penciller" -> info.penciller = readTrimmed(parser)
            "summary" -> info.summary = readTrimmed(parser)
            "genre" -> info.genres = readTrimmed(parser)
            "number" -> info.number = readTrimmed(parser)?.toFloatOrNull()
            "volume" -> info.volume = readTrimmed(parser)?.toFloatOrNull()
        }
    }

    private fun readTrimmed(parser: XmlPullParser): String? =
        LocalImportSupport.readSafeText(parser)?.trim()

    private fun buildComicChapterLabel(volume: Float?, number: Float, pageCount: Int): String {
        val parts = mutableListOf<String>()
        if (volume != null) {
            parts.add("Vol. ${formatNumber(volume)}")
        }
        parts.add("Ch. ${formatNumber(number)}")
        if (pageCount > 0) {
            parts.add("$pageCount pp")
        }
        return parts.joinToString(" · ")
    }

    private fun formatNumber(value: Float): String {
        val intVal = value.toInt()
        return if (value == intVal.toFloat()) intVal.toString() else value.toString()
    }

    private data class CbzScanResult(
        val comicInfo: ComicInfoData?,
        val imageEntries: List<ZipEntry>,
    )

    private class ComicInfoData {
        var series: String? = null
        var title: String? = null
        var writer: String? = null
        var penciller: String? = null
        var summary: String? = null
        var genres: String? = null
        var number: Float? = null
        var volume: Float? = null
    }
}

internal data class ParsedComicFilename(
    val seriesTitle: String,
    val volume: Float?,
    val chapter: Float?,
)
