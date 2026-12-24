package app.capsa.feature.discover.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.discover.WebChapterUiState

/** Offers to open the comic pages found on the web page in one of Capsa's readers. */
@Composable
internal fun WebChapterBar(
    state: WebChapterUiState,
    onRead: (isStrip: Boolean) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val pageCount = state.found?.images?.size ?: return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceHigh)
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (state.isLoading) "Loading ${state.loadedPages} of $pageCount" else "$pageCount pages found",
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (state.isLoading) {
                TextButton(onClick = onCancel) { Text("Cancel", color = colors.onSurface) }
            } else {
                TextButton(onClick = { onRead(true) }) { Text("Scroll", color = colors.onSurface) }
                Button(
                    onClick = { onRead(false) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                ) { Text("Read pages") }
            }
        }
        if (state.isLoading) {
            LinearProgressIndicator(
                progress = { state.loadedPages / pageCount.toFloat() },
                color = colors.accent,
                trackColor = colors.border,
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
            )
        }
        state.error?.let { Text(it, color = colors.blocked, style = MaterialTheme.typography.bodySmall) }
    }
}
