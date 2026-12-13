package app.capsa.feature.library.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.CapsaExtendedColors
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.WorkSource
import app.capsa.feature.library.displayLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkSynopsisAndTagsSection(
    description: String?,
    tags: List<String>,
    synopsisExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!description.isNullOrBlank()) {
            val canExpand = description.length > 140
            Text(
                text = "SYNOPSIS",
                color = colors.muted,
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = description,
                color = colors.onSurface.copy(alpha = 0.90f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (synopsisExpanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(enabled = canExpand, onClick = onToggleSynopsis),
            )
            if (canExpand) {
                Text(
                    text = if (synopsisExpanded) "Show less" else "Read more",
                    color = colors.accent,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable(onClick = onToggleSynopsis),
                )
            }
        }

        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tags.forEach { tag ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceHigh)
                            .border(0.75.dp, colors.border, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = tag,
                            color = colors.muted,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LinkedSourceSection(
    sources: List<WorkSource>,
    onImportFile: () -> Unit,
    onInspectSecurity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "LINKED SOURCE",
            color = colors.muted,
            style = MaterialTheme.typography.labelMedium,
        )

        if (sources.isEmpty()) {
            EmptyLinkedSourceCard(onImportFile = onImportFile)
        } else {
            LinkedSourceCard(
                primary = sources.first(),
                additionalCount = sources.size - 1,
                onInspectSecurity = onInspectSecurity,
            )
        }
    }
}

@Composable
private fun EmptyLinkedSourceCard(onImportFile: () -> Unit) {
    val colors = LocalCapsaColors.current
    val cardShape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surface)
            .border(1.dp, colors.border, cardShape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = "Wishlist only · No file linked",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "Import a local EPUB, CBZ, or PDF to verify and attach it here.",
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(onClick = onImportFile)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Import File",
                color = colors.onAccent,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun LinkedSourceCard(
    primary: WorkSource,
    additionalCount: Int,
    onInspectSecurity: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val cardShape = RoundedCornerShape(16.dp)
    val badge = resolveSecurityBadge(primary.securityStatus, colors)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surface)
            .border(1.dp, colors.border, cardShape)
            .clickable(onClick = onInspectSecurity)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceHigh)
                        .border(0.75.dp, colors.borderStrong, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = primary.format.name,
                        color = colors.onSurface,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }

                Text(
                    text = primary.sourceType.displayLabel(),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(badge.color.copy(alpha = 0.14f))
                    .border(0.75.dp, badge.color.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = badge.icon,
                    contentDescription = badge.label,
                    tint = badge.color,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = badge.label,
                    color = badge.color,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }

        Text(
            text = primary.displayName,
            color = colors.onSurface,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        val securitySummary = primary.securitySummary
        if (!securitySummary.isNullOrBlank()) {
            Text(
                text = securitySummary,
                color = colors.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (additionalCount > 0) {
            Text(
                text = "+$additionalCount additional linked source(s)",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

internal data class SecurityBadgeVisual(
    val color: Color,
    val label: String,
    val icon: ImageVector,
)

internal fun resolveSecurityBadge(
    status: SecurityStatus,
    colors: CapsaExtendedColors,
): SecurityBadgeVisual = when (status) {
    SecurityStatus.VERIFIED -> SecurityBadgeVisual(
        color = colors.verified,
        label = "Verified",
        icon = Icons.Rounded.VerifiedUser,
    )
    SecurityStatus.SANITIZED -> SecurityBadgeVisual(
        color = colors.sanitized,
        label = "Sanitized",
        icon = Icons.Rounded.GppMaybe,
    )
    SecurityStatus.REJECTED -> SecurityBadgeVisual(
        color = colors.blocked,
        label = "Quarantined",
        icon = Icons.Rounded.GppBad,
    )
    SecurityStatus.CHECKING -> SecurityBadgeVisual(
        color = colors.accent,
        label = "Checking",
        icon = Icons.Rounded.Shield,
    )
    SecurityStatus.UNVERIFIED -> SecurityBadgeVisual(
        color = colors.muted,
        label = "Unverified",
        icon = Icons.Rounded.Shield,
    )
}
