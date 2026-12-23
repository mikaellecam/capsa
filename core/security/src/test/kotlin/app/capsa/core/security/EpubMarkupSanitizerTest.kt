package app.capsa.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class EpubMarkupSanitizerTest {

    private fun clean(html: String): String = EpubMarkupSanitizer.sanitize(html).sanitizedHtml

    @Test
    fun `keeps prose and attribute text that looks like a handler`() {
        val html = """<p title="turn on = go, a > b">retry once = True and only = 5</p>""" +
            """<br/><img src="a/b.png" alt="x"/>"""
        assertEquals(html, clean(html))
    }

    @Test
    fun `self-closing script does not swallow the chapter`() {
        val html = """<head><script src="a.js"/></head><p>Chapter text</p><script>x()</script><p>End</p>"""
        assertEquals("<p>Chapter text</p><p>End</p>", clean(html))
        assertEquals("<p>Chapter text</p>", clean("""<script src="a.js"/><p>Chapter text</p><script>x()</script>"""))
    }

    @Test
    fun `reports scripts inside head`() {
        val result = EpubMarkupSanitizer.sanitize("<head><script>x()</script><script src='a.js'/></head><p>Text</p>")
        assertEquals("<p>Text</p>", result.sanitizedHtml)
        assertEquals(2, result.scriptsRemoved)
    }

    @Test
    fun `keeps text wrapped by object and form`() {
        assertEquals("""<img src="c.jpg"/>""", clean("""<object data="c.svg"><img src="c.jpg"/></object>"""))
        assertEquals("<p>Quiz</p>", clean("""<form action="x"><p>Quiz</p></form>"""))
    }

    @Test
    fun `strips handlers however they are written`() {
        val variants = listOf(
            """<img src="x" onerror="e()">""",
            """<img/onerror=e()>""",
            """<img src="x"onerror='e()'>""",
            """<img src="x" OnError = e() ">""",
            "<img src=\"x\"\nonerror=e()>",
        )
        for (html in variants) {
            val result = EpubMarkupSanitizer.sanitize("<p>a</p>$html<p>b</p>")
            assertFalse(html, result.sanitizedHtml.contains("onerror", ignoreCase = true))
            assertEquals(html, 1, result.eventHandlersRemoved)
        }
    }

    @Test
    fun `neutralizes script urls and remote resources but keeps links`() {
        assertEquals("""<a href="#">x</a>""", clean("""<a href=" javascript:e()">x</a>"""))
        assertEquals("""<img src=""/>""", clean("""<img src='https://t.example/p.gif'/>"""))
        assertEquals("""<img src="">""", clean("""<img src=https://t.example/p.gif>"""))
        val link = """<a href="https://example.org/">site</a>"""
        assertEquals(link, clean(link))
    }

    @Test
    fun `unclosed script loses only its tag and stays fast`() {
        assertEquals("<p>a</p><p>b</p>", clean("<p>a</p><script><p>b</p>"))
        assertEquals("", clean("<script>".repeat(200_000)))
    }

    @Test
    fun `decodes declared and marked charsets`() {
        val text = "caf\u00e9 \u201cd\u00e9j\u00e0\u201d"
        val latin1 = """<?xml version="1.0" encoding="iso-8859-1"?><p>$text</p>"""
        assertEquals(latin1, EpubMarkupSanitizer.decodeMarkup(latin1.toByteArray(charset("windows-1252"))))
        // Books an older gate rewrote are UTF-8 but still declare their old charset.
        assertEquals(latin1, EpubMarkupSanitizer.decodeMarkup(latin1.toByteArray()))
        assertEquals(text, EpubMarkupSanitizer.decodeMarkup("\uFEFF$text".toByteArray()))
        assertEquals(text, EpubMarkupSanitizer.decodeMarkup(text.toByteArray(Charsets.UTF_16)))
    }
}
