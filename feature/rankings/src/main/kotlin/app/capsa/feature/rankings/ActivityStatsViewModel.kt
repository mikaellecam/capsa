package app.capsa.feature.rankings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.ReadingSession
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.Work
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class SessionRowItem(
    val id: String,
    val workTitle: String,
    val subtitle: String,
    val durationLabel: String,
    val progressLabel: String?,
)

internal data class ActivityStatsUiState(
    val yearLabel: String = LocalDate.now().year.toString(),
    val selectedTimeframe: StatsTimeframe = StatsTimeframe.QUARTERLY,
    val heatmapSubtitle: String = "Last 91 days · tap any day to inspect",
    val hasSelectedHeatmapDay: Boolean = false,
    val heatmapDailyMinutes: List<Int> = emptyList(),
    val metrics: ReadingMetricsSummary = ReadingMetricsSummary(),
    val currentlyReadingCount: Int = 0,
    val sessionsTitle: String = "Recent Sessions",
    val totalSessionCount: Int = 0,
    val recentSessions: List<SessionRowItem> = emptyList(),
)

internal class ActivityStatsViewModel(
    private val repository: CapsaRepository,
) : ViewModel() {

    private val zone: ZoneId = ZoneId.systemDefault()
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
    private val sessionTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d · HH:mm", Locale.ENGLISH)

    private val selectedTimeframe = MutableStateFlow(StatsTimeframe.QUARTERLY)
    private val selectedHeatmapIndex = MutableStateFlow<Int?>(null)

    val uiState: StateFlow<ActivityStatsUiState> = combine(
        repository.observeReadingSessions(),
        repository.observeAllWorks(),
        repository.observeVolumeLabels(),
        selectedTimeframe,
        selectedHeatmapIndex,
    ) { sessions, works, volumeLabels, timeframe, heatmapIndex ->
        buildUiState(
            sessions = sessions,
            works = works,
            volumeLabels = volumeLabels,
            timeframe = timeframe,
            heatmapIndex = heatmapIndex,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ActivityStatsUiState(),
    )

    fun selectTimeframe(timeframe: StatsTimeframe) {
        selectedTimeframe.value = timeframe
        selectedHeatmapIndex.value = null
    }

    fun selectHeatmapCell(index: Int) {
        selectedHeatmapIndex.value = index
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch { repository.deleteSession(sessionId) }
    }

    private fun buildUiState(
        sessions: List<ReadingSession>,
        works: List<Work>,
        volumeLabels: Map<String, String>,
        timeframe: StatsTimeframe,
        heatmapIndex: Int?,
    ): ActivityStatsUiState {
        val today = LocalDate.now(zone)
        val worksById = works.associateBy { it.id }
        val metrics = computeReadingMetrics(
            sessions = sessions,
            works = works,
            windowDays = timeframe.days,
            zone = zone,
            today = today,
        )
        val heatmapBuckets = computeHeatmapBuckets(
            sessions = sessions,
            windowDays = timeframe.days,
            zone = zone,
            today = today,
        )
        val selectedBucket = heatmapIndex?.let { heatmapBuckets.getOrNull(it) }
        val heatmapSubtitle = if (selectedBucket != null) {
            val formattedDate = selectedBucket.date.format(dateFormatter)
            val formattedDuration = formatDurationMinutes(selectedBucket.minutes)
            "$formattedDate · $formattedDuration read"
        } else {
            "Last ${timeframe.days} days · tap any day to inspect"
        }

        val shownSessions = if (selectedBucket != null) {
            sessions.filter { Instant.ofEpochMilli(it.endedAt).atZone(zone).toLocalDate() == selectedBucket.date }
        } else {
            sessions
        }.sortedByDescending { it.endedAt }
        val sessionRows = shownSessions
            .take(if (selectedBucket != null) shownSessions.size else RECENT_SESSION_COUNT)
            .map { session -> mapSessionRow(session, worksById, volumeLabels) }

        return ActivityStatsUiState(
            yearLabel = "${today.year}",
            selectedTimeframe = timeframe,
            heatmapSubtitle = heatmapSubtitle,
            hasSelectedHeatmapDay = selectedBucket != null,
            heatmapDailyMinutes = heatmapBuckets.map { it.minutes },
            metrics = metrics,
            currentlyReadingCount = works.count { it.status == ReadingStatus.READING },
            sessionsTitle = selectedBucket?.let { "Sessions on ${it.date.format(dateFormatter)}" } ?: "Recent Sessions",
            totalSessionCount = shownSessions.size,
            recentSessions = sessionRows,
        )
    }

    private fun mapSessionRow(
        session: ReadingSession,
        worksById: Map<String, Work>,
        volumeLabels: Map<String, String>,
    ): SessionRowItem {
        val workTitle = worksById[session.workId]?.title ?: "Library Work"
        val volumeSuffix = volumeLabels[session.workId]?.let { " · $it" }.orEmpty()
        val dateLabel = Instant.ofEpochMilli(session.endedAt)
            .atZone(zone)
            .format(sessionTimeFormatter)
        val durationMins = ((session.durationSeconds + 30L) / 60L).toInt().coerceAtLeast(1)
        return SessionRowItem(
            id = session.id,
            workTitle = workTitle + volumeSuffix,
            subtitle = "$dateLabel · ${session.mediaType.name}",
            durationLabel = formatDurationMinutes(durationMins),
            progressLabel = sessionProgressLabel(session),
        )
    }

    companion object {
        private const val RECENT_SESSION_COUNT = 15

        fun factory(repository: CapsaRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ActivityStatsViewModel(repository) as T
            }
    }
}
