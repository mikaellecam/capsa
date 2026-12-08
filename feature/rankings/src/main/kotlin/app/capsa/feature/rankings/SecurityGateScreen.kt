package app.capsa.feature.rankings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.core.model.FindingSeverity
import app.capsa.core.model.SecurityFinding
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import app.capsa.core.security.PreImportSecurityGate
import app.capsa.core.security.SecurityGateLimits
import app.capsa.feature.rankings.components.PipelineStatusCard
import app.capsa.feature.rankings.components.SecurityEmptyHistoryCard
import app.capsa.feature.rankings.components.SecurityFooterNoteCard
import app.capsa.feature.rankings.components.SecurityGateTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SecurityGateScreen(
    onBack: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val limits = remember { SecurityGateLimits() }
    val gate = remember(limits) { PreImportSecurityGate(limits) }

    var liveReport by remember { mutableStateOf<SecurityReport?>(null) }
    var scanHistory by remember { mutableStateOf<List<SecurityReport>>(emptyList()) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val displayName = queryFileName(context, uri) ?: "selected_file"
            liveReport = SecurityReport(
                fileName = displayName,
                detectedFormat = null,
                status = SecurityStatus.CHECKING,
                headline = "Scanning $displayName...",
                summary = "Running local magic-byte, archive safety, and content sanitization checks.",
            )
            val result = scanDocumentUri(context, uri, displayName, gate)
            liveReport = result
            scanHistory = listOf(result) + scanHistory.take(19)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        SecurityGateTopBar(
            canClearHistory = scanHistory.isNotEmpty(),
            onBack = onBack,
            onClearHistory = {
                liveReport = null
                scanHistory = emptyList()
            },
        )

        HorizontalDivider(color = colors.border.copy(alpha = 0.7f), thickness = 1.dp)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "pipeline_status") {
                PipelineStatusCard(
                    limits = limits,
                    onScanLocalFile = {
                        filePickerLauncher.launch(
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

            liveReport?.let { report ->
                item(key = "live_scan_result") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "LIVE SCAN RESULT",
                            color = colors.accent,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        SecurityGateBannerCard(
                            report = report,
                            onDismiss = { liveReport = null },
                        )
                    }
                }
            }

            item(key = "history_header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Recent Local Scans",
                        color = colors.onBackground,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Every imported or tested file is verified on-device before entering your library.",
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (scanHistory.isEmpty()) {
                item(key = "empty_history") {
                    SecurityEmptyHistoryCard()
                }
            } else {
                itemsIndexed(
                    items = scanHistory,
                    key = { idx, item -> "scan_${idx}_${item.fileName}_${item.status}" },
                ) { idx, report ->
                    SecurityGateBannerCard(
                        report = report,
                        onDismiss = {
                            scanHistory = scanHistory.filterIndexed { i, _ -> i != idx }
                        },
                    )
                }
            }

            item(key = "security_note") {
                SecurityFooterNoteCard()
            }
        }
    }
}

private suspend fun scanDocumentUri(
    context: Context,
    uri: Uri,
    displayName: String,
    gate: PreImportSecurityGate,
): SecurityReport = withContext(Dispatchers.IO) {
    val safeName = displayName
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
        .take(64)
        .ifBlank { "file" }
    val stamp = System.currentTimeMillis()
    val tempInput = File(context.cacheDir, "gate_probe_${stamp}_$safeName")
    val tempSanitized = File(context.cacheDir, "gate_clean_${stamp}_$safeName")
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            tempInput.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        gate.verifyAndSanitize(
            inputFile = tempInput,
            displayName = displayName,
            sanitizedOutputFile = tempSanitized,
        )
    } catch (err: Exception) {
        SecurityReport(
            fileName = displayName,
            detectedFormat = null,
            status = SecurityStatus.REJECTED,
            headline = "Scan error · File could not be read",
            summary = err.localizedMessage ?: "Unable to read selected document.",
            findings = listOf(
                SecurityFinding(
                    code = "IO_ERROR",
                    title = "Read failure",
                    detail = err.localizedMessage ?: "I/O exception",
                    severity = FindingSeverity.BLOCKED,
                ),
            ),
        )
    } finally {
        tempInput.delete()
        tempSanitized.delete()
    }
}

private fun queryFileName(context: Context, uri: Uri): String? {
    val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
    return runCatching {
        context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull() ?: uri.lastPathSegment
}
