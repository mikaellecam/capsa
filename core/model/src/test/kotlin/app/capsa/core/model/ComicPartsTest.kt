package app.capsa.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicPartsTest {
    private fun part(
        volume: Float?,
        number: Float? = 1f,
        file: String = "a",
        firstPage: Int = 0,
        pages: Int = 100,
        title: String = partLabel(volume, null),
    ) = Chapter(
        id = "$file:$firstPage",
        workId = "w",
        sourceId = file,
        volume = volume,
        number = number,
        firstPage = firstPage,
        pageCount = pages,
        title = title,
    )

    /** Applies the changed rows, in reading order. */
    private fun List<Chapter>.with(changed: List<Chapter>): List<Chapter> =
        (filter { old -> changed.none { it.id == old.id } } + changed)
            .sortedWith(compareBy({ it.volume ?: 0f }, { it.number ?: 0f }))

    private fun List<Chapter>.summary() = map { "${it.title} @${it.firstPage}+${it.pageCount}" }

    @Test
    fun `a part ends where the next one of its file starts`() {
        val parts = listOf(part(1f), part(2f, firstPage = 100), part(3f, file = "b", firstPage = 0))
        assertEquals(0 until 100, pagesOfPart(parts[0], parts, 250))
        assertEquals(100 until 250, pagesOfPart(parts[1], parts, 250))
        assertEquals(0 until 80, pagesOfPart(parts[2], parts, 80))
        assertTrue("file shorter than expected", pagesOfPart(parts[1], parts, 50).isEmpty())
    }

    @Test
    fun `volumes can be marked in any order`() {
        val whole = part(null, pages = 300, title = "Berserk Complete").copy(currentPage = 201)
        val two = listOf(whole).with(cutPart(whole, listOf(whole), 200, 300, 200))
        assertEquals(listOf("Vol. 1 @0+200", "Vol. 2 @200+100"), two.summary())
        assertEquals("jumped over, not read", 0, two[0].currentPage)
        val three = two.with(cutPart(two[0], two, 100, 200, 100))
        assertEquals(listOf("Vol. 1 @0+100", "Vol. 2 @100+100", "Vol. 3 @200+100"), three.summary())
        assertEquals("the volumes keep their place", two[1].id, three[2].id)
        assertTrue("nothing to cut", cutPart(whole, listOf(whole), 0, 300, 0).isEmpty())
    }

    @Test
    fun `cutting never renumbers real chapters`() {
        val chapters = listOf(part(3f, 11f, title = "Dawn"), part(3f, 12f, firstPage = 100, title = "Vol. 3 · Ch. 12"))
        val cut = chapters.with(cutPart(chapters[0], chapters, 40, 100, 40))
        assertEquals(listOf("Dawn @0+40", "Vol. 3 · Ch. 11.5 @40+60", "Vol. 3 · Ch. 12 @100+100"), cut.summary())
    }

    @Test
    fun `a volume followed by another file is cut into chapters`() {
        val files = listOf(part(3f, title = "Vol. 3 · Ch. 1 · 100 pp"), part(4f, file = "b"))
        val cut = files.with(cutPart(files[0], files, 40, 100, 40))
        assertEquals(listOf("Vol. 3 · Ch. 1 @0+40", "Vol. 3 · Ch. 2 @40+60", "Vol. 4 @0+100"), cut.summary())
    }

    @Test
    fun `cutting does not move the percentage`() {
        val whole = part(null, pages = 400)
        val cut = cutPart(whole, listOf(whole), 100, 400, 100)
        assertEquals(0.25f, overallProgress(listOf(whole), 0, 0.25f), 0.001f)
        assertEquals(0.25f, overallProgress(cut, 1, 0f), 0.001f)
        val unknown = listOf(part(1f, pages = 1), part(2f))
        assertEquals("unknown lengths count the same", 0.5f, overallProgress(unknown, 1, 0f), 0.001f)
    }

    @Test
    fun `joining is the reverse of cutting`() {
        val before = listOf(part(1f, pages = 300), part(2f, firstPage = 300), part(3f, firstPage = 400))
        val cut = before.with(cutPart(before[0], before, 120, 300, 120))
        assertEquals(listOf(1f, 2f, 3f, 4f), cut.map { it.volume })
        val changed = joinToPrevious(cut[0], cut[1].copy(currentPage = 30), cut, 120)
        assertEquals(150, changed.first().currentPage)
        assertEquals(before.summary(), (cut - cut[1]).with(changed).summary())
    }

    @Test
    fun `adding a file only adds what is new`() {
        val live = setOf("a")
        val existing = listOf(part(1f).copy(currentPage = 40))
        val second = part(2f, file = "b")
        assertEquals(listOf(second), mergeParts(existing, listOf(second), live))
        assertTrue("same volume again", mergeParts(existing, listOf(part(1f, file = "b")), live).isEmpty())
    }

    @Test
    fun `a part whose file was lost gets the new one and keeps its progress`() {
        val existing = listOf(part(1f).copy(currentPage = 40), part(2f, file = "gone"))
        val merged = mergeParts(existing, listOf(part(1f, file = "b", pages = 90)), emptySet()).single()
        assertEquals("a:0" to "b", merged.id to merged.sourceId)
        assertEquals(40 to 90, merged.currentPage to merged.pageCount)

        val place = buildPageLocator(39, 100)
        val withPlace = listOf(part(1f).copy(currentPage = 40, progressLocator = place))
        val sameStart = mergeParts(withPlace, listOf(part(1f, file = "b")), emptySet()).single()
        val otherStart = mergeParts(withPlace, listOf(part(1f, file = "b", firstPage = 5)), emptySet()).single()
        assertEquals(place, sameStart.progressLocator)
        assertEquals("counted in the whole file", null, otherStart.progressLocator)

        val chapters = listOf(
            part(1f, 1f, file = "b", pages = 20),
            part(1f, 2f, file = "b", firstPage = 20, pages = 70),
        )
        val whole = mergeParts(existing, chapters, emptySet()).single()
        assertEquals("read in one piece, so kept in one piece", "a:0", whole.id)
        assertEquals(40 to 90, whole.currentPage to whole.pageCount)
    }
}
