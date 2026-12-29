package app.capsa.feature.reader.image.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.Chapter
import app.capsa.core.model.savedFilePosition

/** Offers to go on from where another device stopped. */
@Composable
internal fun PlaceElsewhereNotice(
    place: Chapter,
    onGo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .padding(24.dp)
            .widthIn(max = 360.dp)
            .clip(shape)
            .background(colors.surface)
            .border(0.75.dp, colors.border, shape)
            .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
    ) {
        Text(
            text = "Read on another device",
            color = colors.onSurface,
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = placeLabel(place),
            color = colors.muted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 4.dp, end = 12.dp),
        )
        Row(modifier = Modifier.align(Alignment.End)) {
            TextButton(onClick = onDismiss) { Text(text = "Stay here", color = colors.muted) }
            TextButton(onClick = onGo) { Text(text = "Go there", color = colors.accent) }
        }
    }
}

/** "Vol. 2, page 8", counted from the start of the volume. */
internal fun placeLabel(place: Chapter): String {
    val page = place.savedFilePosition()?.let { it.page - place.firstPage + 1 } ?: place.currentPage
    return if (page >= 1) "${place.title}, page $page" else place.title
}
