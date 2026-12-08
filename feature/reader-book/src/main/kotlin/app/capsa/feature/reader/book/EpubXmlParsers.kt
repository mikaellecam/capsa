package app.capsa.feature.reader.book

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.StringReader
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * XXE-safe XML parsers, path normalizers, and HTML sanitization utilities for local EPUB reading.
 */
internal object EpubXmlParsers {

    internal data class ManifestItem(
        val id: String,
        val href: String,
        val mediaType: String,
        val properties: String,
    )

    internal data class ParsedOpf(
        val title: String?,
        val manifest: Map<String, ManifestItem>,
        val spineIdRefs: List<String>,
        val spineTocId: String?,
    )

    private class OpfAccumulator {
        var title: String? = null
        val manifest = linkedMapOf<String, ManifestItem>()
        val spineIdRefs = mutableListOf<String>()
        var spineTocId: String? = null
        var insideMetadata = false
    }

    internal data class TocEntryMeta(
        val label: String,
        val parentHref: String? = null,
    )

    private class NcxFrame(
        var label: String? = null,
        var href: String? = null,
    )

    private class NcxAccumulator {
        val result = linkedMapOf<String, TocEntryMeta>()
        val stack = ArrayDeque<NcxFrame>()
        var inNavLabel = false
    }

    private val dangerousBlockTags = listOf(
        "script",
        "iframe",
        "object",
        "embed",
        "applet",
        "form",
        "style",
        "head",
    )

    internal fun parseContainerOpfPath(containerXml: String): String? = runCatching {
        val parser = newSafeXmlParser(containerXml)
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val isRootFile = event == XmlPullParser.START_TAG &&
                parser.name?.equals("rootfile", ignoreCase = true) == true
            if (isRootFile) {
                val fullPath = parser.getAttributeValue(null, "full-path")
                val normalized = fullPath?.let { normalizeArchivePath(it) }
                if (!normalized.isNullOrBlank()) return@runCatching normalized
            }
            event = parser.next()
        }
        null
    }.getOrNull()

    internal fun parseOpfPackage(opfXml: String, opfDir: String): ParsedOpf {
        val acc = OpfAccumulator()
        runCatching {
            val parser = newSafeXmlParser(opfXml)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    handleOpfStartTag(parser, opfDir, acc)
                } else if (event == XmlPullParser.END_TAG) {
                    if (parser.name?.equals("metadata", ignoreCase = true) == true) {
                        acc.insideMetadata = false
                    }
                }
                event = parser.next()
            }
        }
        return ParsedOpf(
            title = acc.title,
            manifest = acc.manifest,
            spineIdRefs = acc.spineIdRefs,
            spineTocId = acc.spineTocId,
        )
    }

    internal fun parseNcxToc(ncxXml: String, ncxDir: String): Map<String, TocEntryMeta> {
        val acc = NcxAccumulator()
        runCatching {
            val parser = newSafeXmlParser(ncxXml)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    handleNcxStartTag(parser, ncxDir, acc)
                } else if (event == XmlPullParser.END_TAG) {
                    handleNcxEndTag(parser, acc)
                }
                event = parser.next()
            }
        }
        return acc.result
    }

    internal fun parseNavToc(navXml: String, navDir: String): Map<String, TocEntryMeta> {
        val result = linkedMapOf<String, TocEntryMeta>()
        val navBlockRegex = Regex(
            pattern = """<nav\b[^>]*toc[^>]*>(.*?)</nav>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        val source = navBlockRegex.find(navXml)?.groupValues?.getOrNull(1) ?: navXml
        val tokenRegex = Regex(
            pattern = """<li\b[^>]*>|</li>|<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        val liHrefStack = ArrayDeque<String?>()
        tokenRegex.findAll(source).forEach { match ->
            val token = match.value
            when {
                token.startsWith("<li", ignoreCase = true) -> liHrefStack.addLast(null)
                token.equals("</li>", ignoreCase = true) -> if (liHrefStack.isNotEmpty()) liHrefStack.removeLast()
                else -> recordNavAnchor(match, navDir, liHrefStack, result)
            }
        }
        return result
    }

    private fun recordNavAnchor(
        match: MatchResult,
        navDir: String,
        liHrefStack: ArrayDeque<String?>,
        result: MutableMap<String, TocEntryMeta>,
    ) {
        val rawHref = match.groupValues[1].substringBefore('#').trim()
        val label = stripHtmlToPlainText(match.groupValues[2]).trim()
        val resolved = resolveRelativePath(navDir, rawHref)
        if (resolved == null || label.isBlank()) return
        val parentHref = if (liHrefStack.size >= 2) {
            liHrefStack.elementAt(liHrefStack.size - 2)
        } else {
            null
        }
        if (liHrefStack.isNotEmpty() && liHrefStack.last() == null) {
            liHrefStack.removeLast()
            liHrefStack.addLast(resolved)
        }
        result.putIfAbsent(resolved, TocEntryMeta(label = label, parentHref = parentHref))
    }

    internal fun extractHeadingFromHtml(html: String?): String? {
        if (html.isNullOrBlank()) return null
        val headingRegex = Regex(
            pattern = """<(?:h1|h2|h3|title)\b[^>]*>(.*?)</(?:h1|h2|h3|title)>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        val match = headingRegex.find(html) ?: return null
        val text = stripHtmlToPlainText(match.groupValues[1]).trim()
        return text.takeIf { it.length in 2..90 }
    }

    internal fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    internal fun normalizeArchivePath(rawPath: String): String? {
        val cleaned = rawPath.replace('\\', '/').trim().trimStart('/')
        if (cleaned.isEmpty()) return null
        val segments = ArrayDeque<String>()
        for (segment in cleaned.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> {
                    if (segments.isEmpty()) return null
                    segments.removeLast()
                }
                else -> segments.addLast(segment)
            }
        }
        return segments.joinToString("/").takeIf { it.isNotEmpty() }
    }

    internal fun resolveRelativePath(baseDir: String, relativeHref: String): String? {
        val decoded = decodePathSegment(
            relativeHref.substringBefore('#').substringBefore('?'),
        ).trim()
        if (decoded.isEmpty()) return null
        val combined = if (baseDir.isBlank() || decoded.startsWith("/")) {
            decoded
        } else {
            "$baseDir/$decoded"
        }
        return normalizeArchivePath(combined)
    }

    internal fun imageMimeTypeForPath(path: String): String? {
        val ext = path.substringAfterLast('.', missingDelimiterValue = "")
            .lowercase(Locale.ROOT)
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            else -> null
        }
    }

    internal fun extractBodyHtml(rawHtml: String): String {
        val bodyMatch = Regex(
            pattern = """<body\b[^>]*>(.*?)</body>""",
            options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        ).find(rawHtml)
        return bodyMatch?.groupValues?.getOrNull(1)?.trim() ?: rawHtml.trim()
    }

    internal fun sanitizeChapterHtml(html: String): String {
        var clean = html
        val blockOptions = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        for (tag in dangerousBlockTags) {
            clean = clean.replace(Regex("""<$tag\b[^>]*>.*?</$tag>""", blockOptions), "")
            clean = clean.replace(Regex("""<$tag\b[^>]*/?>""", RegexOption.IGNORE_CASE), "")
        }
        clean = clean.replace(
            Regex("""<(?:link|meta|base)\b[^>]*/?>""", RegexOption.IGNORE_CASE),
            "",
        )
        clean = clean.replace(
            Regex("""\s+on[a-z]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)""", RegexOption.IGNORE_CASE),
            "",
        )
        clean = clean.replace(
            Regex(
                """(href|src)\s*=\s*(["'])\s*(?:javascript|vbscript):[^"']*\2""",
                RegexOption.IGNORE_CASE,
            ),
            "$1=$2#$2",
        )
        // Normalize self-closing XHTML anchor markers (e.g. <a id="page18"/>) for HTML5 parsing.
        clean = clean.replace(
            Regex("""<a\b([^>]*?)\s*/>""", RegexOption.IGNORE_CASE),
            "<a$1></a>",
        )
        return clean
    }

    internal fun stripHtmlToPlainText(html: String): String = html
        .replace(Regex("""<[^>]+>"""), " ")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&rsquo;", "’")
        .replace("&ldquo;", "“")
        .replace("&rdquo;", "”")
        .replace("&mdash;", "—")
        .replace(Regex("""\s+"""), " ")
        .trim()

    internal fun escapeHtml(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    private fun newSafeXmlParser(xml: String): XmlPullParser {
        val parser = Xml.newPullParser()
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true) }
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
        runCatching {
            parser.setFeature("http://xml.org/sax/features/external-general-entities", false)
        }
        runCatching {
            parser.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        parser.setInput(StringReader(xml))
        return parser
    }

    private fun handleOpfStartTag(
        parser: XmlPullParser,
        opfDir: String,
        acc: OpfAccumulator,
    ) {
        when (parser.name.orEmpty().lowercase(Locale.ROOT)) {
            "metadata" -> acc.insideMetadata = true
            "title" -> parseOpfTitle(parser, acc)
            "item" -> parseOpfManifestItem(parser, opfDir, acc)
            "spine" -> acc.spineTocId = parser.getAttributeValue(null, "toc")
            "itemref" -> parseOpfItemRef(parser, acc)
        }
    }

    private fun parseOpfTitle(parser: XmlPullParser, acc: OpfAccumulator) {
        if (!acc.insideMetadata || acc.title != null) return
        val candidate = parser.nextText().trim()
        if (candidate.isNotBlank()) acc.title = candidate
    }

    private fun parseOpfManifestItem(
        parser: XmlPullParser,
        opfDir: String,
        acc: OpfAccumulator,
    ) {
        val id = parser.getAttributeValue(null, "id")
        val rawHref = parser.getAttributeValue(null, "href")
        if (id.isNullOrBlank() || rawHref.isNullOrBlank()) return
        val resolvedHref = resolveRelativePath(opfDir, rawHref) ?: return
        acc.manifest[id] = ManifestItem(
            id = id,
            href = resolvedHref,
            mediaType = parser.getAttributeValue(null, "media-type").orEmpty(),
            properties = parser.getAttributeValue(null, "properties").orEmpty(),
        )
    }

    private fun parseOpfItemRef(parser: XmlPullParser, acc: OpfAccumulator) {
        val idref = parser.getAttributeValue(null, "idref")
        val linear = parser.getAttributeValue(null, "linear")
        if (!idref.isNullOrBlank() && !linear.equals("no", ignoreCase = true)) {
            acc.spineIdRefs += idref
        }
    }

    private fun handleNcxStartTag(
        parser: XmlPullParser,
        ncxDir: String,
        acc: NcxAccumulator,
    ) {
        when (parser.name.orEmpty().lowercase(Locale.ROOT)) {
            "navpoint" -> acc.stack.addLast(NcxFrame())
            "navlabel" -> acc.inNavLabel = true
            "text" -> {
                val top = acc.stack.lastOrNull()
                if (top != null && acc.inNavLabel) {
                    val text = parser.nextText().trim()
                    if (text.isNotBlank()) top.label = text
                }
            }
            "content" -> parseNcxContent(parser, ncxDir, acc)
        }
    }

    private fun parseNcxContent(
        parser: XmlPullParser,
        ncxDir: String,
        acc: NcxAccumulator,
    ) {
        val top = acc.stack.lastOrNull() ?: return
        val src = parser.getAttributeValue(null, "src")
        val label = top.label
        if (src.isNullOrBlank() || label.isNullOrBlank()) return
        val resolved = resolveRelativePath(ncxDir, src.substringBefore('#')) ?: return
        top.href = resolved
        val parentHref = if (acc.stack.size >= 2) {
            acc.stack.elementAt(acc.stack.size - 2).href
        } else {
            null
        }
        acc.result.putIfAbsent(resolved, TocEntryMeta(label = label, parentHref = parentHref))
    }

    private fun handleNcxEndTag(parser: XmlPullParser, acc: NcxAccumulator) {
        when (parser.name.orEmpty().lowercase(Locale.ROOT)) {
            "navlabel" -> acc.inNavLabel = false
            "navpoint" -> if (acc.stack.isNotEmpty()) acc.stack.removeLast()
        }
    }

    private fun decodePathSegment(raw: String): String =
        runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw)
}
