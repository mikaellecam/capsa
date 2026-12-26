package app.capsa.feature.reader.image

import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.SourceType
import app.capsa.core.model.WorkSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActivePartTest {
    private fun source(id: String, type: SourceType = SourceType.LOCAL_FILE) = WorkSource(
        id = id,
        workId = "w",
        sourceType = type,
        displayName = id,
        uriOrRemoteId = id,
        format = FileFormat.CBZ,
    )

    private fun chapter(source: String) = Chapter(workId = "w", sourceId = source, title = "")

    @Test
    fun `each volume opens its own file`() {
        val sources = listOf(source("c"), source("b"), source("a"))
        val chapters = listOf(chapter("a"), chapter("b"), chapter("c"))
        assertEquals("a", sourceForPart(sources, chapters, chapters[0])?.id)
        assertEquals("b", sourceForPart(sources, chapters, chapters[1])?.id)
        assertNull("its file was removed", sourceForPart(sources.drop(1), chapters, chapters[2]))
    }

    @Test
    fun `another copy of a single file can be the active one`() {
        val chapters = listOf(chapter("old"))
        assertEquals("copy", sourceForPart(listOf(source("copy"), source("old")), chapters, chapters[0])?.id)
        assertEquals("old", sourceForPart(listOf(source("old"), source("copy")), chapters, chapters[0])?.id)
        assertEquals("replaced", "copy", sourceForPart(listOf(source("copy")), chapters, chapters[0])?.id)
        assertEquals("no chapters", "copy", sourceForPart(listOf(source("copy")), emptyList(), null)?.id)
    }

    @Test
    fun `a web series opens the chapter that was just loaded`() {
        val chapters = listOf(chapter("file"), chapter("web"))
        val sources = listOf(source("web", SourceType.WEB), source("file"))
        assertEquals("web", sourceForPart(sources, chapters, chapters[0])?.id)
    }
}
