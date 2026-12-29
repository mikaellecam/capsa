package app.capsa.feature.discover.server

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.core.model.partLabel
import app.capsa.source.server.ServerFile
import app.capsa.source.server.ServerPart
import app.capsa.source.server.ServerTitle
import app.capsa.source.server.ServerTitleDetails

@Composable
internal fun ServerTitleContent(
    title: ServerTitle,
    uiState: CapsaServerUiState,
    covers: ServerCovers,
    /** Gets null to go on where the title was left. */
    onRead: (ServerPart?) -> Unit,
    onAddToLibrary: () -> Unit,
    onDismissReport: () -> Unit,
    onRetry: () -> Unit,
    onConnectAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val details = uiState.details
    val problem = uiState.detailsProblem
    val files = remember(details) { details?.files.orEmpty().associateBy { it.id } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "about") { ServerTitleHeader(title, details, covers) }
        if (details?.parts.orEmpty().any { files[it.fileId]?.isMissing == false }) {
            item(key = "read") {
                Button(
                    onClick = { onRead(null) },
                    enabled = uiState.downloadingPartId == null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (uiState.downloadingPartId == null) "Read" else "Downloading…")
                }
            }
        }
        // Books are downloaded into the library when they are opened.
        if (files.values.any { it.isComic } && uiState.isInLibrary != null) {
            item(key = "library") {
                AddToLibraryRow(uiState.isInLibrary, uiState.isAdding, onAddToLibrary)
            }
        }
        uiState.openMessage?.let { message ->
            item(key = "message") {
                Text(text = message, color = colors.blocked, style = MaterialTheme.typography.bodyMedium)
            }
        }
        uiState.report?.let { report ->
            item(key = "report") { SecurityGateBannerCard(report = report, onDismiss = onDismissReport) }
        }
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
            ServerPartRow(
                part = part,
                file = files[part.fileId],
                isDownloading = part.id == uiState.downloadingPartId,
                onClick = { onRead(part) },
            )
        }
    }
}

@Composable
private fun AddToLibraryRow(isInLibrary: Boolean, isAdding: Boolean, onAdd: () -> Unit) {
    val colors = LocalCapsaColors.current
    if (isInLibrary) {
        Text(
            text = "In your library. Your place is kept on every device.",
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
        )
    } else {
        OutlinedButton(onClick = onAdd, enabled = !isAdding, modifier = Modifier.fillMaxWidth()) {
            Text(text = if (isAdding) "Adding…" else "Add to library", color = colors.onSurface)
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
private fun ServerPartRow(part: ServerPart, file: ServerFile?, isDownloading: Boolean, onClick: () -> Unit) {
    val colors = LocalCapsaColors.current
    val isMissing = file == null || file.isMissing
    Column {
        HorizontalDivider(thickness = 0.75.dp, color = colors.border.copy(alpha = 0.7f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !isMissing && !isDownloading, role = Role.Button, onClick = onClick)
                .heightIn(min = 48.dp),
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
                isDownloading -> "Downloading…"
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
