package app.capsa.feature.discover

import app.capsa.core.model.FileFormat
import app.capsa.core.model.SourceType
import app.capsa.core.model.WorkSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebSeriesTitleTest {
    private fun chapter(title: String, url: String = "https://example.org/x") = WebChapter(url, title, emptyList())

    private fun followed(title: String, url: String = "https://example.org/old", workId: String = "w") = WorkSource(
        workId = workId,
        sourceType = SourceType.WEB,
        displayName = title,
        uriOrRemoteId = url,
        format = FileFormat.CBZ,
    )

    @Test
    fun readsSeriesAndChapterFromPageTitles() {
        mapOf(
            "Moon Garden Chapter 45 - Site" to WebSeriesTitle("Moon Garden", 45f),
            "Read Moon Garden Manga Ch. 45.5 Online Free" to WebSeriesTitle("Moon Garden", 45.5f),
            "Moon Garden - Chapter 45 | Site" to WebSeriesTitle("Moon Garden", 45f),
            "Moon Garden Vol. 3 Chapter 45" to WebSeriesTitle("Moon Garden", 45f),
            "[Season 3] Ep. 200 | Moon Garden" to WebSeriesTitle("Moon Garden", 200f),
            "Chapter 45: The Gate - Moon Garden - Site" to WebSeriesTitle("Moon Garden", 45f),
            "Scan Moon Garden Chapitre 12 VF" to WebSeriesTitle("Moon Garden", 12f),
            "Moon Garden 1045 VF - Site" to WebSeriesTitle("Moon Garden", 1045f),
            "Moon: Two Rivers Chapter 3" to WebSeriesTitle("Moon: Two Rivers", 3f),
            "Area 51 Chapter 3" to WebSeriesTitle("Area 51", 3f),
            "Moon Garden - Site" to WebSeriesTitle("Moon Garden", null),
        ).forEach { (title, expected) -> assertEquals(title, expected, parseWebSeriesTitle(title)) }
    }

    @Test
    fun recognisesOnlyChaptersOfTheSameSeries() {
        val moon = followed("Moon: Two Rivers Chapter 3 - Site")
        val all = listOf(moon)
        assertEquals(moon, findFollowedSeries(chapter("Moon: Two Rivers Chapter 4 - Site"), all, null))
        assertNull("other series", findFollowedSeries(chapter("Moon: Three Hills Chapter 4 - Site"), all, null))
        val elsewhere = chapter("Moon: Two Rivers Chapter 4", "https://other.org/4")
        assertNull("other site", findFollowedSeries(elsewhere, all, null))
        assertEquals("site moved", moon, findFollowedSeries(elsewhere, all, openedFor = "w"))
    }

    @Test
    fun aTitleThatOnlyNamesTheSiteMatchesNothing() {
        val series = followed("Chapter 3 - Example", workId = "w")
        assertNull(findFollowedSeries(chapter("Chapter 4 - Example"), listOf(series), null))
        assertNull(findFollowedSeries(chapter(""), listOf(followed("")), "w"))
    }

    @Test
    fun knowsTheChapterItStoppedAt() {
        val source = followed("Moon Chapter 3")
        assertTrue(isSameChapter(chapter("Anything", "https://example.org/old"), source))
        assertTrue(isSameChapter(chapter("Moon Chapter 3 - New Site"), source))
        assertFalse(isSameChapter(chapter("Moon Chapter 4"), source))
        assertFalse(isSameChapter(chapter("Moon"), followed("Moon")))
    }
}
