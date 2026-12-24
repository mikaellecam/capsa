package app.capsa.feature.discover.opds

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.feature.discover.components.SourceTypeRow

/** Books the reader can download right away, or the offer to look for them. */
internal fun LazyListScope.libraryMatches(
    query: String,
    uiState: OpdsUiState,
    onSearch: () -> Unit,
    onDownload: (LibraryMatch) -> Unit,
    onDismissReport: () -> Unit,
) {
    val libraries = if (uiState.servers.size == 1) uiState.servers.first().name else "your libraries"
    val search = uiState.librarySearch?.takeIf { it.query == query.trim() }
    if (search == null) {
        item(key = "library_offer") {
            SourceTypeRow(
                icon = Icons.Rounded.Download,
                title = "Look for a free download",
                subtitle = "Search $libraries",
                onClick = onSearch,
            )
        }
        return
    }

    item(key = "library_header") {
        val colors = LocalCapsaColors.current
        val isDone = search.pending == 0
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = when {
                    search.matches.isNotEmpty() -> "AVAILABLE TO DOWNLOAD (${search.matches.size})"
                    !isDone -> "Searching $libraries…"
                    search.failed.isNotEmpty() -> "Couldn't search ${search.failed.joinToString()}"
                    else -> "Not available in $libraries"
                },
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium,
            )
            if (!isDone) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.accent,
                    trackColor = colors.surfaceHigh,
                )
            }
        }
    }
    // Below the header: the list keeps its first item in place, so anything added above it stays out of sight.
    uiState.report?.let { report ->
        item(key = "library_report") { SecurityGateBannerCard(report = report, onDismiss = onDismissReport) }
    }
    uiState.error?.let { error -> item(key = "library_error") { OpdsMessage(text = error) } }
    itemsIndexed(search.matches, key = { index, _ -> "library_$index" }) { _, match ->
        OpdsEntryRow(
            entry = match.entry,
            showCover = match.server.username == null,
            isDownloading = match.entry.bookUrl in uiState.downloading,
            isDownloaded = match.entry.bookUrl in uiState.downloaded,
            onOpen = {},
            onDownload = { onDownload(match) },
            libraryName = match.server.name,
        )
    }
}
