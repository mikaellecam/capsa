package app.capsa.feature.discover

import app.capsa.core.model.SearchSite
import app.capsa.core.model.SearchSites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSiteTest {
    private val site = SearchSite("Example", "https://example.org/find/{query}")

    @Test
    fun buildsSearchAndHomeAddresses() {
        assertEquals("https://example.org/find/Pride%20%26%20Prejudice", site.searchUrl(" Pride & Prejudice "))
        assertEquals("https://example.org", site.searchUrl(""))
    }

    @Test
    fun acceptsOnlyHttpsTemplatesWithTheQueryOutsideTheHost() {
        assertTrue(SearchSite.BUILT_IN.all { SearchSite.isValidTemplate(it.urlTemplate) })
        assertTrue(SearchSite.isValidTemplate("https://example.org?q={query}"))
        listOf(
            "http://example.org/?q={query}",
            "https://example.org/",
            "https://{query}.example.org/",
            "https:///?q={query}",
            "javascript:alert({query})",
        ).forEach { assertFalse(it, SearchSite.isValidTemplate(it)) }
    }

    @Test
    fun removedDefaultFallsBackToABuiltInSite() {
        val sites = SearchSites(custom = listOf(site), defaultTemplate = site.urlTemplate)
        assertEquals(site, sites.default)
        assertEquals(SearchSite.BUILT_IN.first(), sites.copy(custom = emptyList()).default)
    }

    @Test
    fun tellsAddressesFromSearchWords() {
        assertEquals("https://example.org", parseBrowserAddress("example.org"))
        assertNull(parseBrowserAddress("mary shelley"))
    }
}
