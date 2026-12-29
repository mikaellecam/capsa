package app.capsa.feature.library.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.FileDownload
import app.capsa.core.model.WorkSource
import kotlinx.coroutines.flow.StateFlow

/** Keeps files of a Capsa Server on this device. The downloads are listed by the id of their source. */
class KeepOnDevice(
    val downloads: StateFlow<Map<String, FileDownload>>,
    val onKeep: (List<WorkSource>) -> Unit,
    val onStop: (List<WorkSource>) -> Unit,
    val onRemove: (List<WorkSource>) -> Unit,
)

internal enum class KeepAction(val label: String) {
    KEEP("Keep on this device"),
    KEEP_REST("Keep the rest"),
    RETRY("Try again"),
    STOP("Stop"),
    REMOVE("Remove"),
}

/** What to say about all the files of a title, and what can be done. */
internal fun keepSummary(files: List<WorkSource>, downloads: Map<String, FileDownload>): Pair<String, KeepAction> {
    val kept = files.count { it.localCachePath != null }
    val current = files.filter { it.localCachePath == null }.mapNotNull { downloads[it.id] }
    val left = current.count { it.isActive }
    val percent = current.firstNotNullOfOrNull { (it as? FileDownload.Running)?.percent }?.let { " · $it%" }.orEmpty()
    val problem = current.firstNotNullOfOrNull { it as? FileDownload.Failed }
    return when {
        left == 1 -> "Downloading$percent" to KeepAction.STOP
        left > 1 -> "Downloading · $left files left$percent" to KeepAction.STOP
        problem != null -> problem.reason to KeepAction.RETRY
        kept == files.size -> "On this device" to KeepAction.REMOVE
        kept > 0 -> "$kept of ${files.size} files on this device" to KeepAction.KEEP_REST
        else -> "Streamed from your server" to KeepAction.KEEP
    }
}

/** For every file of the title at once. */
@Composable
internal fun KeepOnDeviceRow(
    files: List<WorkSource>,
    downloads: Map<String, FileDownload>,
    actions: KeepOnDevice,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val (text, action) = keepSummary(files, downloads)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = text,
            color = if (action == KeepAction.RETRY) colors.blocked else colors.muted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = {
                when (action) {
                    KeepAction.STOP -> actions.onStop(files)
                    KeepAction.REMOVE -> actions.onRemove(files)
                    else -> actions.onKeep(files)
                }
            },
        ) {
            Text(text = action.label, color = colors.accent)
        }
    }
}

/** For the file of one volume or chapter. */
@Composable
internal fun KeepFileButton(
    file: WorkSource,
    download: FileDownload?,
    actions: KeepOnDevice,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    var isMenuOpen by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        IconButton(
            onClick = {
                when {
                    file.localCachePath != null -> isMenuOpen = true
                    download?.isActive == true -> actions.onStop(listOf(file))
                    else -> actions.onKeep(listOf(file))
                }
            },
            modifier = Modifier.size(48.dp),
        ) {
            when {
                file.localCachePath != null ->
                    Icon(Icons.Rounded.DownloadDone, "On this device", Modifier.size(20.dp), colors.verified)
                download?.isActive == true -> DownloadIndicator((download as? FileDownload.Running)?.percent)
                download is FileDownload.Failed ->
                    Icon(Icons.Rounded.ErrorOutline, "Not downloaded. Try again", Modifier.size(20.dp), colors.blocked)
                else -> Icon(Icons.Rounded.Download, "Keep on this device", Modifier.size(20.dp), colors.muted)
            }
        }
        PopMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
            DropdownMenuItem(
                text = { Text(text = "Remove from this device", color = colors.onSurface) },
                onClick = {
                    isMenuOpen = false
                    actions.onRemove(listOf(file))
                },
            )
        }
    }
}

@Composable
private fun DownloadIndicator(percent: Int?) {
    val colors = LocalCapsaColors.current
    val modifier = Modifier.size(20.dp).semantics { contentDescription = "Stop downloading" }
    if (percent == null) {
        CircularProgressIndicator(modifier = modifier, color = colors.accent, strokeWidth = 2.dp)
    } else {
        CircularProgressIndicator(
            progress = { percent / 100f },
            modifier = modifier,
            color = colors.accent,
            strokeWidth = 2.dp,
        )
    }
}
