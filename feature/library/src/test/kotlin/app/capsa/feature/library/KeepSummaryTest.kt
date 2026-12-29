package app.capsa.feature.library

import app.capsa.core.model.FileDownload
import app.capsa.core.model.FileFormat
import app.capsa.core.model.SourceType
import app.capsa.core.model.WorkSource
import app.capsa.feature.library.components.KeepAction
import app.capsa.feature.library.components.keepSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class KeepSummaryTest {
    private fun file(id: String, isKept: Boolean = false) = WorkSource(
        id = id,
        workId = "w",
        sourceType = SourceType.CAPSA_SERVER,
        displayName = id,
        uriOrRemoteId = id,
        format = FileFormat.CBZ,
        localCachePath = if (isKept) "/$id.cbz" else null,
    )

    @Test
    fun `says what is here and what can be done`() {
        val none = listOf(file("a"), file("b"))
        val some = listOf(file("a", isKept = true), file("b"), file("c"))
        assertEquals("Streamed from your server" to KeepAction.KEEP, keepSummary(none, emptyMap()))
        assertEquals("1 of 3 files on this device" to KeepAction.KEEP_REST, keepSummary(some, emptyMap()))
        assertEquals("On this device" to KeepAction.REMOVE, keepSummary(some.take(1), emptyMap()))

        val running = mapOf("b" to FileDownload.Running(40), "c" to FileDownload.Waiting)
        assertEquals("Downloading · 2 files left · 40%" to KeepAction.STOP, keepSummary(some, running))
        val failed = mapOf("b" to FileDownload.Failed("No room."), "c" to FileDownload.Waiting)
        assertEquals("the rest goes on", "Downloading" to KeepAction.STOP, keepSummary(some, failed))
        assertEquals("No room." to KeepAction.RETRY, keepSummary(some, failed - "c"))
    }
}
