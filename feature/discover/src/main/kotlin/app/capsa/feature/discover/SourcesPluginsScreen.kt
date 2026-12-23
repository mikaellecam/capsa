package app.capsa.feature.discover

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.feature.discover.components.QuickJsSandboxSection
import app.capsa.feature.discover.components.SearchSitesContent
import app.capsa.feature.discover.components.ServerConnectionCard
import app.capsa.feature.discover.dialogs.ServerConfigDialog

private val ImportableMimeTypes = arrayOf(
    "application/epub+zip",
    "application/pdf",
    "application/vnd.comicbook+zip",
    "application/x-cbz",
    "application/zip",
)

private enum class SourceStep {
    PICKER,
    SERVERS,
    PLUGINS,
    SEARCH_SITES,
}

@Composable
fun SourcesPluginsScreen(
    repository: CapsaRepository,
    onBack: () -> Unit,
) {
    val viewModel: SourcesPluginsViewModel = viewModel(
        factory = SourcesPluginsViewModel.factory(repository),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalCapsaColors.current
    val context = LocalContext.current
    var step by rememberSaveable { mutableStateOf(SourceStep.PICKER) }

    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importSingleFile(context, uri)
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) viewModel.importSafFolder(context, treeUri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        SourcesPluginsTopHeader(
            title = when (step) {
                SourceStep.PICKER -> "Sources"
                SourceStep.SERVERS -> "Servers & OPDS"
                SourceStep.PLUGINS -> "JS Plugins"
                SourceStep.SEARCH_SITES -> "Search sites"
            },
            onBack = {
                if (step == SourceStep.PICKER) {
                    onBack()
                } else {
                    step = SourceStep.PICKER
                }
            },
        )

        HorizontalDivider(thickness = 0.75.dp, color = colors.border.copy(alpha = 0.7f))

        when (step) {
            SourceStep.PICKER -> SourceTypePickerContent(
                uiState = uiState,
                onDismissReport = viewModel::dismissSecurityReport,
                onImportFile = { singleFileLauncher.launch(ImportableMimeTypes) },
                onMountFolder = { folderLauncher.launch(null) },
                onOpenServers = { step = SourceStep.SERVERS },
                onOpenPlugins = { step = SourceStep.PLUGINS },
                onOpenSearchSites = { step = SourceStep.SEARCH_SITES },
            )
            SourceStep.SEARCH_SITES -> SearchSitesContent(
                sites = uiState.searchSites,
                onSetDefault = viewModel::setDefaultSearchSite,
                onAdd = viewModel::addSearchSite,
                onRemove = viewModel::removeSearchSite,
            )
            SourceStep.SERVERS -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "opds_header") {
                    OpdsSectionHeader(onAddOpds = viewModel::openAddCustomOpdsDialog)
                }
                items(uiState.serverConnections, key = { it.id }) { server ->
                    ServerConnectionCard(
                        server = server,
                        onConfigure = { viewModel.openConfigureServerDialog(server) },
                    )
                }
            }
            SourceStep.PLUGINS -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "quickjs_section") {
                    QuickJsSandboxSection()
                }
            }
        }
    }

    uiState.editingServer?.let { server ->
        ServerConfigDialog(
            server = server,
            serverUrlDraft = uiState.serverUrlDraft,
            serverTestStatus = uiState.serverTestStatus,
            isTestingServer = uiState.isTestingServer,
            onUrlDraftChange = viewModel::onServerUrlDraftChange,
            onSaveAndTest = viewModel::saveAndTestServer,
            onDismiss = viewModel::dismissServerDialog,
        )
    }
}

@Composable
private fun SourceTypePickerContent(
    uiState: SourcesPluginsUiState,
    onDismissReport: () -> Unit,
    onImportFile: () -> Unit,
    onMountFolder: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenPlugins: () -> Unit,
    onOpenSearchSites: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        uiState.activeSecurityReport?.let { report ->
            item(key = "saf_security_report") {
                SecurityGateBannerCard(
                    report = report,
                    onDismiss = onDismissReport,
                )
            }
        }

        item(key = "picker_prompt") {
            Text(
                text = "ADD A SOURCE",
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
            )
        }

        item(key = "type_file") {
            SourceTypeRow(
                icon = Icons.Rounded.UploadFile,
                title = "Local File",
                subtitle = "Import an EPUB, CBZ, or PDF via Security Gate",
                onClick = onImportFile,
            )
        }

        item(key = "type_folder") {
            SourceTypeRow(
                icon = Icons.Rounded.FolderOpen,
                title = "Local Folder",
                subtitle = uiState.mountedFolderLabel?.let { "Watching: $it" }
                    ?: "Watch a device folder for new books & comics",
                onClick = onMountFolder,
            )
        }

        item(key = "type_server") {
            SourceTypeRow(
                icon = Icons.Rounded.Dns,
                title = "Server or OPDS Feed",
                subtitle = "Connect Kavita, Komga, or a custom feed",
                onClick = onOpenServers,
            )
        }

        item(key = "search_sites") {
            SourceTypeRow(
                icon = Icons.Rounded.Language,
                title = "Search sites",
                subtitle = "Find in Browser opens ${uiState.searchSites.default.name}",
                onClick = onOpenSearchSites,
            )
        }

        item(key = "type_plugins") {
            SourceTypeRow(
                icon = Icons.Rounded.Extension,
                title = "JS Plugins",
                subtitle = "Sandboxed, allowlisted extensions",
                onClick = onOpenPlugins,
            )
        }
    }
}

@Composable
private fun SourceTypeRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(16.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.border, shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(21.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                text = subtitle,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SourcesPluginsTopHeader(
    title: String,
    onBack: () -> Unit,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .height(56.dp)
            .padding(start = 6.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = colors.onSurface,
            )
        }

        Text(
            text = title,
            color = colors.onBackground,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.4).sp,
            ),
        )
    }
}

@Composable
private fun OpdsSectionHeader(onAddOpds: () -> Unit) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "OPDS & SELF-HOSTED SERVERS",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
        )
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.border, CircleShape)
                .clickable(onClick = onAddOpds)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Add OPDS",
                color = colors.onSurface,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}
