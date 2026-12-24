package app.capsa.feature.rankings

import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ReadingMetricsTest {
    private val today = LocalDate.of(2026, 12, 24)

    private fun session(
        daysAgo: Long,
        seconds: Long,
        type: MediaType = MediaType.BOOK,
        delta: Float = 0f,
    ): ReadingSession {
        val end = today.minusDays(daysAgo).atTime(20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return ReadingSession(
            workId = "w",
            mediaType = type,
            startedAt = end - seconds * 1000,
            endedAt = end,
            durationSeconds = seconds,
            pagesOrPercentDelta = delta,
        )
    }

    private fun metrics(sessions: List<ReadingSession>, days: Int = 7) =
        computeReadingMetrics(sessions, emptyList(), days, ZoneOffset.UTC, today)

    @Test
    fun `short sessions add up to the time really read`() {
        val result = metrics(List(12) { session(0, seconds = 10) })
        assertEquals(2, result.readTodayMinutes)
        assertEquals(2, result.totalMinutes)
    }

    @Test
    fun `streak survives until today is over and stops at a gap`() {
        assertEquals(2, metrics(listOf(session(1, 600), session(2, 5), session(4, 600))).currentStreakDays)
        assertEquals(0, metrics(listOf(session(2, 600))).currentStreakDays)
    }

    @Test
    fun `totals only cover the chosen window`() {
        val sessions = listOf(session(0, 600), session(6, 600), session(7, 600))
        assertEquals(20, metrics(sessions).totalMinutes)
        assertEquals(30, metrics(sessions, days = 30).totalMinutes)
    }

    @Test
    fun `progress is labelled in the unit each format records`() {
        assertEquals("+13%", sessionProgressLabel(session(0, 60, MediaType.BOOK, 0.13f)))
        assertEquals("+40%", sessionProgressLabel(session(0, 60, MediaType.WEBTOON, 40f)))
        assertEquals("+7 pg", sessionProgressLabel(session(0, 60, MediaType.MANGA, 7f)))
        assertNull(sessionProgressLabel(session(0, 60, MediaType.BOOK, 0.001f)))
        val mixed = listOf(session(0, 60, MediaType.MANGA, 7f), session(0, 60, MediaType.WEBTOON, 40f))
        assertEquals(7, metrics(mixed).totalPagesDelta)
    }
}
