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
import app.capsa.feature.rankings.components.SanitizationAuditLogCard
import app.capsa.feature.rankings.components.SecurityFooterNoteCard
import app.capsa.feature.rankings.components.SecurityGateTopBar
import app.capsa.feature.rankings.components.buildShowcaseSecurityReports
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
    val showcase = remember { buildShowcaseSecurityReports() }

    var liveReport by remember { mutableStateOf<SecurityReport?>(null) }
    var hiddenShowcaseKeys by remember { mutableStateOf(setOf<String>()) }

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
            liveReport = scanDocumentUri(context, uri, displayName, gate)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        SecurityGateTopBar(
            canRestoreExamples = hiddenShowcaseKeys.isNotEmpty(),
            onBack = onBack,
            onRestoreExamples = { hiddenShowcaseKeys = emptySet() },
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
                    onScanLocalFile = { filePickerLauncher.launch(arrayOf("*/*")) },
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

            item(key = "states_header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Gate Verification States",
                        color = colors.onBackground,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Every file is inspected in milliseconds before reaching your library.",
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if ("checking" !in hiddenShowcaseKeys) {
                item(key = "state_checking") {
                    SecurityGateBannerCard(
                        report = showcase.checking,
                        onDismiss = { hiddenShowcaseKeys = hiddenShowcaseKeys + "checking" },
                    )
                }
            }

            if ("verified" !in hiddenShowcaseKeys) {
                item(key = "state_verified") {
                    SecurityGateBannerCard(
                        report = showcase.verified,
                        onDismiss = { hiddenShowcaseKeys = hiddenShowcaseKeys + "verified" },
                    )
                }
            }

            if ("sanitized" !in hiddenShowcaseKeys) {
                item(key = "state_sanitized") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecurityGateBannerCard(
                            report = showcase.sanitized,
                            onDismiss = { hiddenShowcaseKeys = hiddenShowcaseKeys + "sanitized" },
                        )
                        SanitizationAuditLogCard()
                    }
                }
            }

            if ("rejected" !in hiddenShowcaseKeys) {
                item(key = "state_rejected") {
                    SecurityGateBannerCard(
                        report = showcase.rejected,
                        onDismiss = { hiddenShowcaseKeys = hiddenShowcaseKeys + "rejected" },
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
