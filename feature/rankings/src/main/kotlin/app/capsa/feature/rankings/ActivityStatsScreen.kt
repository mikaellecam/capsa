package app.capsa.feature.rankings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.rankings.components.FormatBreakdownCard
import app.capsa.feature.rankings.components.KeyTotalsGrid
import app.capsa.feature.rankings.components.ReadingHeatmapCard
import app.capsa.feature.rankings.components.RecentSessionRowCard
import app.capsa.feature.rankings.components.RecentSessionsEmptyCard
import app.capsa.feature.rankings.components.StatsTopBar
import app.capsa.feature.rankings.components.TimeframeSwitcher
import app.capsa.feature.rankings.dialogs.DeleteSessionDialog

@Composable
fun ActivityStatsScreen(
    repository: CapsaRepository,
    onBack: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val viewModel: ActivityStatsViewModel = viewModel(
        factory = remember(repository) { ActivityStatsViewModel.factory(repository) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<SessionRowItem?>(null) }

    pendingDelete?.let { session ->
        DeleteSessionDialog(
            item = session,
            onConfirm = {
                viewModel.deleteSession(session.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        StatsTopBar(
            yearLabel = uiState.yearLabel,
            onBack = onBack,
        )

        HorizontalDivider(color = colors.border.copy(alpha = 0.7f), thickness = 1.dp)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "timeframe_switcher") {
                TimeframeSwitcher(
                    selectedTimeframe = uiState.selectedTimeframe,
                    onSelectTimeframe = viewModel::selectTimeframe,
                )
            }

            item(key = "heatmap_card") {
                ReadingHeatmapCard(
                    subtitle = uiState.heatmapSubtitle,
                    isDayHighlighted = uiState.hasSelectedHeatmapDay,
                    streakDays = uiState.metrics.currentStreakDays,
                    dailyMinutes = uiState.heatmapDailyMinutes,
                    onCellClick = viewModel::selectHeatmapCell,
                )
            }

            item(key = "totals_grid") {
                KeyTotalsGrid(
                    metrics = uiState.metrics,
                    timeframeLabel = uiState.selectedTimeframe.label,
                    currentlyReadingCount = uiState.currentlyReadingCount,
                )
            }

            item(key = "format_breakdown") {
                FormatBreakdownCard(splits = uiState.metrics.formatSplits)
            }

            item(key = "recent_sessions_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = uiState.sessionsTitle,
                        color = colors.onBackground,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${uiState.totalSessionCount} total",
                        color = colors.muted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            if (uiState.recentSessions.isEmpty()) {
                item(key = "sessions_empty") {
                    RecentSessionsEmptyCard(
                        text = if (uiState.hasSelectedHeatmapDay) {
                            "No reading on this day."
                        } else {
                            "Start reading any book, manga, or webtoon to log sessions."
                        },
                    )
                }
            } else {
                items(
                    items = uiState.recentSessions,
                    key = { it.id },
                ) { sessionItem ->
                    RecentSessionRowCard(item = sessionItem, onDelete = { pendingDelete = sessionItem })
                }
            }
        }
    }
}
