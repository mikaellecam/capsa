package app.capsa.feature.discover.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.feature.discover.SourcesPluginsViewModel

private val ImportableMimeTypes = arrayOf(
    "application/epub+zip",
    "application/pdf",
    "application/vnd.comicbook+zip",
    "application/x-cbz",
    "application/zip",
)

/** The ways to bring books in. The caller's column lays the rows out. */
@Composable
internal fun SourceConnections(
    viewModel: SourcesPluginsViewModel,
    onOpenSearchSites: () -> Unit,
    onOpenServers: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importSingleFile(context, uri)
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) viewModel.importSafFolder(context, treeUri)
    }

    uiState.activeSecurityReport?.let { report ->
        SecurityGateBannerCard(report = report, onDismiss = viewModel::dismissSecurityReport)
    }
    Text(
        text = "ADD BOOKS FROM",
        color = LocalCapsaColors.current.muted,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
    )
    SourceTypeRow(
        icon = Icons.Rounded.UploadFile,
        title = "A file",
        subtitle = "EPUB, PDF or CBZ",
        onClick = { fileLauncher.launch(ImportableMimeTypes) },
    )
    SourceTypeRow(
        icon = Icons.Rounded.FolderOpen,
        title = "A folder",
        subtitle = uiState.mountedFolderLabel?.let { "Imported: $it" } ?: "Import every book inside it",
        onClick = { folderLauncher.launch(null) },
    )
    SourceTypeRow(
        icon = Icons.Rounded.Language,
        title = "Search sites",
        subtitle = "Find in Browser opens ${uiState.searchSites.default.name}",
        onClick = onOpenSearchSites,
    )
    SourceTypeRow(
        icon = Icons.Rounded.Dns,
        title = "Libraries and servers",
        subtitle = "Project Gutenberg, or your own Calibre, Kavita or Komga",
        onClick = onOpenServers,
    )
}

/** A row without [onClick] is a source type that is planned but not built yet. */
@Composable
internal fun SourceTypeRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)?,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(16.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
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

        if (onClick != null) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Text(
                text = "Coming soon",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
