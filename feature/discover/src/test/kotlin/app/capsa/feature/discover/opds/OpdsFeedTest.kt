package app.capsa.feature.discover.opds

import app.capsa.core.model.OpdsServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class OpdsFeedTest {

    private val base = "https://books.home.org:8443/opds/".toHttpUrl()

    private fun feed(body: String): OpdsFeed {
        val xml = """<feed xmlns="http://www.w3.org/2005/Atom"><title>My books</title>$body</feed>"""
        return parseOpdsFeed(xml.toByteArray(), base)
    }

    @Test
    fun `reads folders, books, paging and search`() {
        val feed = feed(
            """
            <link rel="self" type="application/atom+xml" href="/opds/"/>
            <link rel="next" type="application/atom+xml" href="/opds/?page=2"/>
            <link rel="search" type="application/atom+xml" href="/opds/search/{searchTerms}{?page}"/>
            <entry><title>By author</title>
              <link rel="subsection" type="application/atom+xml;profile=opds-catalog" href="authors"/></entry>
            <entry><title>Dune</title><author><name>Frank Herbert</name></author>
              <link rel="http://opds-spec.org/image/thumbnail" type="image/jpeg" href="/c/1.jpg"/>
              <link rel="http://opds-spec.org/acquisition" type="application/pdf" href="/d/1.pdf"/>
              <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/d/1.epub"/>
              <link rel="related" type="application/atom+xml" href="/more"/></entry>
            """,
        )

        assertEquals("https://books.home.org:8443/opds/?page=2", feed.nextUrl)
        val (folder, book) = feed.entries
        assertEquals("https://books.home.org:8443/opds/authors", folder.feedUrl)
        assertNull(folder.download)
        assertNull(book.feedUrl)
        assertEquals("Frank Herbert", book.subtitle)
        assertEquals("https://books.home.org:8443/c/1.jpg", book.coverUrl)
        assertEquals(OpdsDownload("https://books.home.org:8443/d/1.epub", "epub", null), book.download)
        assertEquals(
            "https://books.home.org:8443/opds/search/dune%20%26%20co",
            buildSearchUrl(requireNotNull(feed.searchTemplate), " dune & co ", base),
        )
    }

    @Test
    fun `offers that must be bought or can't be opened are not downloads`() {
        val entries = feed(
            """
            <entry><title>Paid</title>
              <link rel="http://opds-spec.org/acquisition/buy" type="application/epub+zip" href="/buy"/></entry>
            <entry><title>Kindle</title>
              <link rel="http://opds-spec.org/acquisition" type="application/x-mobipocket-ebook" href="/k"/></entry>
            """,
        ).entries
        assertEquals(listOf(null, null), entries.map { it.download })
        assertEquals(listOf(null, null), entries.map { it.feedUrl })
    }

    @Test
    fun `finds the books among search results and their best file`() {
        val results = feed(
            """
            <entry><title>Authors</title><link type="application/atom+xml" href="/ebooks/authors/search.opds/?query=x"/></entry>
            <entry><title>Frankenstein</title><link type="application/atom+xml" href="/ebooks/84.opds"/></entry>
            """,
        ).entries
        assertEquals(listOf("Frankenstein"), booksIn(results, OpdsServer.GUTENBERG.bookFeedPattern).map { it.title })
        assertEquals(emptyList<OpdsEntry>(), booksIn(results, bookFeedPattern = null))

        val book = feed(
            listOf("EPUB (no images)" to "/a", "EPUB3 (E-readers)" to "/b").joinToString("") { (label, href) ->
                """<entry><link rel="http://opds-spec.org/acquisition" type="application/epub+zip"
                    title="$label" href="$href"/></entry>"""
            },
        )
        assertEquals("https://books.home.org:8443/b", book.bestDownload()?.url)
    }

    @Test
    fun `rejects web pages and documents with a doctype`() {
        listOf(
            "<html><body/></html>",
            """<!DOCTYPE feed [<!ENTITY a "b">]><feed xmlns="http://www.w3.org/2005/Atom"/>""",
        ).forEach { assertThrows(IllegalArgumentException::class.java) { parseOpdsFeed(it.toByteArray(), base) } }
    }

    @Test
    fun `the login only goes to its own server`() {
        val server = OpdsServer("Home", base.toString(), "me", "secret")
        assertNotNull(authorizationFor(server, "https://books.home.org:8443/d/1.epub".toHttpUrl()))
        listOf("https://cdn.org/1.epub", "https://books.home.org/1.epub", "http://books.home.org:8443/1.epub")
            .forEach { assertNull(it, authorizationFor(server, it.toHttpUrl())) }
    }

    @Test
    fun `completes the address of a server`() {
        assertEquals("https://books.home.org/opds", normalizeServerUrl(" books.home.org/opds "))
        assertEquals("http://192.168.1.10:8080/opds", normalizeServerUrl("http://192.168.1.10:8080/opds"))
        assertNull(normalizeServerUrl("ftp://192.168.1.10/opds"))
        assertNull(normalizeServerUrl(""))
    }
}
