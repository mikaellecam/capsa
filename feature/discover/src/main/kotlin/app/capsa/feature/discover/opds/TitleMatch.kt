package app.capsa.feature.discover.opds

import java.text.Normalizer
import java.util.Locale

/**
 * Whether a book is what [query] asks for, not merely one that mentions a word of it: every word must be in the
 * title or author, and without an author they must make up most of the main title.
 */
internal fun matchesClosely(query: String, title: String, author: String?): Boolean {
    val wanted = significantWords(query)
    val authorWords = significantWords(author.orEmpty())
    if (wanted.isEmpty() || !(significantWords(title) + authorWords).containsAll(wanted)) return false

    val mainTitle = significantWords(title.split(SUBTITLE_START, limit = 2).first())
    return wanted.any { it in authorWords } || mainTitle.count { it in wanted } * 2 > mainTitle.size
}

private fun significantWords(text: String): Set<String> {
    val plain = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(ACCENTS, "")
        .lowercase(Locale.ROOT)
        .replace(POSSESSIVE, "")
    val words = WORD.findAll(plain).map { it.value }.toSet()
    return (words - SMALL_WORDS).ifEmpty { words }
}

private val SUBTITLE_START = Regex("""[:;(]|,\s|\s[-–—]\s""")
private val ACCENTS = Regex("""\p{Mn}+""")
private val POSSESSIVE = Regex("""['’]s\b""")
private val WORD = Regex("""[\p{L}\p{N}]+""")
private val SMALL_WORDS =
    setOf("a", "an", "the", "of", "and", "or", "in", "on", "to", "le", "la", "les", "de", "du", "et")
