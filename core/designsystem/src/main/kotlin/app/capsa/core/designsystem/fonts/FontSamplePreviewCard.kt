package app.capsa.core.designsystem.fonts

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors

@Composable
internal fun FontSamplePreviewCard(
    fontName: String,
    fontFamily: FontFamily?,
    mode: FontPickerMode,
    isInstalledOrSystem: Boolean,
    isActive: Boolean,
    isDownloading: Boolean,
    onDownloadAndApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(14.dp)
    val effectiveFamily = fontFamily ?: FontFamily.SansSerif

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceLow)
            .border(1.dp, colors.borderStrong, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isInstalledOrSystem) "PREVIEW · READY" else "LIVE PREVIEW · NOT DOWNLOADED",
                    color = colors.muted,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                )
                Text(
                    text = fontName,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = effectiveFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            PreviewCardActionPill(
                isInstalledOrSystem = isInstalledOrSystem,
                isActive = isActive,
                isDownloading = isDownloading,
                onDownloadAndApply = onDownloadAndApply,
            )
        }

        if (mode == FontPickerMode.BOOK_READER) {
            BookPageMiniSample(fontFamily = effectiveFamily)
        } else {
            AppUiMiniSample(fontFamily = effectiveFamily)
        }
    }
}

@Composable
private fun PreviewCardActionPill(
    isInstalledOrSystem: Boolean,
    isActive: Boolean,
    isDownloading: Boolean,
    onDownloadAndApply: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    when {
        isDownloading -> CircularProgressIndicator(
            color = colors.accent,
            strokeWidth = 2.dp,
            modifier = Modifier.size(18.dp),
        )
        isActive -> Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.accent.copy(alpha = 0.16f))
                .border(0.75.dp, colors.accent.copy(alpha = 0.45f), CircleShape)
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "Active",
                color = colors.accent,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        !isInstalledOrSystem -> Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.accent)
                .clickable(onClick = onDownloadAndApply)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                tint = colors.onAccent,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = "Download & Use",
                color = colors.onAccent,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun BookPageMiniSample(
    fontFamily: FontFamily,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface)
            .border(0.75.dp, colors.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = "CHAPTER IV · THE GALLERY",
            color = colors.muted,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = fontFamily,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
            ),
            maxLines = 1,
        )
        Text(
            text = "The wind carried the scent of rain across the courtyard, stirring the " +
                "lanterns along the stone wall as night settled over the valley.",
            color = colors.onSurface,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = fontFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AppUiMiniSample(
    fontFamily: FontFamily,
) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface)
            .border(0.75.dp, colors.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Continue Reading",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "64%",
                    color = colors.onAccent,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = fontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
        Text(
            text = "Hold and drag any book or collection to organize your shelf.",
            color = colors.muted,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = fontFamily,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
