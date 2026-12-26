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

        /** Searches the whole web. */
        val WEB = SearchSite("DuckDuckGo", "https://duckduckgo.com/?q={query}")

        val BUILT_IN = listOf(
            SearchSite("Standard Ebooks", "https://standardebooks.org/ebooks?query={query}"),
            SearchSite("Gutenberg", "https://www.gutenberg.org/ebooks/search/?query={query}"),
            SearchSite("Open Library", "https://openlibrary.org/search?q={query}"),
            SearchSite("Internet Archive", "https://archive.org/search?query={query}"),
            WEB,
        )

        /** No comic site ships with Capsa: the reader brings their own. */
        val COMIC_BUILT_IN = listOf(WEB)
    }
}

/** Built-in and user-added sites, for either books or comics. [default] is the one a title is searched on. */
data class SearchSites(
    val custom: List<SearchSite> = emptyList(),
    val defaultTemplate: String? = null,
    val builtIn: List<SearchSite> = SearchSite.BUILT_IN,
) {
    val all: List<SearchSite> get() = custom + builtIn
    val default: SearchSite
        get() = all.firstOrNull { it.urlTemplate == defaultTemplate } ?: builtIn.first()
}
