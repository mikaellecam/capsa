package app.capsa.feature.reader.book.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.model.BookReaderTheme

@Composable
internal fun PageNavPill(
    label: String,
    icon: ImageVector,
    iconBeforeLabel: Boolean,
    enabled: Boolean,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (enabled) palette.onSurface else palette.muted.copy(alpha = 0.4f)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconBeforeLabel) {
            Icon(
                imageVector = icon,
                contentDescription = "Previous page",
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(text = label, color = contentColor, style = MaterialTheme.typography.labelSmall)
        if (!iconBeforeLabel) {
            Icon(
                imageVector = icon,
                contentDescription = "Next page",
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
internal fun FontSizeSegmentedControl(
    palette: ReaderChromePalette,
    onDecreaseFont: () -> Unit,
    onIncreaseFont: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 38.dp)
                .clickable(onClick = onDecreaseFont)
                .padding(horizontal = 11.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "A-", color = palette.onSurface, style = MaterialTheme.typography.labelLarge)
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(16.dp)
                .background(palette.border),
        )
        Box(
            modifier = Modifier
                .heightIn(min = 38.dp)
                .clickable(onClick = onIncreaseFont)
                .padding(horizontal = 11.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = "A+", color = palette.onSurface, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun HudIconLabelButton(
    label: String,
    contentDescription: String,
    icon: ImageVector,
    palette: ReaderChromePalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.onSurface,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            color = palette.muted,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
        )
    }
}

@Composable
internal fun ThemeSwatchRow(
    selectedTheme: BookReaderTheme,
    palette: ReaderChromePalette,
    onSelectTheme: (BookReaderTheme) -> Unit,
    modifier: Modifier = Modifier,
) {
    val swatches = listOf(
        BookReaderTheme.LIGHT to Color(0xFFFAFAFB),
        BookReaderTheme.SEPIA to Color(0xFFEBDCC0),
        BookReaderTheme.DARK to Color(0xFF1F1F24),
        BookReaderTheme.AMOLED to Color(0xFF000000),
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        swatches.forEach { (theme, fill) ->
            ThemeSwatchPill(
                theme = theme,
                fill = fill,
                selected = selectedTheme == theme,
                activeBorder = palette.accent,
                inactiveBorder = palette.border,
                onClick = { onSelectTheme(theme) },
            )
        }
    }
}

@Composable
private fun ThemeSwatchPill(
    theme: BookReaderTheme,
    fill: Color,
    selected: Boolean,
    activeBorder: Color,
    inactiveBorder: Color,
    onClick: () -> Unit,
) {
    val label = when (theme) {
        BookReaderTheme.LIGHT -> "L"
        BookReaderTheme.SEPIA -> "S"
        BookReaderTheme.DARK -> "D"
        BookReaderTheme.AMOLED -> "A"
    }
    val textColor = when (theme) {
        BookReaderTheme.LIGHT, BookReaderTheme.SEPIA -> Color(0xFF18181B)
        BookReaderTheme.DARK, BookReaderTheme.AMOLED -> Color(0xFFFAFAFA)
    }
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(fill)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) activeBorder else inactiveBorder,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
        )
    }
}
