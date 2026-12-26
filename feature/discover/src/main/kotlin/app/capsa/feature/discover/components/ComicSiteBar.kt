package app.capsa.feature.discover.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.discover.ComicSiteStep
import app.capsa.feature.discover.ComicSiteUiState

/** Asks whether manga should be searched on the site the reader has just read a chapter on. */
@Composable
internal fun ComicSiteBar(
    state: ComicSiteUiState,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val (title, detail) = when (state.step) {
        ComicSiteStep.OFFER -> "Use ${state.host} for manga?" to "Read online will search it directly."
        ComicSiteStep.LEARNING -> "Search ${state.host} once" to "Look up any title there and Capsa learns how."
        ComicSiteStep.SAVED -> "Manga now opens on ${state.host}" to "Change it in Discover, under Manga sites."
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceHigh)
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = colors.onSurface, style = MaterialTheme.typography.titleSmall)
            Text(text = detail, color = colors.muted, style = MaterialTheme.typography.bodySmall)
        }
        when (state.step) {
            ComicSiteStep.OFFER -> {
                TextButton(onClick = onDecline) { Text("No", color = colors.onSurface) }
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                ) { Text("Use it") }
            }
            ComicSiteStep.LEARNING -> TextButton(onClick = onDismiss) { Text("Cancel", color = colors.onSurface) }
            ComicSiteStep.SAVED -> TextButton(onClick = onDismiss) { Text("OK", color = colors.onSurface) }
        }
    }
}
