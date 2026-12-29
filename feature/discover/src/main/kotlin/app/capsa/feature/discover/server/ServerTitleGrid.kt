package app.capsa.feature.discover.server

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.CapsaFilterChipRow
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.MediaType
import app.capsa.feature.discover.opds.OpdsMessage
import app.capsa.feature.discover.opds.OpdsSearchField
import app.capsa.source.server.ServerTitle
import java.util.Date

private val KindLabels = mapOf(
    "All" to null,
    "Books" to MediaType.BOOK,
    "Manga" to MediaType.MANGA,
    "Webtoons" to MediaType.WEBTOON,
)

@Composable
internal fun ServerTitleGrid(
    uiState: CapsaServerUiState,
    syncStatus: SyncStatus,
    viewModel: CapsaServerViewModel,
    covers: ServerCovers,
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 104.dp),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OpdsSearchField(onSearch = viewModel::search, initialQuery = uiState.query)
                CapsaFilterChipRow(
                    options = KindLabels.keys.toList(),
                    selected = KindLabels.entries.first { it.value == uiState.kind }.key,
                    onSelect = { viewModel.selectKind(KindLabels[it]) },
                )
                syncStatus.text()?.let {
                    Text(
                        text = it,
                        color = LocalCapsaColors.current.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        items(uiState.titles, key = { it.id }) { title ->
            ServerTitleCell(title = title, covers = covers, onClick = { viewModel.open(title) })
        }
        item(key = "end", span = { GridItemSpan(maxLineSpan) }) {
            val problem = uiState.problem
            when {
                problem != null -> ServerProblemMessage(problem, viewModel::retry, viewModel::connectAgain)
                uiState.nextOffset != null -> {
                    // Reaching the end of the list loads what follows.
                    LaunchedEffect(uiState.nextOffset) { viewModel.loadMore() }
                    ServerLoading()
                }
                uiState.titles.isEmpty() -> OpdsMessage(
                    text = if (uiState.query.isEmpty()) "Nothing here yet." else "Nothing found.",
                )
            }
        }
    }
}

/** Nothing before the first sync. */
@Composable
private fun SyncStatus.text(): String? {
    val time = lastSuccessMs?.let { DateFormat.getTimeFormat(LocalContext.current).format(Date(it)) }
    return when {
        problem != null && time != null -> "Not synced since $time. $problem"
        problem != null -> "Not synced. $problem"
        else -> time?.let { "Synced at $it" }
    }
}

@Composable
private fun ServerTitleCell(title: ServerTitle, covers: ServerCovers, onClick: () -> Unit) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ServerCover(title = title, covers = covers, width = GRID_COVER_WIDTH, modifier = Modifier.fillMaxWidth())
        Text(
            text = title.name,
            color = colors.onSurface,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        val details = if (title.partCount > 1) "${title.partCount} parts" else title.authors.firstOrNull()
        if (details != null) {
            Text(
                text = details,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 4.dp),
            )
        }
    }
}

@Composable
internal fun ServerProblemMessage(problem: ServerProblem, onRetry: () -> Unit, onConnectAgain: () -> Unit) {
    OpdsMessage(
        text = problem.message,
        action = if (problem.isNotPaired) "Connect again" else "Try again",
        onAction = if (problem.isNotPaired) onConnectAgain else onRetry,
    )
}

@Composable
internal fun ServerLoading() {
    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = LocalCapsaColors.current.accent)
    }
}
