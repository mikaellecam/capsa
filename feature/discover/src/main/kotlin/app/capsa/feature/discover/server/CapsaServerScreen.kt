package app.capsa.feature.discover.server

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.MediaType
import app.capsa.feature.discover.SourcesPluginsTopHeader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory

/** Connects to the reader's Capsa Server, then browses its titles. */
@Composable
fun CapsaServerScreen(
    repository: CapsaRepository,
    sync: ServerSync,
    onBack: () -> Unit,
    onRead: (workId: String, mediaType: MediaType, chapterIndex: Int) -> Unit,
) {
    val viewModel: CapsaServerViewModel = viewModel(factory = CapsaServerViewModel.factory(repository, sync))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val syncStatus by sync.status.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current
    val openTitle = uiState.openTitle
    var isDisconnecting by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(uiState.readerTarget) {
        val target = uiState.readerTarget ?: return@LaunchedEffect
        viewModel.onReaderOpened()
        onRead(target.workId, target.mediaType, target.chapterIndex)
    }

    BackHandler(enabled = openTitle != null) { viewModel.closeTitle() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        SourcesPluginsTopHeader(
            title = openTitle?.name ?: "Capsa Server",
            onBack = { if (openTitle != null) viewModel.closeTitle() else onBack() },
            actions = {
                if (uiState.server != null && openTitle == null) {
                    IconButton(onClick = { isDisconnecting = true }) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = "Disconnect", tint = colors.muted)
                    }
                }
            },
        )
        HorizontalDivider(thickness = 0.75.dp, color = colors.border.copy(alpha = 0.7f))

        val client = viewModel.client
        if (uiState.isReady && uiState.server == null) {
            ConnectServerForm(uiState = uiState, onConnect = viewModel::connect)
        } else if (client != null) {
            val context = LocalContext.current
            // Covers need this device's key, so the app's usual image loader can't fetch them.
            val covers = remember(client, context) {
                val loader = SingletonImageLoader.get(context).newBuilder()
                    .components { add(OkHttpNetworkFetcherFactory(callFactory = { client.httpClient })) }
                    .build()
                ServerCovers(client, loader)
            }
            // Kept while a title is open, but a new search starts at the top.
            val gridState = rememberLazyGridState()
            var shown by remember { mutableStateOf(uiState.query to uiState.kind) }
            LaunchedEffect(uiState.query, uiState.kind) {
                val wanted = uiState.query to uiState.kind
                if (shown != wanted) gridState.scrollToItem(0)
                shown = wanted
            }
            if (openTitle != null) {
                ServerTitleContent(
                    title = openTitle,
                    uiState = uiState,
                    covers = covers,
                    onRead = { part -> viewModel.read(part, context) },
                    onAddToLibrary = viewModel::addToLibrary,
                    onDismissReport = viewModel::dismissReport,
                    onRetry = { viewModel.open(openTitle) },
                    onConnectAgain = viewModel::connectAgain,
                )
            } else {
                ServerTitleGrid(
                    uiState = uiState,
                    syncStatus = syncStatus,
                    viewModel = viewModel,
                    covers = covers,
                    gridState = gridState,
                )
            }
        }
    }

    if (isDisconnecting) {
        DisconnectDialog(
            onConfirm = {
                isDisconnecting = false
                viewModel.disconnect()
            },
            onDismiss = { isDisconnecting = false },
        )
    }
}

@Composable
private fun DisconnectDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = LocalCapsaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.muted,
        title = { Text("Disconnect from your server?") },
        text = { Text("Your library stays on this device. Connecting again takes a new code from the server.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Disconnect") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
