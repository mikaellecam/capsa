package app.capsa.feature.rankings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.rankings.components.BackupOperationBanner
import app.capsa.feature.rankings.components.BackupTopBar
import app.capsa.feature.rankings.components.BulkImportersSectionCard
import app.capsa.feature.rankings.components.ExternalTrackersSectionCard
import app.capsa.feature.rankings.components.PortableBackupCard
import app.capsa.feature.rankings.components.SyncProvidersSectionCard
import app.capsa.feature.rankings.dialogs.ProviderConfigDialog

@Composable
fun DataTrackersBackupScreen(
    repository: CapsaRepository,
    onBack: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val context = LocalContext.current
    val viewModel: DataBackupViewModel = viewModel(
        factory = remember(repository) { DataBackupViewModel.factory(repository) },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingBulkImport by remember { mutableStateOf<BulkImportKind?>(null) }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportZip(context.contentResolver, uri)
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportJson(context.contentResolver, uri)
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.restoreBackup(context, uri)
    }

    val bulkImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val kind = pendingBulkImport
        pendingBulkImport = null
        if (uri != null && kind != null) {
            viewModel.runBulkImport(context.contentResolver, uri, kind)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        BackupTopBar(
            isBusy = uiState.isBusy,
            onBack = onBack,
        )

        HorizontalDivider(color = colors.border.copy(alpha = 0.7f), thickness = 1.dp)

        // The list keeps its position when an item is inserted above it, which would leave the result off-screen.
        val listState = rememberLazyListState()
        LaunchedEffect(uiState.bannerState) {
            if (uiState.bannerState != null) listState.animateScrollToItem(0)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            uiState.bannerState?.let { banner ->
                item(key = "operation_banner") {
                    BackupOperationBanner(state = banner)
                }
            }

            item(key = "portable_backup_card") {
                PortableBackupCard(
                    worksCount = uiState.worksCount,
                    collectionsCount = uiState.collectionsCount,
                    sessionsCount = uiState.sessionsCount,
                    isBusy = uiState.isBusy,
                    onExportZip = {
                        exportZipLauncher.launch("capsa-backup-${uiState.dateStamp}.capsa.zip")
                    },
                    onRestoreBackup = {
                        restoreLauncher.launch(arrayOf("application/json", "text/json", "application/zip"))
                    },
                    onExportJson = {
                        exportJsonLauncher.launch("capsa-backup-${uiState.dateStamp}.json")
                    },
                )
            }

            item(key = "sync_section") {
                SyncProvidersSectionCard(
                    configuredProviders = uiState.configuredProviders,
                    onSelectTarget = viewModel::openProviderConfig,
                )
            }

            item(key = "trackers_section") {
                ExternalTrackersSectionCard(
                    configuredProviders = uiState.configuredProviders,
                    onSelectTarget = viewModel::openProviderConfig,
                )
            }

            item(key = "importers_section") {
                BulkImportersSectionCard(
                    onSelectImportKind = { kind ->
                        pendingBulkImport = kind
                        bulkImportLauncher.launch(kind.mimeTypes)
                    },
                )
            }
        }
    }

    uiState.activeConfigTarget?.let { target ->
        val canDisconnect = uiState.configuredProviders.containsKey(target.id) &&
            target.id != "open_library"
        ProviderConfigDialog(
            target = target,
            initialValue = uiState.configuredProviders[target.id].orEmpty(),
            canDisconnect = canDisconnect,
            onDismiss = viewModel::dismissProviderConfig,
            onDisconnect = { viewModel.disconnectProvider(target.id) },
            onSave = { value -> viewModel.saveProviderConfig(target, value) },
        )
    }
}
