package app.capsa.core.model

import kotlinx.serialization.Serializable
import java.net.URLEncoder

/** A website the in-app browser can search. [urlTemplate] holds [QUERY] where the search words go. */
@Serializable
data class SearchSite(
    val name: String,
    val urlTemplate: String,
) {
    val homeUrl: String
        get() = ORIGIN.find(urlTemplate)?.value ?: urlTemplate

    /** Search results for [query], or the home page when it is blank. */
    fun searchUrl(query: String): String {
        val words = query.trim()
        if (words.isEmpty()) return homeUrl
        // %20 is valid in both paths and query strings, "+" only in the latter.
        return urlTemplate.replace(QUERY, URLEncoder.encode(words, "UTF-8").replace("+", "%20"))
    }

    companion object {
        const val QUERY = "{query}"
        private val ORIGIN = Regex("^https://[^/?#]+")
        private val TEMPLATE = Regex("^https://[^/?#{\\s]+[/?#]\\S*\\{query\\}\\S*$")

        fun isValidTemplate(template: String): Boolean = TEMPLATE.matches(template)

        /** Searches the whole web, for comics that book sites do not have. */
        val WEB = SearchSite("DuckDuckGo", "https://duckduckgo.com/?q={query}")

        val BUILT_IN = listOf(
            SearchSite("Standard Ebooks", "https://standardebooks.org/ebooks?query={query}"),
            SearchSite("Gutenberg", "https://www.gutenberg.org/ebooks/search/?query={query}"),
            SearchSite("Open Library", "https://openlibrary.org/search?q={query}"),
            SearchSite("Internet Archive", "https://archive.org/search?query={query}"),
            WEB,
        )
    }
}

/** Built-in and user-added sites. [default] is the one "Find in Browser" opens. */
data class SearchSites(
    val custom: List<SearchSite> = emptyList(),
    val defaultTemplate: String? = null,
) {
    val all: List<SearchSite> get() = custom + SearchSite.BUILT_IN
    val default: SearchSite
        get() = chosen ?: SearchSite.BUILT_IN.first()

    /** The built-in default only has books. */
    val defaultForComics: SearchSite get() = chosen ?: SearchSite.WEB

    private val chosen: SearchSite? get() = all.firstOrNull { it.urlTemplate == defaultTemplate }
}
