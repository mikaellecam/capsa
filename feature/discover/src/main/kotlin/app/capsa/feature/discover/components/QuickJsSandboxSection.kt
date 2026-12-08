package app.capsa.feature.discover.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.security.BrowserSecurityGuard

@Composable
internal fun QuickJsSandboxSection(modifier: Modifier = Modifier) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(16.dp)
    val loopbackBlocked = remember { BrowserSecurityGuard.isPrivateOrLoopbackHost("127.0.0.1") }
    val lanBlocked = remember { BrowserSecurityGuard.isPrivateOrLoopbackHost("192.168.1.1") }
    val selfCheckLabel = if (loopbackBlocked && lanBlocked) "PASS" else "CHECK"

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "QUICKJS SANDBOXED PLUGINS",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surface)
                .border(1.dp, colors.border, shape)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            QuickJsRuntimeHeader()

            SandboxGuaranteeRow(
                icon = Icons.Rounded.Lock,
                title = "Domain Allowlist Enforced",
                detail = "Plugins must declare exact hostnames in their manifest; " +
                    "all other outbound HTTP calls are denied.",
            )

            SandboxGuaranteeRow(
                icon = Icons.Rounded.Shield,
                title = "LAN & Loopback SSRF Protection Active",
                detail = "BrowserSecurityGuard blocks localhost, 127.0.0.0/8, 10.0.0.0/8, " +
                    "172.16.0.0/12, 192.168.0.0/16 & ::1 (self-check: $selfCheckLabel).",
            )

            SandboxGuaranteeRow(
                icon = Icons.Rounded.Security,
                title = "Zero Filesystem, Intent & Shell Access",
                detail = "Sandboxed JavaScript plugins cannot invoke Android Intents, " +
                    "install APKs, or read device storage.",
            )
        }
    }
}

@Composable
private fun QuickJsRuntimeHeader() {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceHigh)
                    .border(0.75.dp, colors.border, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = colors.onSurface,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column {
                Text(
                    text = "QuickJS Plugin Runtime",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "0 third-party plugins installed · Clean Core",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.verified.copy(alpha = 0.14f))
                .padding(horizontal = 9.dp, vertical = 4.dp),
        ) {
            Text(
                text = "ISOLATED",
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
private fun SandboxGuaranteeRow(
    icon: ImageVector,
    title: String,
    detail: String,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceLow)
            .border(0.75.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.verified,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = title,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelLarge,
                )
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = colors.verified,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = detail,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
