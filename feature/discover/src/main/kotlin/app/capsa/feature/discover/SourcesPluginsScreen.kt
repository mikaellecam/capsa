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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.feature.discover.components.CleanCoreBannerCard
import app.capsa.feature.discover.components.QuickJsSandboxSection
import app.capsa.feature.discover.components.SafStorageSectionCard
import app.capsa.feature.discover.components.ServerConnectionCard
import app.capsa.feature.discover.dialogs.ServerConfigDialog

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

    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importSingleFile(context, uri)
        }
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.importSafFolder(context, treeUri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        SourcesPluginsTopHeader(onBack = onBack)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.75.dp)
                .background(colors.border),
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "clean_core_banner") {
                CleanCoreBannerCard()
            }

            uiState.activeSecurityReport?.let { report ->
                item(key = "saf_security_report") {
                    SecurityGateBannerCard(
                        report = report,
                        onDismiss = viewModel::dismissSecurityReport,
                    )
                }
            }

            item(key = "saf_section") {
                SafStorageSectionCard(
                    mountedFolderLabel = uiState.mountedFolderLabel,
                    libraryWorkCount = uiState.libraryWorkCount,
                    isImporting = uiState.isImporting,
                    onMountFolder = { folderLauncher.launch(null) },
                    onImportFile = {
                        singleFileLauncher.launch(
                            arrayOf(
                                "application/epub+zip",
                                "application/pdf",
                                "application/vnd.comicbook+zip",
                                "application/x-cbz",
                                "application/zip",
                            ),
                        )
                    },
                )
            }

            item(key = "opds_header") {
                OpdsSectionHeader(onAddOpds = viewModel::openAddCustomOpdsDialog)
            }

            items(uiState.serverConnections, key = { it.id }) { server ->
                ServerConnectionCard(
                    server = server,
                    onConfigure = { viewModel.openConfigureServerDialog(server) },
                )
            }

            item(key = "quickjs_section") {
                QuickJsSandboxSection()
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
private fun SourcesPluginsTopHeader(onBack: () -> Unit) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceHigh)
                    .border(0.75.dp, colors.border, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }

            Text(
                text = "Sources & Plugins",
                color = colors.onBackground,
                style = MaterialTheme.typography.headlineMedium,
            )
        }

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.verified.copy(alpha = 0.14f))
                .border(0.75.dp, colors.verified.copy(alpha = 0.35f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = "CLEAN CORE",
                color = colors.verified,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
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
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}
