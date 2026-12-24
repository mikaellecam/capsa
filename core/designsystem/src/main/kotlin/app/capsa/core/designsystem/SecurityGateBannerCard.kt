package app.capsa.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.model.FindingSeverity
import app.capsa.core.model.SecurityFinding
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus
import kotlinx.coroutines.delay

private const val AUTO_DISMISS_MS = 5_000L

private data class SecurityStatusVisual(
    val color: Color,
    val label: String,
    val icon: ImageVector?,
)

private fun resolveStatusVisual(
    status: SecurityStatus,
    colors: CapsaExtendedColors,
): SecurityStatusVisual = when (status) {
    SecurityStatus.CHECKING -> SecurityStatusVisual(colors.accent, "SCANNING", null)
    SecurityStatus.VERIFIED -> SecurityStatusVisual(colors.verified, "VERIFIED", Icons.Rounded.VerifiedUser)
    SecurityStatus.SANITIZED -> SecurityStatusVisual(colors.sanitized, "SANITIZED", Icons.Rounded.GppMaybe)
    SecurityStatus.REJECTED -> SecurityStatusVisual(colors.blocked, "QUARANTINED", Icons.Rounded.GppBad)
    SecurityStatus.UNVERIFIED -> SecurityStatusVisual(colors.muted, "UNVERIFIED", Icons.Rounded.Shield)
}

private fun resolveOpenWorkAction(status: SecurityStatus, onOpenWork: (() -> Unit)?): (() -> Unit)? {
    val canOpenStatus = status == SecurityStatus.VERIFIED || status == SecurityStatus.SANITIZED
    return if (canOpenStatus) onOpenWork else null
}

private fun buildReportMetaText(report: SecurityReport): String = buildString {
    report.detectedFormat?.let { append(it.name) }
    if (report.durationMs > 0L) {
        if (isNotEmpty()) append(" · ")
        append("${report.durationMs}ms")
    }
}

/**
 * Result of a security check. With [autoDismiss], for banners floating over other content, a clean result closes by
 * itself unless its technical log is open. Anything sanitized or blocked stays until the reader closes it.
 */
@Composable
fun SecurityGateBannerCard(
    report: SecurityReport,
    onDismiss: () -> Unit,
    onOpenWork: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    autoDismiss: Boolean = false,
) {
    val colors = LocalCapsaColors.current
    val cardShape = RoundedCornerShape(16.dp)
    var findingsExpanded by remember(report.timestampMs, report.fileName) {
        mutableStateOf(report.status == SecurityStatus.REJECTED && report.findings.isNotEmpty())
    }

    if (autoDismiss && report.status == SecurityStatus.VERIFIED && !findingsExpanded) {
        val currentOnDismiss by rememberUpdatedState(onDismiss)
        val accessibilityManager = LocalAccessibilityManager.current
        LaunchedEffect(report) {
            delay(
                accessibilityManager?.calculateRecommendedTimeoutMillis(
                    originalTimeoutMillis = AUTO_DISMISS_MS,
                    containsIcons = true,
                    containsText = true,
                    containsControls = true,
                ) ?: AUTO_DISMISS_MS,
            )
            currentOnDismiss()
        }
    }

    val statusVisual = resolveStatusVisual(report.status, colors)
    val openWorkAction = resolveOpenWorkAction(report.status, onOpenWork)
    val hasFindings = report.findings.isNotEmpty()
    val borderAlpha = if (report.status == SecurityStatus.CHECKING) 0.25f else 0.42f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surface)
            .border(1.dp, statusVisual.color.copy(alpha = borderAlpha), cardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SecurityBannerHeader(report = report, statusVisual = statusVisual, onDismiss = onDismiss)

        if (openWorkAction != null || hasFindings) {
            SecurityBannerActions(
                findingsCount = report.findings.size,
                findingsExpanded = findingsExpanded,
                onToggleFindings = { findingsExpanded = !findingsExpanded },
                openWorkAction = openWorkAction,
            )
        }

        AnimatedVisibility(
            visible = findingsExpanded && hasFindings,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            SecurityFindingsPanel(findings = report.findings)
        }
    }
}

@Composable
private fun SecurityBannerHeader(
    report: SecurityReport,
    statusVisual: SecurityStatusVisual,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val metaText = buildReportMetaText(report)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SecurityStatusIconBox(statusVisual = statusVisual)

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(statusVisual.color.copy(alpha = 0.15f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = statusVisual.label,
                        color = statusVisual.color,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                }
                if (metaText.isNotEmpty()) {
                    Text(
                        text = metaText,
                        color = colors.muted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = report.headline,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = report.summary, color = colors.muted, style = MaterialTheme.typography.bodySmall)
            if (report.fileName.isNotBlank()) {
                Text(
                    text = report.fileName,
                    color = colors.muted.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Dismiss security report",
                tint = colors.muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SecurityStatusIconBox(statusVisual: SecurityStatusVisual) {
    val iconShape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(iconShape)
            .background(statusVisual.color.copy(alpha = 0.14f))
            .border(0.75.dp, statusVisual.color.copy(alpha = 0.30f), iconShape),
        contentAlignment = Alignment.Center,
    ) {
        val icon = statusVisual.icon
        if (icon == null) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = statusVisual.color, strokeWidth = 2.dp)
        } else {
            Icon(
                imageVector = icon,
                contentDescription = statusVisual.label,
                tint = statusVisual.color,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun SecurityBannerActions(
    findingsCount: Int,
    findingsExpanded: Boolean,
    onToggleFindings: () -> Unit,
    openWorkAction: (() -> Unit)?,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (findingsCount > 0) {
            val prefix = if (findingsExpanded) "Hide technical log" else "Technical log"
            val toggleLabel = "$prefix ($findingsCount)"
            val toggleIcon = if (findingsExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceHigh)
                    .border(0.75.dp, colors.border, RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleFindings)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(text = toggleLabel, color = colors.onSurface, style = MaterialTheme.typography.labelSmall)
                Icon(
                    imageVector = toggleIcon,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            Spacer(modifier = Modifier.width(1.dp))
        }

        if (openWorkAction != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent)
                    .clickable(onClick = openWorkAction)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "Open", color = colors.onAccent, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun SecurityFindingsPanel(findings: List<SecurityFinding>) {
    val colors = LocalCapsaColors.current
    val panelShape = RoundedCornerShape(12.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(panelShape)
            .background(colors.surfaceLow)
            .border(0.75.dp, colors.border, panelShape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        findings.forEach { finding ->
            SecurityFindingRow(finding = finding)
        }
    }
}

@Composable
private fun SecurityFindingRow(finding: SecurityFinding) {
    val colors = LocalCapsaColors.current
    val severityColor = when (finding.severity) {
        FindingSeverity.INFO -> colors.muted
        FindingSeverity.SANITIZED -> colors.sanitized
        FindingSeverity.BLOCKED -> colors.blocked
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(severityColor))
            Text(
                text = finding.code,
                color = severityColor,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                ),
            )
            Text(
                text = finding.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = finding.detail,
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}
