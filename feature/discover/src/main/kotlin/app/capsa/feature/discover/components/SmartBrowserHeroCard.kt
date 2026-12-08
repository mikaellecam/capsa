package app.capsa.feature.discover.components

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
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors

@Composable
internal fun SmartBrowserHeroCard(
    onOpen: () -> Unit,
    onOpenPreset: (String) -> Unit,
    showPresets: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val cardShape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surface)
            .border(1.dp, colors.borderStrong.copy(alpha = 0.7f), cardShape)
            .clickable(onClick = onOpen)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.verified.copy(alpha = 0.14f))
                    .border(0.75.dp, colors.verified.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "Hardened Browser Shield",
                    tint = colors.verified,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "Hardened Smart Browser",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Ad & tracker blocker active · Auto-imports EPUB & CBZ through Security Gate",
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent)
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Open",
                    color = colors.onAccent,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        if (showPresets) {
            BrowserPresetRow(onOpenPreset = onOpenPreset)
        }
    }
}

@Composable
private fun BrowserPresetRow(onOpenPreset: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BrowserPresetChip(
            label = "Standard Ebooks",
            onClick = { onOpenPreset("https://standardebooks.org/ebooks") },
            modifier = Modifier.weight(1f),
        )
        BrowserPresetChip(
            label = "Gutenberg",
            onClick = { onOpenPreset("https://www.gutenberg.org/ebooks/") },
            modifier = Modifier.weight(1f),
        )
        BrowserPresetChip(
            label = "Open Library",
            onClick = { onOpenPreset("https://openlibrary.org/") },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BrowserPresetChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceHigh)
            .border(0.75.dp, colors.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Language,
            contentDescription = null,
            tint = colors.muted,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = colors.onSurface,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.SansSerif),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
