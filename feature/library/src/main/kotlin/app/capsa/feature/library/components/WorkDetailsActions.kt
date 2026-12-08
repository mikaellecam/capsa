package app.capsa.feature.library.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource

@Composable
internal fun WorkDetailsActionsSection(
    work: Work,
    primarySource: WorkSource?,
    hasStarted: Boolean,
    onPrimaryAction: () -> Unit,
    onToggleNextReads: () -> Unit,
    onOpenRating: () -> Unit,
    onImportFile: () -> Unit,
    onInspectSecurity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val isWishlisted = work.status == ReadingStatus.PLAN_TO_READ
    val securityStatus = primarySource?.securityStatus

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.accent)
                .clickable(onClick = onPrimaryAction)
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (hasStarted) "Continue Reading" else "Start Reading",
                color = colors.onAccent,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickActionTile(
                icon = if (isWishlisted) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkAdd,
                label = "Next Reads",
                highlighted = isWishlisted,
                onClick = onToggleNextReads,
                modifier = Modifier.weight(1f),
            )
            QuickActionTile(
                icon = if (work.personalRating != null) {
                    Icons.Rounded.Star
                } else {
                    Icons.Outlined.StarOutline
                },
                label = "Rate",
                highlighted = work.personalRating != null,
                onClick = onOpenRating,
                modifier = Modifier.weight(1f),
            )
            QuickActionTile(
                icon = Icons.Rounded.UploadFile,
                label = "Import File",
                highlighted = false,
                onClick = onImportFile,
                modifier = Modifier.weight(1f),
            )
            QuickActionTile(
                icon = securityActionIcon(securityStatus),
                label = "Security",
                highlighted = isSecurityChecked(securityStatus),
                onClick = onInspectSecurity,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun securityActionIcon(status: SecurityStatus?): ImageVector = when (status) {
    SecurityStatus.VERIFIED -> Icons.Rounded.VerifiedUser
    SecurityStatus.SANITIZED -> Icons.Rounded.GppMaybe
    SecurityStatus.REJECTED -> Icons.Rounded.GppBad
    else -> Icons.Rounded.Shield
}

private fun isSecurityChecked(status: SecurityStatus?): Boolean =
    status == SecurityStatus.VERIFIED || status == SecurityStatus.SANITIZED

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(12.dp)

    Column(
        modifier = modifier
            .clip(shape)
            .background(if (highlighted) colors.surfaceHighest else colors.surface)
            .border(
                width = 1.dp,
                color = if (highlighted) colors.borderStrong else colors.border,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) colors.accent else colors.onSurface,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            color = if (highlighted) colors.onSurface else colors.muted,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.SansSerif,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
