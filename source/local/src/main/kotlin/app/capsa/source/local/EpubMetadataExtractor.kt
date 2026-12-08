package app.capsa.source.local

import app.capsa.core.model.MediaType
import app.capsa.core.security.PreImportSecurityGate
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

data class EpubChapterSummary(
    val index: Int,
    val title: String,
    val pageCount: Int,
    val locator: String?,
    val parentIndex: Int? = null,
)

object EpubMetadataExtractor {
    private const val CONTAINER_XML_PATH = "META-INF/container.xml"
    private const val MAX_SUBJECT_TAGS = 12

    fun extractChapterSummaries(epubFile: File): List<EpubChapterSummary> {
        if (!epubFile.exists() || !epubFile.isFile) return emptyList()
        return runCatching {
            ZipFile(epubFile).use { zip ->
                val allEntries = zip.entries().iterator().asSequence().toList()
                val opfPath = findOpfPath(zip, allEntries) ?: return@use emptyList()
                if (PreImportSecurityGate.isZipSlipPath(opfPath)) return@use emptyList()
                val opfEntry = findSafeEntry(zip, allEntries, opfPath)
                val opfData = opfEntry?.let { entry ->
                    zip.getInputStream(entry).use { parseOpfMetadata(it) }
                } ?: OpfData()
                val opfBaseDir = opfPath.substringBeforeLast('/', missingDelimiterValue = "")
                buildSpineChapters(zip, allEntries, opfData, opfBaseDir).mapIndexed { idx, ch ->
                    EpubChapterSummary(
                        index = idx,
                        title = ch.title,
                        pageCount = ch.pageCount,
                        locator = ch.locator,
                        parentIndex = ch.parentIndex,
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    internal fun extract(
        epubFile: File,
        displayName: String,
        coverTargetFile: File,
    ): ExtractedMetadata {
        val fallbackTitle = LocalImportSupport.stripExtension(displayName)
        return runCatching {
            ZipFile(epubFile).use { zip ->
                extractFromZip(zip, fallbackTitle, coverTargetFile)
            }
        }.getOrElse {
            fallbackMetadata(fallbackTitle)
        }
    }

    private fun extractFromZip(
        zip: ZipFile,
        fallbackTitle: String,
        coverTargetFile: File,
    ): ExtractedMetadata {
        val allEntries = zip.entries().iterator().asSequence().toList()
        val opfPath = findOpfPath(zip, allEntries)
        if (opfPath == null || PreImportSecurityGate.isZipSlipPath(opfPath)) {
            return fallbackMetadata(fallbackTitle)
        }

        val opfEntry = findSafeEntry(zip, allEntries, opfPath)
        val opfData = opfEntry?.let { entry ->
            zip.getInputStream(entry).use { parseOpfMetadata(it) }
        } ?: OpfData()

        val opfBaseDir = opfPath.substringBeforeLast('/', missingDelimiterValue = "")
        val savedCoverPath = extractCover(zip, allEntries, opfBaseDir, opfData, coverTargetFile)
        val spineChapters = buildSpineChapters(zip, allEntries, opfData, opfBaseDir)
        return buildExtractedMetadata(opfData, fallbackTitle, savedCoverPath, spineChapters)
    }

    private fun fallbackMetadata(fallbackTitle: String): ExtractedMetadata = ExtractedMetadata(
        mediaType = MediaType.BOOK,
        title = fallbackTitle,
        initialChapterLabel = "Ch. 1",
    )

    private fun findOpfPath(zip: ZipFile, allEntries: List<ZipEntry>): String? {
        val containerEntry = findSafeEntry(zip, allEntries, CONTAINER_XML_PATH)
        val fromContainer = containerEntry?.let { entry ->
            zip.getInputStream(entry).use { parseContainerForOpfPath(it) }
        }
        if (fromContainer != null) return fromContainer
        return allEntries.firstOrNull { entry ->
            entry.name.lowercase(Locale.ROOT).endsWith(".opf") &&
                !PreImportSecurityGate.isZipSlipPath(entry.name)
        }?.name
    }

    private fun findSafeEntry(
        zip: ZipFile,
        allEntries: List<ZipEntry>,
        path: String,
    ): ZipEntry? {
        val exact = zip.getEntry(path)
        if (exact != null && !PreImportSecurityGate.isZipSlipPath(exact.name)) {
            return exact
        }
        return allEntries.firstOrNull { entry ->
            entry.name.equals(path, ignoreCase = true) &&
                !PreImportSecurityGate.isZipSlipPath(entry.name)
        }
    }

    private fun extractCover(
        zip: ZipFile,
        allEntries: List<ZipEntry>,
        opfBaseDir: String,
        opfData: OpfData,
        coverTargetFile: File,
    ): String? {
        val coverHref = resolveCoverHref(opfData) ?: return null
        val resolvedCoverPath = EpubTocAndPageExtractor.resolveRelativeZipPath(opfBaseDir, coverHref)
        if (PreImportSecurityGate.isZipSlipPath(resolvedCoverPath)) return null

        val coverEntry = findSafeEntry(zip, allEntries, resolvedCoverPath) ?: return null
        if (coverEntry.isDirectory || coverEntry.size > LocalImportSupport.MAX_COVER_RAW_BYTES) {
            return null
        }

        val coverBytes = zip.getInputStream(coverEntry).use { it.readBytes() }
        val isSaved = PreImportSecurityGate.isSupportedImageMagic(coverBytes) &&
            LocalImportSupport.saveSafeCoverThumbnail(coverBytes, coverTargetFile)
        return if (isSaved) coverTargetFile.absolutePath else null
    }

    private fun buildSpineChapters(
        zip: ZipFile,
        allEntries: List<ZipEntry>,
        opfData: OpfData,
        opfBaseDir: String,
    ): List<ExtractedChapter> {
        val navHref = opfData.manifestById.values.firstOrNull { item ->
            item.properties.split(' ').any { it.equals("nav", ignoreCase = true) }
        }?.href
        val ncxHref = opfData.spineTocId?.let { opfData.manifestById[it]?.href }
            ?: opfData.manifestById.values.firstOrNull { item ->
                item.mediaType.equals("application/x-dtbncx+xml", ignoreCase = true) ||
                    item.href.endsWith(".ncx", ignoreCase = true)
            }?.href
        val tocLabels = EpubTocAndPageExtractor.buildTocLabels(
            zip = zip,
            allEntries = allEntries,
            opfBaseDir = opfBaseDir,
            navHref = navHref,
            ncxHref = ncxHref,
        )

        val resolvedSpineItems = opfData.spineIdRefs.mapNotNull { idRef ->
            opfData.manifestById[idRef]?.let { item ->
                EpubTocAndPageExtractor.resolveRelativeZipPath(opfBaseDir, item.href)
            }
        }
        val hrefToIndex = resolvedSpineItems.mapIndexed { idx, href ->
            href.lowercase(Locale.ROOT) to idx
        }.toMap()

        return resolvedSpineItems.mapIndexed { index, href ->
            val escapedHref = href.replace("\\", "\\\\").replace("\"", "\\\"")
            val entry = findSafeEntry(zip, allEntries, href)
            val (heading, estimatedPages) = EpubTocAndPageExtractor.analyzeChapterEntry(zip, entry)
            val tocMeta = tocLabels[href.lowercase(Locale.ROOT)]
            val extractedTitle = tocMeta?.label ?: heading ?: "Chapter ${index + 1}"
            val parentIdx = tocMeta?.parentHref
                ?.lowercase(Locale.ROOT)
                ?.let { hrefToIndex[it] }
                ?.takeIf { it != index }
            ExtractedChapter(
                number = (index + 1).toFloat(),
                volume = null,
                title = extractedTitle,
                pageCount = estimatedPages,
                locator = """{"href":"$escapedHref","spineIndex":$index}""",
                parentIndex = parentIdx,
            )
        }
    }

    private fun buildExtractedMetadata(
        opfData: OpfData,
        fallbackTitle: String,
        savedCoverPath: String?,
        spineChapters: List<ExtractedChapter>,
    ): ExtractedMetadata {
        val resolvedTitle = opfData.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val cleanedDescription = opfData.description
            ?.let(EpubTocAndPageExtractor::stripHtmlTags)
            ?.takeIf { it.isNotBlank() }
        val chapterLabel = if (spineChapters.isNotEmpty()) {
            "Ch. 1 of ${spineChapters.size}"
        } else {
            "Ch. 1"
        }
        return ExtractedMetadata(
            mediaType = MediaType.BOOK,
            title = resolvedTitle,
            authors = opfData.authors.distinct(),
            description = cleanedDescription,
            tags = opfData.subjects.distinct().take(MAX_SUBJECT_TAGS),
            coverLocalPath = savedCoverPath,
            pageCount = spineChapters.size.coerceAtLeast(1),
            initialChapterLabel = chapterLabel,
            chapters = spineChapters,
        )
    }

    private fun parseContainerForOpfPath(input: InputStream): String? {
        val parser = LocalImportSupport.createSafeXmlPullParser(input)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.equals("rootfile", ignoreCase = true)) {
                val fullPath = parser.getAttributeValue(null, "full-path")
                if (!fullPath.isNullOrBlank()) return fullPath.trim()
            }
            event = parser.next()
        }
        return null
    }

    private fun parseOpfMetadata(input: InputStream): OpfData {
        val parser = LocalImportSupport.createSafeXmlPullParser(input)
        val opf = OpfData()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                handleOpfStartTag(parser, opf)
            }
            event = parser.next()
        }
        return opf
    }

    private fun handleOpfStartTag(parser: XmlPullParser, opf: OpfData) {
        when (parser.name.substringAfter(':').lowercase(Locale.ROOT)) {
            "title" -> if (opf.title == null) opf.title = readTrimmedText(parser)
            "creator" -> readNonEmptyText(parser)?.let { opf.authors.add(it) }
            "description" -> if (opf.description == null) opf.description = readTrimmedText(parser)
            "subject" -> readNonEmptyText(parser)?.let { opf.subjects.add(it) }
            "meta" -> parseOpfMetaTag(parser, opf)
            "item" -> parseOpfManifestItem(parser, opf)
            "spine" -> opf.spineTocId = parser.getAttributeValue(null, "toc")
            "itemref" -> parseOpfSpineItemRef(parser, opf)
        }
    }

    private fun readTrimmedText(parser: XmlPullParser): String? =
        LocalImportSupport.readSafeText(parser)?.trim()

    private fun readNonEmptyText(parser: XmlPullParser): String? =
        readTrimmedText(parser)?.takeIf { it.isNotEmpty() }

    private fun parseOpfMetaTag(parser: XmlPullParser, opf: OpfData) {
        val nameAttr = parser.getAttributeValue(null, "name")
        val contentAttr = parser.getAttributeValue(null, "content")
        if (nameAttr.equals("cover", ignoreCase = true) && !contentAttr.isNullOrBlank()) {
            opf.metaCoverId = contentAttr.trim()
        }
    }

    private fun parseOpfManifestItem(parser: XmlPullParser, opf: OpfData) {
        val id = parser.getAttributeValue(null, "id")
        val href = parser.getAttributeValue(null, "href")
        if (id.isNullOrBlank() || href.isNullOrBlank()) return
        opf.manifestById[id] = OpfManifestItem(
            id = id,
            href = href,
            mediaType = parser.getAttributeValue(null, "media-type").orEmpty(),
            properties = parser.getAttributeValue(null, "properties").orEmpty(),
        )
    }

    private fun parseOpfSpineItemRef(parser: XmlPullParser, opf: OpfData) {
        val idRef = parser.getAttributeValue(null, "idref")
        val linear = parser.getAttributeValue(null, "linear")
        if (!idRef.isNullOrBlank() && !linear.equals("no", ignoreCase = true)) {
            opf.spineIdRefs.add(idRef)
        }
    }

    private fun resolveCoverHref(opf: OpfData): String? {
        // 1. EPUB 3 cover-image property
        val epub3Cover = opf.manifestById.values.firstOrNull { item ->
            item.isImage() && item.hasCoverProperty()
        }?.href
        if (epub3Cover != null) return epub3Cover

        // 2. EPUB 2 <meta name="cover" content="id" />
        val epub2Cover = opf.metaCoverId
            ?.let { opf.manifestById[it] }
            ?.takeIf { it.isImage() }
            ?.href
        if (epub2Cover != null) return epub2Cover

        // 3. Fallback manifest item whose id/href mentions "cover"
        return opf.manifestById.values.firstOrNull { item ->
            item.isImage() && item.matchesCoverName()
        }?.href
    }

    private data class OpfManifestItem(
        val id: String,
        val href: String,
        val mediaType: String,
        val properties: String,
    ) {
        fun isImage(): Boolean = mediaType.startsWith("image/", ignoreCase = true)

        fun hasCoverProperty(): Boolean =
            properties.split(' ').any { it.equals("cover-image", ignoreCase = true) }

        fun matchesCoverName(): Boolean =
            id.contains("cover", ignoreCase = true) || href.contains("cover", ignoreCase = true)
    }

    private class OpfData {
        var title: String? = null
        val authors = mutableListOf<String>()
        var description: String? = null
        val subjects = mutableListOf<String>()
        var metaCoverId: String? = null
        var spineTocId: String? = null
        val manifestById = LinkedHashMap<String, OpfManifestItem>()
        val spineIdRefs = mutableListOf<String>()
    }
}
