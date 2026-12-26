package app.capsa.feature.discover

import app.capsa.core.model.WorkSource
import java.net.URI
import java.util.Locale

/** What the title of a chapter's web page says. */
internal data class WebSeriesTitle(val series: String, val number: Float?)

private val CHAPTER_NUMBER = Regex(
    """(?<![\p{L}\p{N}])(?:chapter|chapitre|chap|ch|episode|épisode|ep|cap[ií]tulo|cap)""" +
        """[.\s]*[-:#]?\s*(\d+(?:\.\d+)?)""",
    RegexOption.IGNORE_CASE,
)
private val TRAILING_NUMBER = Regex("""^(.*\p{L}.*?)\s+(\d+(?:\.\d+)?)(?:\s+(?:VF|VOSTFR|EN|FR|RAW))?$""")
private val VOLUME = Regex("""(?<![\p{L}\p{N}])(?:volume|vol|tome|season|saison)[.\s]*\d+""", RegexOption.IGNORE_CASE)
private val BRACKETS = Regex("""\[[^]]*]|\([^)]*\)""")
private val LEADING_WORDS = Regex("""^(?:read|lire|scan)\s+""", RegexOption.IGNORE_CASE)
private val TRAILING_WORDS = Regex("""\s+(?:manga|manhwa|manhua|webtoon|scans?)$""", RegexOption.IGNORE_CASE)
private val SPACES = Regex("""\s+""")
private val SEPARATOR = Regex("""\s*[|–—•»]\s*|\s+-\s+""")
private val EDGES = charArrayOf(' ', '-', '–', '—', '|', ':', ',', '#', '•', '»')

/**
 * Sites write "Series Chapter 45 - Site", "Chapter 45: Its Name - Series" or "Ep. 45 | Series". What comes before the
 * chapter is kept whole: cutting it short could make two series look like one.
 */
internal fun parseWebSeriesTitle(pageTitle: String): WebSeriesTitle {
    val chapter = CHAPTER_NUMBER.find(pageTitle)
    if (chapter == null) {
        val first = nameParts(pageTitle).firstOrNull() ?: pageTitle.trim()
        val numbered = TRAILING_NUMBER.find(first) ?: return WebSeriesTitle(first, null)
        return WebSeriesTitle(cleanName(numbered.groupValues[1]), numbered.groupValues[2].toFloatOrNull())
    }
    val before = cleanName(pageTitle.substring(0, chapter.range.first))
    val rest = pageTitle.substring(chapter.range.last + 1)
    val after = nameParts(rest)
    val hasChapterName = rest.trimStart().startsWith(":") && after.size > 1
    val series = before.takeIf(::hasName) ?: after.getOrNull(if (hasChapterName) 1 else 0) ?: pageTitle.trim()
    return WebSeriesTitle(series, chapter.groupValues[1].toFloatOrNull())
}

private fun nameParts(text: String): List<String> = text.split(SEPARATOR).map(::cleanName).filter(::hasName)

private fun hasName(text: String): Boolean = text.any(Char::isLetterOrDigit)

private fun cleanName(text: String): String =
    text.replace(BRACKETS, " ").replace(VOLUME, " ").replace(SPACES, " ").trim(*EDGES)
        .replace(LEADING_WORDS, "").replace(TRAILING_WORDS, "").trim(*EDGES)

private fun lettersOf(text: String): String = text.lowercase(Locale.ROOT).filter(Char::isLetterOrDigit)

internal fun siteOf(url: String): String =
    runCatching { URI(url).host }.getOrNull().orEmpty().removePrefix("www.")

/**
 * The followed series that [chapter] is part of: same site and same series title. The series the browser was opened for,
 * [openedFor], is recognised on any site, because sites move.
 */
internal fun findFollowedSeries(chapter: WebChapter, followed: List<WorkSource>, openedFor: String?): WorkSource? {
    val series = lettersOf(parseWebSeriesTitle(chapter.title).series)
    val site = siteOf(chapter.url)
    val sameTitle = followed.filter { source ->
        series.isNotEmpty() && series == lettersOf(parseWebSeriesTitle(source.displayName).series)
    }
    return followed.firstOrNull { it.uriOrRemoteId == chapter.url }
        ?: sameTitle.firstOrNull { it.workId == openedFor }
        // A title that only names the site says nothing about the series.
        ?: sameTitle.firstOrNull { siteOf(it.uriOrRemoteId) == site && series !in lettersOf(site) }
}

/** Whether [chapter] is the one [source] stopped at, even if its address changed. */
internal fun isSameChapter(chapter: WebChapter, source: WorkSource): Boolean {
    if (chapter.url == source.uriOrRemoteId) return true
    val number = parseWebSeriesTitle(chapter.title).number
    return number != null && number == parseWebSeriesTitle(source.displayName).number
}
