package app.capsa.core.security

import java.nio.charset.CharacterCodingException
import java.util.Locale

data class MarkupSanitizationResult(
    val sanitizedHtml: String,
    val scriptsRemoved: Int,
    val eventHandlersRemoved: Int,
    val externalTrackersRemoved: Int,
)

/**
 * Strips active content from EPUB markup. The import gate uses it to report what a book contains;
 * the reader uses it on every chapter it displays. Stored book files are never rewritten.
 *
 * Attributes are only ever inspected inside tags, so prose such as `once = True` is left alone.
 */
object EpubMarkupSanitizer {
    /** Quotes count only after `=`, as in browsers: `alt="a > b"` stays whole and a stray quote cannot hide a tag. */
    private const val ATTRIBUTES = """(?:[^>=]++|=\s*+(?:"[^"]*+"|'[^']*+')?+)*+"""

    private val ELEMENTS_DROPPED_WITH_CONTENT = listOf("script", "iframe", "applet", "style", "head")
    private val ACTIVE_ELEMENTS = setOf("script", "iframe", "applet", "object", "embed")

    /** Only the tags go: `object` and `form` can wrap fallback images or readable text. */
    private val REMOVED_TAGS =
        ELEMENTS_DROPPED_WITH_CONTENT.toSet() + setOf("object", "embed", "form", "link", "meta", "base")

    private val DROPPED_ELEMENT_OPEN_REGEX = Regex(
        """<(${ELEMENTS_DROPPED_WITH_CONTENT.joinToString("|")})\b($ATTRIBUTES)>""",
        RegexOption.IGNORE_CASE,
    )
    private val DROPPED_ELEMENT_CLOSE_REGEXES = ELEMENTS_DROPPED_WITH_CONTENT.associateWith { tag ->
        Regex("""</$tag\b[^>]*>""", RegexOption.IGNORE_CASE)
    }
    private val TAG_REGEX = Regex("""<(/?)([a-z][^\s/>"']*)($ATTRIBUTES)>""", RegexOption.IGNORE_CASE)
    private val ATTRIBUTE_REGEX = Regex("""[\s/]*([^\s=/>"']+)(?:\s*=\s*("[^"]*"|'[^']*'|[^\s>]+))?""")

    private val URL_ATTRIBUTES = setOf("href", "xlink:href", "src", "action", "formaction", "data")
    private val RESOURCE_ATTRIBUTES = setOf("src", "srcset", "poster", "background")

    private val DECLARED_CHARSET_REGEX =
        Regex("""(?:encoding|charset)\s*=\s*["']?\s*([\w.:-]+)""", RegexOption.IGNORE_CASE)
    private const val CHARSET_PROBE_BYTES = 1024
    private const val BYTE_ORDER_MARK = "\uFEFF"

    private class Counts {
        var scripts = 0
        var handlers = 0
        var trackers = 0
    }

    fun isMarkupEntry(lowerName: String): Boolean =
        lowerName.endsWith(".xhtml") || lowerName.endsWith(".html") || lowerName.endsWith(".htm")

    /** Decodes book markup: UTF-16 by byte order mark, then valid UTF-8, then the declared charset. */
    fun decodeMarkup(bytes: ByteArray): String {
        val startsWithUtf16Mark = bytes.size >= 2 &&
            setOf(bytes[0], bytes[1]) == setOf(0xFE.toByte(), 0xFF.toByte())
        if (startsWithUtf16Mark) return bytes.toString(Charsets.UTF_16)
        return try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            bytes.toString(declaredCharset(bytes))
        }.removePrefix(BYTE_ORDER_MARK)
    }

    fun sanitize(html: String): MarkupSanitizationResult {
        val counts = Counts()
        val withoutElements = dropElements(html, counts)
        val sanitized = TAG_REGEX.replace(withoutElements) { match -> sanitizeTag(match, counts) }
        return MarkupSanitizationResult(
            sanitizedHtml = sanitized,
            scriptsRemoved = counts.scripts,
            eventHandlersRemoved = counts.handlers,
            externalTrackersRemoved = counts.trackers,
        )
    }

    private fun declaredCharset(bytes: ByteArray) =
        DECLARED_CHARSET_REGEX.find(String(bytes, 0, minOf(bytes.size, CHARSET_PROBE_BYTES), Charsets.ISO_8859_1))
            ?.let { match -> runCatching { charset(match.groupValues[1]) }.getOrNull() }
            // Browsers read "iso-8859-1" as windows-1252, which is where books keep their curly quotes.
            ?.let { if (it == Charsets.ISO_8859_1) charset("windows-1252") else it }
            ?: Charsets.UTF_8

    private fun dropElements(html: String, counts: Counts): String {
        val out = StringBuilder(html.length)
        val unclosedTags = HashSet<String>()
        var position = 0
        var open = DROPPED_ELEMENT_OPEN_REGEX.find(html)
        while (open != null) {
            val tag = open.groupValues[1].lowercase(Locale.ROOT)
            if (tag in ACTIVE_ELEMENTS) counts.scripts++
            out.append(html, position, open.range.first)
            position = open.range.last + 1

            val isSelfClosing = open.groupValues[2].endsWith("/")
            if (!isSelfClosing && tag !in unclosedTags) {
                val close = DROPPED_ELEMENT_CLOSE_REGEXES.getValue(tag).find(html, position)
                if (close == null) {
                    unclosedTags += tag
                } else {
                    // Dropped anyway, but scripts inside <head> still belong in the report.
                    if (tag == "head") dropElements(html.substring(position, close.range.first), counts)
                    position = close.range.last + 1
                }
            }
            open = DROPPED_ELEMENT_OPEN_REGEX.find(html, position)
        }
        return out.append(html, position, html.length).toString()
    }

    private fun sanitizeTag(match: MatchResult, counts: Counts): String {
        val (slash, name, attributes) = match.destructured
        val lowerName = name.lowercase(Locale.ROOT)
        return when {
            lowerName in REMOVED_TAGS -> {
                if (slash.isEmpty() && lowerName in ACTIVE_ELEMENTS) counts.scripts++
                ""
            }
            slash.isNotEmpty() || attributes.isBlank() -> match.value
            else -> "<$name${ATTRIBUTE_REGEX.replace(attributes) { sanitizeAttribute(it, counts) }}>"
        }
    }

    private fun sanitizeAttribute(match: MatchResult, counts: Counts): String {
        val originalName = match.groupValues[1]
        val name = originalName.lowercase(Locale.ROOT)
        val value = match.groupValues[2].trim('"', '\'').filterNot { it.isWhitespace() }.lowercase(Locale.ROOT)
        return when {
            name.length > 2 && name.startsWith("on") -> {
                counts.handlers++
                ""
            }
            name in URL_ATTRIBUTES && (value.startsWith("javascript:") || value.startsWith("vbscript:")) -> {
                counts.handlers++
                " $originalName=\"#\""
            }
            name in RESOURCE_ATTRIBUTES && isRemoteUrl(value) -> {
                counts.trackers++
                " $originalName=\"\""
            }
            else -> match.value
        }
    }

    private fun isRemoteUrl(value: String): Boolean =
        value.startsWith("http://") || value.startsWith("https://") || value.startsWith("//")
}
