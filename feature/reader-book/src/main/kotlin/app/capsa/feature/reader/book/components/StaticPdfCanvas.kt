package app.capsa.feature.reader.book.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.reader.book.StaticPdfRenderer

@Composable
internal fun StaticPdfCanvas(
    renderer: StaticPdfRenderer,
    pageIndex: Int,
    canvasBg: Color,
    nightModeWarmth: Float = 0f,
    onToggleHud: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var renderedBitmap by remember(renderer, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var scale by remember(renderer, pageIndex) { mutableFloatStateOf(1f) }
    var offset by remember(renderer, pageIndex) { mutableStateOf(Offset.Zero) }
    var dragAccum by remember(renderer, pageIndex) { mutableFloatStateOf(0f) }

    val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
        scale = nextScale
        offset = clampPdfPanOffset(
            currentOffset = offset,
            panChange = panChange,
            nextScale = nextScale,
            containerSize = containerSize,
        )
    }

    LaunchedEffect(renderer, pageIndex, containerSize.width) {
        val targetWidth = containerSize.width.takeIf { it > 0 } ?: 1080
        renderedBitmap = renderer.renderPage(pageIndex, targetWidth)
    }

    Box(
        modifier = modifier
            .background(canvasBg)
            .onSizeChanged { containerSize = it }
            .transformable(state = transformableState)
            .pointerInput(renderer, pageIndex, scale) {
                if (scale <= 1.05f) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount },
                        onDragEnd = {
                            if (dragAccum < -80f) {
                                onNextPage()
                            } else if (dragAccum > 80f) {
                                onPrevPage()
                            }
                            dragAccum = 0f
                        },
                        onDragCancel = { dragAccum = 0f },
                    )
                }
            }
            .pointerInput(renderer, pageIndex, containerSize.width) {
                detectTapGestures(
                    onTap = { tapOffset ->
                        val width = containerSize.width.coerceAtLeast(1).toFloat()
                        val fraction = tapOffset.x / width
                        when {
                            fraction < 0.28f -> onPrevPage()
                            fraction > 0.72f -> onNextPage()
                            else -> onToggleHud()
                        }
                    },
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = renderedBitmap
        val nightFilter = remember(nightModeWarmth) { buildNightModeColorFilter(nightModeWarmth) }
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "PDF Page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                colorFilter = nightFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 72.dp)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
            )
        } else {
            CircularProgressIndicator(
                color = LocalCapsaColors.current.accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

private fun clampPdfPanOffset(
    currentOffset: Offset,
    panChange: Offset,
    nextScale: Float,
    containerSize: IntSize,
): Offset {
    if (nextScale <= 1.02f) return Offset.Zero
    val maxX = (containerSize.width * (nextScale - 1f)) / 2f
    val maxY = (containerSize.height * (nextScale - 1f)) / 2f
    return Offset(
        x = (currentOffset.x + panChange.x).coerceIn(-maxX, maxX),
        y = (currentOffset.y + panChange.y).coerceIn(-maxY, maxY),
    )
}
