package app.capsa.feature.discover.opds

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.feature.discover.SourcesPluginsTopHeader

/** Lists the user's catalogs, then browses, searches and downloads from the one they open. */
@Composable
fun OpdsScreen(
    repository: CapsaRepository,
    onBack: () -> Unit,
) {
    val viewModel: OpdsViewModel = viewModel(factory = OpdsViewModel.factory(repository))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current
    val server = uiState.server

    BackHandler(enabled = server != null) { viewModel.goBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding(),
    ) {
        SourcesPluginsTopHeader(
            title = when {
                server == null -> "Libraries and servers"
                uiState.feeds.size > 1 -> uiState.feed?.title?.ifBlank { null } ?: server.name
                else -> server.name
            },
            onBack = { if (!viewModel.goBack()) onBack() },
        )
        HorizontalDivider(thickness = 0.75.dp, color = colors.border.copy(alpha = 0.7f))

        if (server == null) {
            OpdsServerList(
                servers = uiState.servers,
                onOpen = viewModel::openServer,
                onAdd = viewModel::startAdding,
                onRemove = viewModel::removeServer,
            )
        } else {
            // A new list starts at its top, and an empty search box.
            key(uiState.feeds.size) {
                OpdsFeedContent(uiState = uiState, viewModel = viewModel)
            }
        }
    }

    if (uiState.isAdding) {
        AddServerDialog(
            isChecking = uiState.isCheckingServer,
            error = uiState.addError,
            onAdd = viewModel::addServer,
            onDismiss = viewModel::cancelAdding,
        )
    }
}

@Composable
private fun OpdsFeedContent(
    uiState: OpdsUiState,
    viewModel: OpdsViewModel,
) {
    val colors = LocalCapsaColors.current
    val context = LocalContext.current
    val feed = uiState.feed

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (uiState.canSearch) {
            item(key = "search") { OpdsSearchField(onSearch = viewModel::search) }
        }
        uiState.report?.let { report ->
            item(key = "report") { SecurityGateBannerCard(report = report, onDismiss = viewModel::dismissReport) }
        }
        uiState.error?.let { error ->
            item(key = "error") { OpdsMessage(text = error, action = "Try again", onAction = viewModel::retry) }
        }
        if (feed != null && feed.entries.isEmpty()) {
            item(key = "empty") { OpdsMessage(text = "Nothing here.") }
        }
        itemsIndexed(feed?.entries.orEmpty(), key = { index, _ -> index }) { _, entry ->
            OpdsEntryRow(
                entry = entry,
                // Covers behind a login can't be loaded by the image loader, which doesn't have it.
                showCover = uiState.server?.username == null,
                isDownloading = entry.bookUrl in uiState.downloading,
                isDownloaded = entry.bookUrl in uiState.downloaded,
                onOpen = { entry.feedUrl?.let(viewModel::openFeed) },
                onDownload = { uiState.server?.let { viewModel.download(context, it, entry) } },
            )
        }
        if (uiState.isLoading) {
            item(key = "loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accent)
                }
            }
        } else if (feed?.nextUrl != null) {
            item(key = "more") {
                TextButton(onClick = viewModel::loadMore, modifier = Modifier.fillMaxWidth()) {
                    Text(text = "Load more", color = colors.accent)
                }
            }
        }
    }
}

@Composable
internal fun OpdsMessage(
    text: String,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = text, color = colors.muted, style = MaterialTheme.typography.bodyMedium)
        if (action != null) {
            TextButton(onClick = onAction) { Text(text = action, color = colors.accent) }
        }
    }
}
