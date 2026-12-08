package app.capsa.core.security

data class MarkupSanitizationResult(
    val sanitizedHtml: String,
    val scriptsRemoved: Int,
    val eventHandlersRemoved: Int,
    val externalTrackersRemoved: Int,
)

internal object EpubMarkupSanitizer {
    private val SCRIPT_TAG_REGEX = Regex("(?is)<script\\b[^>]*>.*?</script>|<script\\b[^>]*/>")
    private val IFRAME_TAG_REGEX = Regex("(?is)<iframe\\b[^>]*>.*?</iframe>|<iframe\\b[^>]*/>")
    private val OBJECT_TAG_REGEX = Regex("(?is)<object\\b[^>]*>.*?</object>|<object\\b[^>]*/>")
    private val EMBED_TAG_REGEX = Regex("(?is)<embed\\b[^>]*/?>")
    private val INLINE_EVENT_REGEX = Regex("""(?i)\s+on[a-z]+\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)""")
    private val JS_PROTOCOL_REGEX = Regex("""(?i)(href|src)\s*=\s*["']\s*javascript:[^"']*["']""")
    private val REMOTE_RESOURCE_REGEX = Regex("""(?i)(src|poster|background)\s*=\s*["']\s*https?://[^"']*["']""")
    private val DANGEROUS_TAG_REGEXES = listOf(
        SCRIPT_TAG_REGEX,
        IFRAME_TAG_REGEX,
        OBJECT_TAG_REGEX,
        EMBED_TAG_REGEX,
    )

    fun isMarkupEntry(lowerName: String): Boolean =
        lowerName.endsWith(".xhtml") || lowerName.endsWith(".html") || lowerName.endsWith(".htm")

    fun inspectAndSanitizeMarkup(html: String): MarkupSanitizationResult {
        var result = html
        var scriptsRemoved = 0

        for (regex in DANGEROUS_TAG_REGEXES) {
            val (updated, count) = stripRegex(result, regex, "")
            result = updated
            scriptsRemoved += count
        }

        val (afterHandlers, inlineCount) = stripRegex(result, INLINE_EVENT_REGEX, "")
        val (afterJsProtocol, jsHrefCount) = stripRegex(afterHandlers, JS_PROTOCOL_REGEX, "\$1=\"#\"")
        val (afterRemote, remoteCount) = stripRegex(afterJsProtocol, REMOTE_RESOURCE_REGEX, "\$1=\"\"")

        return MarkupSanitizationResult(
            sanitizedHtml = afterRemote,
            scriptsRemoved = scriptsRemoved,
            eventHandlersRemoved = inlineCount + jsHrefCount,
            externalTrackersRemoved = remoteCount,
        )
    }

    private fun stripRegex(input: String, regex: Regex, replacement: String): Pair<String, Int> {
        val count = regex.findAll(input).count()
        if (count == 0) return input to 0
        return regex.replace(input, replacement) to count
    }
}
