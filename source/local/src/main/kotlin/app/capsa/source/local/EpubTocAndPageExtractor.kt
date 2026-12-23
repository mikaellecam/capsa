package app.capsa.source.local

import app.capsa.core.security.EpubMarkupSanitizer
import app.capsa.core.security.PreImportSecurityGate
import org.xmlpull.v1.XmlPullParser
import java.net.URLDecoder
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

internal object EpubTocAndPageExtractor {
    private const val MAX_TOC_SCAN_BYTES = 1 * 1024 * 1024
    private const val MAX_CHAPTER_SCAN_BYTES = 2 * 1024 * 1024
    private const val CHARS_PER_VIRTUAL_PAGE = 1150
    private const val IMAGE_CHAPTER_TEXT_THRESHOLD = 40

    internal data class TocMeta(
        val label: String,
        val parentHref: String? = null,
    )

    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val IMAGE_TAG_REGEX = Regex("""<(?:img|image)\b""", RegexOption.IGNORE_CASE)
    private val BODY_REGEX = Regex(
        pattern = """<body\b[^>]*>(.*?)</body>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val HEADING_REGEX = Regex(
        pattern = """<(?:h1|h2|h3)\b[^>]*>(.*?)</(?:h1|h2|h3)>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val NAV_BLOCK_REGEX = Regex(
        pattern = """<nav\b[^>]*toc[^>]*>(.*?)</nav>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val NAV_TOKEN_REGEX = Regex(
        pattern = """<li\b[^>]*>|</li>|<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
        options = setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    internal fun buildTocLabels(
        zip: ZipFile,
        allEntries: List<ZipEntry>,
        opfBaseDir: String,
        navHref: String?,
        ncxHref: String?,
    ): Map<String, TocMeta> {
        val labels = linkedMapOf<String, TocMeta>()
        if (!navHref.isNullOrBlank()) {
            val resolvedNav = resolveRelativeZipPath(opfBaseDir, navHref)
            val navXml = readSafeEntryText(zip, allEntries, resolvedNav, MAX_TOC_SCAN_BYTES)
            if (!navXml.isNullOrBlank()) {
                val navDir = resolvedNav.substringBeforeLast('/', missingDelimiterValue = "")
                parseNavToc(navXml, navDir).forEach { (href, meta) ->
                    labels.putIfAbsent(href.lowercase(Locale.ROOT), meta)
                }
            }
        }
        if (!ncxHref.isNullOrBlank()) {
            val resolvedNcx = resolveRelativeZipPath(opfBaseDir, ncxHref)
            val ncxXml = readSafeEntryText(zip, allEntries, resolvedNcx, MAX_TOC_SCAN_BYTES)
            if (!ncxXml.isNullOrBlank()) {
                val ncxDir = resolvedNcx.substringBeforeLast('/', missingDelimiterValue = "")
                parseNcxToc(ncxXml, ncxDir).forEach { (href, meta) ->
                    labels.putIfAbsent(href.lowercase(Locale.ROOT), meta)
                }
            }
        }
        return labels
    }

    internal fun analyzeChapterEntry(
        zip: ZipFile,
        entry: ZipEntry?,
    ): Pair<String?, Int> {
        if (entry == null || entry.isDirectory || entry.size > MAX_CHAPTER_SCAN_BYTES) {
            return null to 1
        }
        val raw = runCatching {
            zip.getInputStream(entry).use { EpubMarkupSanitizer.decodeMarkup(it.readBytes()) }
        }.getOrNull() ?: return null to 1

        val body = BODY_REGEX.find(raw)?.groupValues?.getOrNull(1) ?: raw
        val plain = stripHtmlTags(body)
        val imageCount = IMAGE_TAG_REGEX.findAll(body).count()
        val estimatedPages = if (plain.length < IMAGE_CHAPTER_TEXT_THRESHOLD && imageCount > 0) {
            imageCount.coerceAtLeast(1)
        } else {
            ((plain.length + CHARS_PER_VIRTUAL_PAGE - 1) / CHARS_PER_VIRTUAL_PAGE).coerceAtLeast(1)
        }
        val heading = HEADING_REGEX.find(body)
            ?.groupValues
            ?.getOrNull(1)
            ?.let(::stripHtmlTags)
            ?.takeIf { it.length in 2..90 }
        return heading to estimatedPages
    }

    internal fun resolveRelativeZipPath(baseDir: String, rawHref: String): String {
        val cleanHref = runCatching {
            URLDecoder.decode(rawHref.substringBefore('#').substringBefore('?'), "UTF-8")
        }.getOrDefault(rawHref).replace('\\', '/')
        val combined = if (baseDir.isBlank() || cleanHref.startsWith("/")) {
            cleanHref.trimStart('/')
        } else {
            "$baseDir/$cleanHref"
        }
        val stack = ArrayDeque<String>()
        for (segment in combined.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> {
                    if (stack.isEmpty()) return "../invalid"
                    stack.removeLast()
                }
                else -> stack.addLast(segment)
            }
        }
        return stack.joinToString("/")
    }

    internal fun stripHtmlTags(raw: String): String = raw
        .replace(HTML_TAG_REGEX, " ")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()

    private fun readSafeEntryText(
        zip: ZipFile,
        allEntries: List<ZipEntry>,
        path: String,
        maxBytes: Int,
    ): String? {
        if (PreImportSecurityGate.isZipSlipPath(path)) return null
        val entry = zip.getEntry(path)?.takeIf { !PreImportSecurityGate.isZipSlipPath(it.name) }
            ?: allEntries.firstOrNull { candidate ->
                candidate.name.equals(path, ignoreCase = true) &&
                    !PreImportSecurityGate.isZipSlipPath(candidate.name)
            }
            ?: return null
        if (entry.isDirectory || entry.size > maxBytes) return null
        return runCatching {
            zip.getInputStream(entry).use { EpubMarkupSanitizer.decodeMarkup(it.readBytes()) }
        }.getOrNull()
    }

    private fun parseNavToc(navXml: String, navDir: String): Map<String, TocMeta> {
        val result = linkedMapOf<String, TocMeta>()
        val source = NAV_BLOCK_REGEX.find(navXml)?.groupValues?.getOrNull(1) ?: navXml
        val liHrefStack = ArrayDeque<String?>()
        NAV_TOKEN_REGEX.findAll(source).forEach { match ->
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
        result: MutableMap<String, TocMeta>,
    ) {
        val rawHref = match.groupValues[1].substringBefore('#').trim()
        val label = stripHtmlTags(match.groupValues[2])
        val resolved = resolveRelativeZipPath(navDir, rawHref)
        if (resolved.isBlank() || PreImportSecurityGate.isZipSlipPath(resolved) || label.isBlank()) return
        val parentHref = if (liHrefStack.size >= 2) {
            liHrefStack.elementAt(liHrefStack.size - 2)
        } else {
            null
        }
        if (liHrefStack.isNotEmpty() && liHrefStack.last() == null) {
            liHrefStack.removeLast()
            liHrefStack.addLast(resolved)
        }
        result.putIfAbsent(resolved, TocMeta(label = label, parentHref = parentHref))
    }

    private class NcxFrame(
        var label: String? = null,
        var href: String? = null,
    )

    private class NcxState {
        val result = linkedMapOf<String, TocMeta>()
        val stack = ArrayDeque<NcxFrame>()
        var inNavLabel = false
    }

    private fun parseNcxToc(ncxXml: String, ncxDir: String): Map<String, TocMeta> {
        val state = NcxState()
        runCatching {
            val parser = LocalImportSupport.createSafeXmlPullParser(ncxXml.byteInputStream())
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = parser.name?.substringAfter(':')?.lowercase(Locale.ROOT).orEmpty()
                if (event == XmlPullParser.START_TAG) {
                    handleNcxStartTag(parser, tag, ncxDir, state)
                } else if (event == XmlPullParser.END_TAG) {
                    handleNcxEndTag(tag, state)
                }
                event = parser.next()
            }
        }
        return state.result
    }

    private fun handleNcxStartTag(
        parser: XmlPullParser,
        tag: String,
        ncxDir: String,
        state: NcxState,
    ) {
        when (tag) {
            "navpoint" -> state.stack.addLast(NcxFrame())
            "navlabel" -> state.inNavLabel = true
            "text" -> readNcxLabel(parser, state)
            "content" -> recordNcxContent(parser, ncxDir, state)
        }
    }

    private fun readNcxLabel(parser: XmlPullParser, state: NcxState) {
        val top = state.stack.lastOrNull() ?: return
        if (!state.inNavLabel) return
        val text = LocalImportSupport.readSafeText(parser)?.trim()
        if (!text.isNullOrBlank()) top.label = text
    }

    private fun recordNcxContent(parser: XmlPullParser, ncxDir: String, state: NcxState) {
        val top = state.stack.lastOrNull() ?: return
        val src = parser.getAttributeValue(null, "src")
        val label = top.label
        if (src.isNullOrBlank() || label.isNullOrBlank()) return
        val resolved = resolveRelativeZipPath(ncxDir, src.substringBefore('#'))
        if (resolved.isBlank() || PreImportSecurityGate.isZipSlipPath(resolved)) return
        top.href = resolved
        val parentHref = if (state.stack.size >= 2) {
            state.stack.elementAt(state.stack.size - 2).href
        } else {
            null
        }
        state.result.putIfAbsent(resolved, TocMeta(label = label, parentHref = parentHref))
    }

    private fun handleNcxEndTag(tag: String, state: NcxState) {
        when (tag) {
            "navlabel" -> state.inNavLabel = false
            "navpoint" -> if (state.stack.isNotEmpty()) state.stack.removeLast()
        }
    }
}
