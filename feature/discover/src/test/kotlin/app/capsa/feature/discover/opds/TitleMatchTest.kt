package app.capsa.feature.discover.opds

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleMatchTest {

    private fun check(expected: Boolean, query: String, title: String, author: String? = null) =
        assertEquals("$query -> $title", expected, matchesClosely(query, title, author))

    @Test
    fun `keeps the book that was asked for`() {
        check(true, "dune", "Dune", "Frank Herbert")
        check(true, "dune herbert", "Dune Messiah", "Frank Herbert")
        check(true, "frankenstein", "Frankenstein; or, The modern Prometheus")
        check(true, "sherlock holmes", "The Adventures of Sherlock Holmes")
        check(true, "alice wonderland", "Alice\u2019s Adventures in Wonderland")
        check(true, "jane austen", "Pride and Prejudice", "Jane Austen")
        check(true, "les miserables", "Les Mis\u00e9rables")
        check(true, "20,000 leagues", "20,000 Leagues Under the Sea: a voyage", "Jules Verne")
    }

    @Test
    fun `drops books that only mention it`() {
        listOf(
            "Janet of the Dunes",
            "The Dune Country",
            "Life in the Shifting Dunes",
            "Au clair de la dune (French)",
            "Sand dunes story",
            "The outermost house : A year of life on the great beach of Cape Cod",
        ).forEach { check(false, "dune", it, "829 downloads") }
        check(false, "frankenstein", "The World's Greatest Books \u2014 Volume 08 \u2014 Fiction")
        check(false, "  ", "Dune")
    }
}
