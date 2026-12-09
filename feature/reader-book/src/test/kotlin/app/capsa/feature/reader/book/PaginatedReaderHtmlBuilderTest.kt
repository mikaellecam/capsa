package app.capsa.feature.reader.book

import app.capsa.core.model.BookPageTurnAnimation
import app.capsa.core.model.BookReaderPreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaginatedReaderHtmlBuilderTest {

    @Test
    fun `renders has-note class and annotation id for highlights with notes`() {
        val html = buildStyledReaderHtml(
            chapterTitle = "Chapter 1",
            chapterBodyHtml = "<p>The silent stars watched over the valley below.</p>",
            preferences = BookReaderPreferences(pageTurnAnimation = BookPageTurnAnimation.CURL_3D),
            highlights = listOf(
                ChapterHighlightDecoration(
                    annotationId = "ann-note-1",
                    quoteText = "silent stars",
                    cssClass = "annotation-indigo",
                    hasNote = true,
                ),
                ChapterHighlightDecoration(
                    annotationId = "ann-hl-2",
                    quoteText = "valley below",
                    cssClass = "annotation-sage",
                    hasNote = false,
                ),
            ),
        )

        assertTrue(
            html.contains(
                """<span class="annotation-indigo has-note" data-annotation-id="ann-note-1">silent stars</span>""",
            ),
        )
        assertTrue(
            html.contains(
                """<span class="annotation-sage" data-annotation-id="ann-hl-2">valley below</span>""",
            ),
        )
        assertFalse(
            html.contains("""data-annotation-id="ann-hl-2" class="annotation-sage has-note""""),
        )
        assertTrue(html.contains(".has-note"))
        assertTrue(html.contains("inspectNoteAtPoint"))
        assertTrue(html.contains("capsa-cards-track"))
        assertTrue(html.contains("setHudOverview"))
        assertTrue(html.contains("let pageTurnAnim = 'CURL_3D';"))
    }
}
