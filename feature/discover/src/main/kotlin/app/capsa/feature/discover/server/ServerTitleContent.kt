package app.capsa.feature.discover.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.partLabel
import app.capsa.source.server.ServerFile
import app.capsa.source.server.ServerPart
import app.capsa.source.server.ServerTitle
import app.capsa.source.server.ServerTitleDetails

@Composable
internal fun ServerTitleContent(
    title: ServerTitle,
    details: ServerTitleDetails?,
    problem: ServerProblem?,
    covers: ServerCovers,
    onRetry: () -> Unit,
    onConnectAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val files = remember(details) { details?.files.orEmpty().associateBy { it.id } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "about") { ServerTitleHeader(title, details, covers) }
        details?.description?.takeIf { it.isNotBlank() }?.let { description ->
            item(key = "description") {
                Text(text = description, color = colors.muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        when {
            problem != null -> item(key = "problem") { ServerProblemMessage(problem, onRetry, onConnectAgain) }
            details == null -> item(key = "loading") { ServerLoading() }
        }
        items(details?.parts.orEmpty(), key = { it.id }) { part ->
            ServerPartRow(part = part, file = files[part.fileId])
        }
    }
}

@Composable
private fun ServerTitleHeader(title: ServerTitle, details: ServerTitleDetails?, covers: ServerCovers) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // The same size as in the grid, so it is already there.
        ServerCover(title = title, covers = covers, width = GRID_COVER_WIDTH, modifier = Modifier.width(120.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(text = title.name, color = colors.onSurface, style = MaterialTheme.typography.titleMedium)
            listOf(
                title.authors.joinToString(", "),
                if (title.partCount > 1) "${title.partCount} parts" else "",
                details?.tags.orEmpty().take(MAX_TAGS).joinToString(" · "),
            ).filter { it.isNotBlank() }.forEach {
                Text(text = it, color = colors.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ServerPartRow(part: ServerPart, file: ServerFile?) {
    val colors = LocalCapsaColors.current
    val isMissing = file == null || file.isMissing
    Column {
        HorizontalDivider(thickness = 0.75.dp, color = colors.border.copy(alpha = 0.7f))
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = serverPartLabel(part, file),
                color = if (isMissing) colors.muted else colors.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            val pageCount = part.pageCount ?: file?.pageCount
            val note = when {
                isMissing -> "Not on the server now"
                pageCount != null -> if (pageCount == 1) "1 page" else "$pageCount pages"
                else -> file?.format
            }
            if (note != null) {
                Text(text = note, color = colors.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** "Vol. 3 · Dawn", or the file's name for a part without numbers or a name. */
internal fun serverPartLabel(part: ServerPart, file: ServerFile?): String =
    listOf(partLabel(part.volume, part.number), part.name.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
        .ifEmpty { file?.name?.substringBeforeLast('.') ?: "Untitled" }

private const val MAX_TAGS = 5
