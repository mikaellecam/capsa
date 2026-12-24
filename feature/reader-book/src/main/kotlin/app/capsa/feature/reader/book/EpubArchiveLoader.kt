package app.capsa.feature.reader.book

import app.capsa.core.model.BookChapterEntry
import app.capsa.core.security.EpubMarkupSanitizer
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

internal object EpubArchiveLoader {
    internal data class ParsedArchive(
        val title: String,
        val chapters: List<BookChapterEntry>,
        val language: String? = null,
    )

    private const val MAX_METADATA_BYTES = 1 * 1024 * 1024
    private const val MAX_HEADING_SCAN_BYTES = 64 * 1024

    internal fun encodeArchivePathForUrl(archivePath: String): String = archivePath
        .split('/')
        .joinToString("/") { segment ->
            URLEncoder.encode(segment, StandardCharsets.UTF_8.name()).replace("+", "%20")
        }

    internal fun countImageElements(html: String): Int =
        Regex("""<(?:img|image)\b""", RegexOption.IGNORE_CASE).findAll(html).count()

    internal fun indexZipEntries(zip: ZipFile): Map<String, ZipEntry> = buildMap {
        val enumeration = zip.entries()
        while (enumeration.hasMoreElements()) {
            val entry = enumeration.nextElement()
            if (!entry.isDirectory) {
                val normalized = EpubXmlParsers.normalizeArchivePath(entry.name)
                if (normalized != null) {
                    put(normalized, entry)
                    put(normalized.lowercase(Locale.ROOT), entry)
                }
            }
        }
    }

    internal fun parseStructure(zip: ZipFile, fallbackTitle: String): ParsedArchive {
        val allEntries = indexZipEntries(zip)
        val safeFallbackTitle = fallbackTitle.ifBlank { "Untitled Book" }
        val opfPath = locateOpfPath(zip, allEntries)
        val opfXml = opfPath?.let { readZipText(zip, allEntries, it) }

        if (opfPath == null || opfXml.isNullOrBlank()) {
            return ParsedArchive(
                title = safeFallbackTitle,
                chapters = collectFallbackHtmlChapters(allEntries),
            )
        }

        val opfDir = opfPath.substringBeforeLast('/', missingDelimiterValue = "")
        val opfData = EpubXmlParsers.parseOpfPackage(opfXml, opfDir)
        val tocLabels = buildTocLabels(zip, allEntries, opfData)
        val chapters = assembleChapters(zip, allEntries, opfData, tocLabels)
        val resolvedTitle = opfData.title?.takeIf { it.isNotBlank() } ?: safeFallbackTitle

        return ParsedArchive(title = resolvedTitle, chapters = chapters, language = opfData.language)
    }

    private fun readZipText(
        zip: ZipFile,
        entries: Map<String, ZipEntry>,
        path: String,
        maxBytes: Int = MAX_METADATA_BYTES,
    ): String? {
        val normalized = EpubXmlParsers.normalizeArchivePath(path) ?: return null
        val entry = entries[normalized]
            ?: entries[normalized.lowercase(Locale.ROOT)]
            ?: return null
        if (entry.size > maxBytes) return null
        val bytes = zip.getInputStream(entry).use {
            EpubXmlParsers.readBoundedBytes(it, maxBytes)
        } ?: return null
        return EpubMarkupSanitizer.decodeMarkup(bytes)
    }

    private fun locateOpfPath(zip: ZipFile, entries: Map<String, ZipEntry>): String? {
        val containerXml = readZipText(zip, entries, "META-INF/container.xml")
        return containerXml?.let { EpubXmlParsers.parseContainerOpfPath(it) }
            ?: entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }
    }

    private fun buildTocLabels(
        zip: ZipFile,
        entries: Map<String, ZipEntry>,
        opfData: EpubXmlParsers.ParsedOpf,
    ): Map<String, EpubXmlParsers.TocEntryMeta> {
        val tocLabels = mutableMapOf<String, EpubXmlParsers.TocEntryMeta>()
        val navItem = opfData.manifest.values.firstOrNull { item ->
            item.properties.split(Regex("\\s+")).any { it.equals("nav", ignoreCase = true) }
        }
        navItem?.let { item ->
            val navXml = readZipText(zip, entries, item.href)
            if (!navXml.isNullOrBlank()) {
                val navDir = item.href.substringBeforeLast('/', missingDelimiterValue = "")
                EpubXmlParsers.parseNavToc(navXml, navDir).forEach { (href, meta) ->
                    tocLabels.putIfAbsent(href.lowercase(Locale.ROOT), meta)
                }
            }
        }

        val ncxItem = findNcxManifestItem(opfData)
        ncxItem?.let { item ->
            val ncxXml = readZipText(zip, entries, item.href)
            if (!ncxXml.isNullOrBlank()) {
                val ncxDir = item.href.substringBeforeLast('/', missingDelimiterValue = "")
                EpubXmlParsers.parseNcxToc(ncxXml, ncxDir).forEach { (href, meta) ->
                    tocLabels.putIfAbsent(href.lowercase(Locale.ROOT), meta)
                }
            }
        }
        return tocLabels
    }

    private fun findNcxManifestItem(
        opfData: EpubXmlParsers.ParsedOpf,
    ): EpubXmlParsers.ManifestItem? =
        opfData.spineTocId?.let { opfData.manifest[it] }
            ?: opfData.manifest.values.firstOrNull { item ->
                item.mediaType.equals("application/x-dtbncx+xml", ignoreCase = true) ||
                    item.href.endsWith(".ncx", ignoreCase = true)
            }

    private fun assembleChapters(
        zip: ZipFile,
        entries: Map<String, ZipEntry>,
        opfData: EpubXmlParsers.ParsedOpf,
        tocLabels: Map<String, EpubXmlParsers.TocEntryMeta>,
    ): List<BookChapterEntry> {
        val spineItems = opfData.spineIdRefs.mapNotNull { idRef ->
            opfData.manifest[idRef]?.takeIf(::isReadableSpineItem)
        }
        if (spineItems.isEmpty()) return collectFallbackHtmlChapters(entries)

        val hrefToIndex = spineItems.mapIndexed { idx, item ->
            item.href.substringBefore('#').lowercase(Locale.ROOT) to idx
        }.toMap()

        return spineItems.mapIndexed { index, item ->
            val normalizedHref = item.href.substringBefore('#').lowercase(Locale.ROOT)
            val meta = tocLabels[normalizedHref]
            // Only decompress chapter XHTML for heading fallback when the TOC has no label.
            val title = meta?.label
                ?: EpubXmlParsers.extractHeadingFromHtml(
                    readZipText(zip, entries, item.href, MAX_HEADING_SCAN_BYTES),
                )
                ?: "Chapter ${index + 1}"
            val parentIdx = meta?.parentHref
                ?.substringBefore('#')
                ?.lowercase(Locale.ROOT)
                ?.let { hrefToIndex[it] }
                ?.takeIf { it != index }
            BookChapterEntry(
                index = index,
                title = title,
                href = item.href,
                parentIndex = parentIdx,
            )
        }
    }

    private fun isReadableSpineItem(item: EpubXmlParsers.ManifestItem): Boolean {
        val isMarkupMedia = item.mediaType.contains("html", ignoreCase = true) ||
            item.mediaType.contains("xml", ignoreCase = true)
        return isMarkupMedia || isHtmlPath(item.href)
    }

    private fun isHtmlPath(path: String): Boolean =
        path.endsWith(".xhtml", ignoreCase = true) ||
            path.endsWith(".html", ignoreCase = true) ||
            path.endsWith(".htm", ignoreCase = true)

    private fun collectFallbackHtmlChapters(
        entries: Map<String, ZipEntry>,
    ): List<BookChapterEntry> {
        val seen = mutableSetOf<String>()
        val htmlPaths = entries.values
            .mapNotNull { EpubXmlParsers.normalizeArchivePath(it.name) }
            .filter { path -> isHtmlPath(path) && seen.add(path.lowercase(Locale.ROOT)) }
            .sorted()

        return htmlPaths.mapIndexed { index, path ->
            BookChapterEntry(
                index = index,
                title = "Chapter ${index + 1}",
                href = path,
            )
        }
    }
}
