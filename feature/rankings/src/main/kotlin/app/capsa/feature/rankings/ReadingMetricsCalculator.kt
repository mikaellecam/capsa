package app.capsa.feature.rankings

import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingSession
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.Work
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

internal enum class StatsTimeframe(val label: String, val days: Int) {
    WEEKLY("Weekly", 7),
    MONTHLY("Monthly", 30),
    YEARLY("Yearly", 91),
}

internal data class DailyBucket(
    val date: LocalDate,
    val minutes: Int,
)

internal data class FormatSplit(
    val mediaType: MediaType,
    val label: String,
    val seconds: Long,
    val sessionsCount: Int,
    val fraction: Float,
)

internal data class ReadingMetricsSummary(
    val currentStreakDays: Int = 0,
    val readTodayMinutes: Int = 0,
    val totalMinutes: Int = 0,
    val dailyAverageMinutes: Int = 0,
    val completedWorks: Int = 0,
    val totalSessions: Int = 0,
    val totalPagesDelta: Int = 0,
    val last7Days: List<DailyBucket> = emptyList(),
    val formatSplits: List<FormatSplit> = emptyList(),
)

internal fun computeReadingMetrics(
    sessions: List<ReadingSession>,
    works: List<Work>,
    windowDays: Int = 91,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
): ReadingMetricsSummary {
    val minutesByDate = aggregateMinutesByDate(sessions, zone)
    val streak = computeCurrentStreakDays(minutesByDate, today)
    val readTodayMinutes = minutesByDate[today] ?: 0
    val windowStart = today.minusDays((windowDays - 1).toLong())
    val windowSessions = sessions.filter { session ->
        val day = Instant.ofEpochMilli(session.endedAt).atZone(zone).toLocalDate()
        !day.isBefore(windowStart) && !day.isAfter(today)
    }

    val totalSeconds = windowSessions.sumOf { it.durationSeconds }
    val totalMinutes = (totalSeconds / 60L).toInt()
    val activeDaysCount = windowDays.coerceAtLeast(1)
    val dailyAverageMinutes = (totalMinutes.toFloat() / activeDaysCount.toFloat()).roundToInt()
    val completedWorks = works.count { it.status == ReadingStatus.COMPLETED }
    val totalPages = windowSessions.sumOf { it.pagesOrPercentDelta.roundToInt().coerceAtLeast(0) }

    val last7 = (6 downTo 0).map { offset ->
        val date = today.minusDays(offset.toLong())
        DailyBucket(date = date, minutes = minutesByDate[date] ?: 0)
    }

    return ReadingMetricsSummary(
        currentStreakDays = streak,
        readTodayMinutes = readTodayMinutes,
        totalMinutes = totalMinutes,
        dailyAverageMinutes = dailyAverageMinutes,
        completedWorks = completedWorks,
        totalSessions = windowSessions.size,
        totalPagesDelta = totalPages,
        last7Days = last7,
        formatSplits = computeFormatSplits(windowSessions),
    )
}

internal fun computeHeatmapBuckets(
    sessions: List<ReadingSession>,
    windowDays: Int,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
): List<DailyBucket> {
    val minutesByDate = aggregateMinutesByDate(sessions, zone)
    return (windowDays - 1 downTo 0).map { daysAgo ->
        val date = today.minusDays(daysAgo.toLong())
        DailyBucket(date = date, minutes = minutesByDate[date] ?: 0)
    }
}

internal fun computeFormatSplits(sessions: List<ReadingSession>): List<FormatSplit> {
    val totalSeconds = sessions.sumOf { it.durationSeconds }.coerceAtLeast(1L)
    val baseTypes = listOf(
        MediaType.BOOK to "Books",
        MediaType.MANGA to "Manga",
        MediaType.WEBTOON to "Webtoons",
    )
    return baseTypes.map { (type, label) ->
        val matching = sessions.filter { matchesMediaBucket(it.mediaType, type) }
        val secs = matching.sumOf { it.durationSeconds }
        val fraction = if (sessions.isEmpty()) {
            0f
        } else {
            (secs.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
        }
        FormatSplit(
            mediaType = type,
            label = label,
            seconds = secs,
            sessionsCount = matching.size,
            fraction = fraction,
        )
    }
}

internal fun formatDurationMinutes(minutes: Int): String {
    if (minutes <= 0) return "0m"
    val hours = minutes / 60
    val rem = minutes % 60
    return when {
        hours <= 0 -> "${rem}m"
        rem == 0 -> "${hours}h"
        else -> "${hours}h ${rem}m"
    }
}

internal fun LocalDate.shortWeekdayLabel(): String =
    dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ROOT)

private fun aggregateMinutesByDate(
    sessions: List<ReadingSession>,
    zone: ZoneId,
): Map<LocalDate, Int> {
    val minutesByDate = mutableMapOf<LocalDate, Int>()
    sessions.forEach { session ->
        val day = Instant.ofEpochMilli(session.endedAt).atZone(zone).toLocalDate()
        val mins = ((session.durationSeconds + 30L) / 60L).toInt().coerceAtLeast(1)
        minutesByDate[day] = (minutesByDate[day] ?: 0) + mins
    }
    return minutesByDate
}

private fun computeCurrentStreakDays(
    minutesByDate: Map<LocalDate, Int>,
    today: LocalDate,
): Int {
    var streak = 0
    var cursor = if ((minutesByDate[today] ?: 0) > 0) today else today.minusDays(1)
    while ((minutesByDate[cursor] ?: 0) > 0) {
        streak++
        cursor = cursor.minusDays(1)
    }
    return streak
}

private fun matchesMediaBucket(sessionType: MediaType, bucketType: MediaType): Boolean =
    if (bucketType == MediaType.BOOK) {
        sessionType == MediaType.BOOK || sessionType == MediaType.AUDIOBOOK
    } else {
        sessionType == bucketType
    }
