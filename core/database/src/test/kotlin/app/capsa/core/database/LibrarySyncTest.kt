package app.capsa.core.database

import app.capsa.core.model.SyncChange
import app.capsa.core.model.SyncRecord
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySyncTest {

    private var rows = SyncedRows(emptyList(), emptyList(), emptyList())
    private var shadow: Map<SyncKey, SyncShadow> = emptyMap()
    private var rev = 0L

    private fun json(text: String) = CapsaJson.parseToJsonElement(text) as JsonObject

    /** [name] is the kind, the id and the group. */
    private fun record(name: String, value: String, at: Long = 100): SyncRecord {
        val (kind, id, group) = name.split(' ')
        return SyncRecord(kind, id, group, ++rev, at, json(value))
    }

    private fun receive(
        news: List<SyncRecord> = emptyList(),
        results: List<SyncRecord> = emptyList(),
        sent: List<SyncChange> = emptyList(),
        ownFiles: Set<String> = emptySet(),
    ): Received = receive(rows, shadow, results, news, sent, ownFiles).also { shadow = it.shadow }

    private fun toSend() = changesToSend(rows, shadow)

    private fun sentGroups() = toSend().map { "${it.kind} ${it.group}" }

    private fun addTitle() = receive(
        listOf(
            record("work w details", """{"mediaType":"MANGA","title":"Berserk","authors":["Miura"],"tags":[]}"""),
            record("work w cover", """{"address":"/cover?v=1"}"""),
            record("source f source", """{"workId":"w","type":"CAPSA_SERVER","name":"a.cbr","format":"CBR"}"""),
            record("source f deleted", """{"deleted":false}"""),
            record("chapter c info", """{"workId":"w","sourceId":"f","volume":1.0,"title":"Vol. 1","pageCount":9}"""),
            record("chapter c deleted", """{"deleted":false}"""),
            record("work w status", """{"status":"PLAN_TO_READ","startedAt":null,"finishedAt":null}"""),
            record("work w deleted", """{"deleted":false}"""),
        ),
    )

    private fun turnPage(page: Int, at: Long, isRead: Boolean = false) {
        val chapter = rows.chapters.getValue("c")
        rows.chapters["c"] = chapter.copy(
            currentPage = page,
            progressLocator = """{"v":2,"page":$page,"pages":9}""",
            isRead = isRead,
            lastReadAt = at,
            updatedAt = at,
        )
    }

    private fun place(page: Int, at: Long) =
        """{"locator":{"page":$page,"pages":9,"v":2},"currentPage":$page,"lastReadAt":$at}"""

    @Test
    fun `a title appears once all of it is there, and is not sent back`() {
        receive(listOf(record("work w details", """{"mediaType":"MANGA","title":"Berserk"}""")))
        assertNotNull(rows.works.getValue("w").deletedAt)
        addTitle()
        val work = rows.works.getValue("w")
        assertNull(work.deletedAt)
        assertEquals(listOf("Berserk", "[\"Miura\"]", "MANGA"), listOf(work.title, work.authorsJson, work.mediaType))
        assertEquals("the server unpacks it", "CBZ", rows.sources.getValue("f").format)
        assertEquals(9, rows.chapters.getValue("c").pageCount)
        assertTrue(toSend().isEmpty())
    }

    @Test
    fun `only what changed is sent, until the server has answered`() {
        addTitle()
        turnPage(3, at = 200)
        assertEquals(listOf("chapter position"), sentGroups())
        val sent = toSend()
        assertEquals("nothing was agreed on before", 0L, sent.single().baseRev)
        assertEquals(200L, sent.single().changedAt)

        val answer = record("chapter c position", place(3, at = 200), at = 200)
        receive(results = listOf(answer), sent = sent)
        assertTrue(toSend().isEmpty())
        turnPage(4, at = 300)
        assertEquals(answer.rev, toSend().single().baseRev)
    }

    @Test
    fun `a page turned during the sync is kept and sent next`() {
        addTitle()
        turnPage(3, at = 200)
        val sent = toSend()
        turnPage(4, at = 210)
        receive(results = listOf(record("chapter c position", place(3, at = 200))), sent = sent)
        assertEquals(4, rows.chapters.getValue("c").currentPage)
        assertEquals(sent.single().baseRev, toSend().single().baseRev)

        // Turned back in the meantime: the server must still hear that this is the latest.
        turnPage(3, at = 200)
        assertEquals(listOf("chapter position"), sentGroups())
    }

    @Test
    fun `news does not replace what was not sent yet`() {
        addTitle()
        turnPage(3, at = 200)
        val received = receive(
            listOf(
                record("chapter c position", place(8, at = 150)),
                record("work w rating", """{"rating":7.5}"""),
            ),
        )
        assertEquals(3, rows.chapters.getValue("c").currentPage)
        assertEquals(7.5f, rows.works.getValue("w").personalRating)
        assertEquals(listOf("chapter position"), sentGroups())
        assertTrue(received.placesFromElsewhere.isEmpty())
    }

    @Test
    fun `tells where another device stopped, also when it wins from this one`() {
        addTitle()
        val news = receive(listOf(record("chapter c position", place(5, at = 300))))
        assertEquals(listOf(5), news.placesFromElsewhere.map { it.currentPage })
        assertEquals("the reader finds its page again", place(5, 300), positionOf("c"))

        turnPage(6, at = 310)
        val sent = toSend()
        val lost = receive(results = listOf(record("chapter c position", place(9, at = 400))), sent = sent)
        assertEquals(listOf(9), lost.placesFromElsewhere.map { it.currentPage })

        val old = receive(listOf(record("chapter c position", place(1, at = 50))))
        assertTrue("not the last thing read", old.placesFromElsewhere.isEmpty())
    }

    private fun positionOf(id: String) = rows.chapters.getValue(id).toGroups().getValue(GROUP_POSITION).toString()

    @Test
    fun `a title with a file of its own outlives its deletion elsewhere`() {
        addTitle()
        val received = receive(listOf(record("work w deleted", """{"deleted":true}""")), ownFiles = setOf("w"))
        assertEquals(setOf("w"), received.detachedWorkIds)
        assertNull(rows.works.getValue("w").deletedAt)
        assertTrue("no longer synced", shadow.isEmpty())
    }

    @Test
    fun `a deletion elsewhere reaches a title without a file here`() {
        addTitle()
        receive(listOf(record("work w deleted", """{"deleted":true}""")))
        assertNotNull(rows.works.getValue("w").deletedAt)
        assertTrue(toSend().isEmpty())
    }

    @Test
    fun `a title from before is combined with what the server has`() {
        addTitle()
        turnPage(7, at = 900)
        rows.works["w"] = rows.works.getValue("w").copy(deletedAt = 950, personalRating = 9f)
        shadow = emptyMap()

        addTitle()
        receive(listOf(record("chapter c position", place(2, at = 100))))
        assertNull("adding it brings it back", rows.works.getValue("w").deletedAt)
        assertEquals("the server decides which one is newer", 7, rows.chapters.getValue("c").currentPage)
        val sent = toSend()
        assertTrue(sent.all { it.baseRev == 0L })
        assertTrue(sentGroups().containsAll(listOf("chapter position", "work rating")))
        assertTrue(sent.none { isServerOnly(it.kind, it.group) })
    }

    @Test
    fun `a copy on this device stays until the server has another version`() {
        fun source(hash: String, name: String) =
            record("source f source", """{"workId":"w","type":"CAPSA_SERVER","name":"$name","hash":"$hash"}""")
        addTitle()
        receive(listOf(source("h1", "a.cbz")))
        rows.sources["f"] = rows.sources.getValue("f").copy(localCachePath = "/copy.cbz", securityStatus = "VERIFIED")
        receive(listOf(source("h1", "renamed.cbz")))
        assertEquals("/copy.cbz", rows.sources.getValue("f").localCachePath)
        assertTrue("not a change to send", toSend().isEmpty())
        receive(listOf(source("h2", "renamed.cbz")))
        assertNull(rows.sources.getValue("f").localCachePath)
        assertEquals("UNVERIFIED", rows.sources.getValue("f").securityStatus)
    }

    @Test
    fun `groups and records of a newer server are ignored`() {
        addTitle()
        receive(listOf(record("work w mood", """{"mood":"x"}"""), record("shelf s info", """{"name":"x"}""")))
        assertTrue(shadow.keys.none { it.group == "mood" || it.kind == "shelf" })
        assertTrue(toSend().isEmpty())
    }

    @Test
    fun `rows survive being cut into groups`() {
        val work = newWork("w", 1).copy(
            title = "Tower", sortTitle = "Tower", authorsJson = """["A \"B\""]""", tagsJson = """["x"]""",
            externalIdsJson = """{"anilist":"1"}""", description = "…", status = "READING", personalRating = 8.3f,
            progressPercent = 1f / 3f, readingRound = 2, currentChapterLabel = "Ch. 2", startedAt = 5, lastReadAt = 6,
            deletedAt = null,
        )
        val copy = work.toGroups().entries.fold(newWork("w", 1)) { row, (group, value) ->
            row.withGroup(group, json(value.toString()), changedAt = 1)
        }
        assertEquals(work, copy)

        val chapter = newChapter("c", 1).copy(
            workId = "w", sourceId = "f", volume = 2.5f, number = 1f, title = "Vol. 2.5", firstPage = 3, pageCount = 9,
            currentPage = 4, progressLocator = """{"v":2,"image":4,"inImage":1.0E-5,"images":9}""", isRead = true,
            lastReadAt = 6, deletedAt = null,
        )
        for (row in listOf(chapter, chapter.copy(progressLocator = "Page 4"), chapter.copy(progressLocator = null))) {
            val same = row.toGroups().entries.fold(newChapter("c", 1)) { copied, (group, value) ->
                copied.withGroup(group, json(value.toString()), changedAt = 1)
            }
            assertEquals(row, same)
        }
    }
}
