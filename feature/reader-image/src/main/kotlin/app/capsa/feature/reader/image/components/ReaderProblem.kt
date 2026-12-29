package app.capsa.feature.reader.image.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors

/** Takes the place of a whole comic that the server could not give. */
@Composable
internal fun ReaderProblemNotice(
    message: String,
    onRetry: () -> Unit,
    onToggleHud: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .pointerInput(Unit) { detectTapGestures(onTap = { onToggleHud() }) }
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        ReaderPageProblem(message = message, onRetry = onRetry)
    }
}

/** Takes the place of a page that did not arrive. */
@Composable
internal fun ReaderPageProblem(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalCapsaColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = message,
            color = colors.muted,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onRetry) { Text(text = "Try again", color = colors.accent) }
    }
}
