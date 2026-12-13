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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
