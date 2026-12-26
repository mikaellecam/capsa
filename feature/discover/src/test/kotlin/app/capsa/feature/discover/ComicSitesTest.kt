package app.capsa.feature.discover

import app.capsa.core.model.MediaType
import app.capsa.core.model.SearchSite
import app.capsa.core.model.SearchSites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicSitesTest {
    private val site = SearchSite("Example", "https://example.org/find/{query}")

    private fun scan(url: String, template: String = "") =
        parseFoundSearch("""{"url":"$url","template":"$template"}""")

    @Test
    fun comicsSearchTheWebUntilTheReaderHasASite() {
        val none = SearchSites(builtIn = SearchSite.COMIC_BUILT_IN)
        assertEquals(SearchSite.WEB, none.default)
        assertEquals(site, none.copy(custom = listOf(site), defaultTemplate = site.urlTemplate).default)
        // A book site never answers for comics.
        assertEquals(SearchSite.WEB, none.copy(defaultTemplate = SearchSite.BUILT_IN.first().urlTemplate).default)
    }

    @Test
    fun namesTheMediumOnlyOnTheWeb() {
        assertEquals(
            "https://duckduckgo.com/?q=One%20Title%20manga",
            browserSearchUrl(SearchSite.WEB, "One Title", MediaType.MANGA),
        )
        assertEquals("https://example.org/find/One%20Title", browserSearchUrl(site, "One Title", MediaType.MANGA))
        assertEquals("https://duckduckgo.com/?q=Dune", browserSearchUrl(SearchSite.WEB, "Dune", MediaType.BOOK))
        assertEquals("https://duckduckgo.com", browserSearchUrl(SearchSite.WEB, "", MediaType.MANGA))
        assertEquals("Example Title", buildBrowserQuery(" Example Title ", "Author", MediaType.MANGA))
        assertEquals("Dune Frank Herbert", buildBrowserQuery("Dune", "Frank Herbert", MediaType.BOOK))
    }

    @Test
    fun learnsFromTheAddressOfASearch() {
        assertEquals(
            "https://example.org/?s={query}&type=manga",
            searchTemplateFromAddress("https://example.org/?s=one+piece&type=manga#top"),
        )
        assertEquals(
            "https://example.org/search/{query}",
            searchTemplateFromAddress("https://example.org/search/a%20b/2"),
        )
        listOf(
            "https://example.org/",
            "https://example.org/?s=",
            "https://example.org/search",
            "https://example.org/search/",
            "https://example.org/one-piece/chapter-1?page=2",
            "http://example.org/?s=one",
        ).forEach { assertNull(it, searchTemplateFromAddress(it)) }
    }

    @Test
    fun trustsThePageOnlyAboutItsOwnSite() {
        val form = "https://example.org/?s={query}"
        assertEquals(FoundSearch("example.org", form, isProven = false), scan("https://www.example.org/ch/1", form))
        assertEquals(form, scan("https://read.example.org/ch/1", form)?.template)
        assertTrue(scan("https://example.org/?q=one", form)!!.isProven)
        assertNull(scan("https://example.org/ch/1", "https://elsewhere.org/?s={query}"))
        assertNull(scan("https://example.org/ch/1", "http://example.org/?s={query}"))
        assertNull(scan("https://example.org/ch/1", "javascript:alert({query})"))
        assertNull(scan("https://192.168.1.1/ch/1", "https://192.168.1.1/?s={query}"))
        assertNull(scan("https://example.org/ch/1"))
        assertNull(parseFoundSearch("null"))
        assertFalse(isSameSite("notexample.org", "example.org"))
    }
}
