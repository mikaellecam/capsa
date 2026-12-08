package app.capsa.feature.rankings.components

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.security.SecurityGateLimits

@Composable
internal fun SecurityGateTopBar(
    canRestoreExamples: Boolean,
    onBack: () -> Unit,
    onRestoreExamples: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onBackground,
                )
            }
            Text(
                text = "Security Gate",
                color = colors.onBackground,
                style = MaterialTheme.typography.headlineMedium,
            )
        }

        if (canRestoreExamples) {
            IconButton(onClick = onRestoreExamples) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Restore examples",
                    tint = colors.muted,
                )
            }
        }
    }
}

@Composable
internal fun PipelineStatusCard(
    limits: SecurityGateLimits,
    onScanLocalFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val sizeCapMb = limits.maxTotalUncompressedBytes / (1024L * 1024L)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.verified.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.verified.copy(alpha = 0.14f))
                    .border(
                        width = 0.75.dp,
                        color = colors.verified.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = colors.verified,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(colors.verified),
                    )
                    Text(
                        text = "Pre-Import Pipeline Active",
                        color = colors.onSurface,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Text(
                    text = "100% on-device · Zero cloud upload · Runs on every local & remote file",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GateLimitChip(
                label = "MAX ENTRIES",
                value = "${limits.maxArchiveEntries}",
                modifier = Modifier.weight(1f),
            )
            GateLimitChip(
                label = "SIZE CAP",
                value = "$sizeCapMb MB",
                modifier = Modifier.weight(1f),
            )
            GateLimitChip(
                label = "BOMB RATIO",
                value = "${limits.maxCompressionRatio.toInt()}:1",
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.accent)
                .clickable(onClick = onScanLocalFile)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.FileOpen,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "  Scan a Local File Now",
                color = colors.onAccent,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
internal fun SanitizationAuditLogCard(
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceLow)
            .border(1.dp, colors.sanitized.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.GppMaybe,
                contentDescription = null,
                tint = colors.sanitized,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "SANITIZATION AUDIT LOG · Dune_Frank_Herbert.epub",
                color = colors.sanitized,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                ),
            )
        }
        Text(
            text = """
                [00:01.004] MAGIC   PK\x03\x04 -> application/epub+zip OK
                [00:01.011] STRIP   <script> in OEBPS/Text/chapter01.xhtml (removed)
                [00:01.018] BLOCK   https://analytics.example/p.gif (remote 1x1 pixel)
                [00:01.023] STRIP   <iframe> in OEBPS/Text/appendix.xhtml (removed)
                [00:01.028] OUTPUT  Re-packed sanitized EPUB · SHA-256 verified
            """.trimIndent(),
            color = colors.onSurface.copy(alpha = 0.88f),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp,
                lineHeight = 16.sp,
            ),
        )
    }
}

@Composable
internal fun SecurityFooterNoteCard(
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceLow)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = "EPUB WebViews run with JavaScript disabled, file/content URL access " +
                "blocked, and network loads intercepted locally.",
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun GateLimitChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceLow)
            .border(0.75.dp, colors.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            color = colors.muted,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
        )
        Text(
            text = value,
            color = colors.onSurface,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
        )
    }
}
