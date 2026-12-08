package app.capsa.feature.library.dialogs

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.capsa.core.designsystem.CapsaFullCoverImage
import app.capsa.core.model.Work
import kotlinx.coroutines.launch
import kotlin.math.min

@Composable
internal fun CoverZoomOverlay(
    work: Work,
    sourceBoundsInContainer: Rect?,
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val openProgress = remember(work.id) { Animatable(0f) }
    val userScale = remember(work.id) { Animatable(1f) }
    val userOffsetX = remember(work.id) { Animatable(0f) }
    val userOffsetY = remember(work.id) { Animatable(0f) }
    var isClosing by remember(work.id) { mutableStateOf(false) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(work.id) {
        openProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    fun triggerClose() {
        if (isClosing) return
        isClosing = true
        scope.launch {
            launch { userScale.animateTo(1f, tween(CLOSE_DURATION_MS, easing = FastOutSlowInEasing)) }
            launch { userOffsetX.animateTo(0f, tween(CLOSE_DURATION_MS, easing = FastOutSlowInEasing)) }
            launch { userOffsetY.animateTo(0f, tween(CLOSE_DURATION_MS, easing = FastOutSlowInEasing)) }
            openProgress.animateTo(0f, tween(CLOSE_DURATION_MS, easing = FastOutSlowInEasing))
            onDismissed()
        }
    }

    BackHandler(enabled = !isClosing) {
        triggerClose()
    }

    val horizontalPadPx = with(density) { 20.dp.toPx() }
    val verticalPadPx = with(density) { 72.dp.toPx() }
    val targetRect = computeFittedCoverRect(
        viewportSize = viewportSize,
        horizontalPadPx = horizontalPadPx,
        verticalPadPx = verticalPadPx,
    )
    val startRect = sourceBoundsInContainer ?: Rect(
        left = targetRect.center.x - targetRect.width * 0.35f,
        top = targetRect.center.y - targetRect.height * 0.35f,
        right = targetRect.center.x + targetRect.width * 0.35f,
        bottom = targetRect.center.y + targetRect.height * 0.35f,
    )

    val p = openProgress.value
    val baseScaleX = if (targetRect.width > 1f) {
        lerp(startRect.width / targetRect.width, 1f, p)
    } else {
        1f
    }
    val baseScaleY = if (targetRect.height > 1f) {
        lerp(startRect.height / targetRect.height, 1f, p)
    } else {
        1f
    }
    val baseTranslationX = lerp(startRect.center.x - targetRect.center.x, 0f, p)
    val baseTranslationY = lerp(startRect.center.y - targetRect.center.y, 0f, p)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewportSize = it }
            .background(Color.Black.copy(alpha = (0.92f * p).coerceIn(0f, 0.92f)))
            .pointerInput(targetRect) {
                detectTapGestures(
                    onTap = { tapPos ->
                        val tappedInsideCover = targetRect.contains(tapPos)
                        if (!tappedInsideCover || userScale.value <= 1.02f) {
                            triggerClose()
                        } else {
                            scope.launch {
                                launch { userScale.animateTo(1f, spring(stiffness = Spring.StiffnessMedium)) }
                                launch { userOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
                                launch { userOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
                            }
                        }
                    },
                    onDoubleTap = {
                        if (isClosing) return@detectTapGestures
                        scope.launch {
                            if (userScale.value > 1.05f) {
                                launch { userScale.animateTo(1f, spring(stiffness = Spring.StiffnessMedium)) }
                                launch { userOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
                                launch { userOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium)) }
                            } else {
                                userScale.animateTo(DOUBLE_TAP_ZOOM, spring(stiffness = Spring.StiffnessMedium))
                            }
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (isClosing) return@detectTransformGestures
                    val nextScale = (userScale.value * zoom).coerceIn(1f, MAX_COVER_ZOOM)
                    val clamped = if (nextScale <= 1.01f) {
                        Offset.Zero
                    } else {
                        clampPanOffset(
                            candidate = Offset(userOffsetX.value + pan.x, userOffsetY.value + pan.y),
                            scale = nextScale,
                            viewportSize = viewportSize,
                        )
                    }
                    scope.launch {
                        userScale.snapTo(nextScale)
                        userOffsetX.snapTo(clamped.x)
                        userOffsetY.snapTo(clamped.y)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val coverWidthDp = with(density) { targetRect.width.toDp() }
        val coverHeightDp = with(density) { targetRect.height.toDp() }

        if (targetRect.width > 0f && targetRect.height > 0f) {
            CapsaFullCoverImage(
                title = work.title,
                author = work.authors.firstOrNull(),
                coverLocalPath = work.coverLocalPath,
                coverRemoteUrl = work.coverRemoteUrl,
                modifier = Modifier
                    .size(width = coverWidthDp, height = coverHeightDp)
                    .graphicsLayer {
                        scaleX = baseScaleX * userScale.value
                        scaleY = baseScaleY * userScale.value
                        translationX = baseTranslationX + userOffsetX.value
                        translationY = baseTranslationY + userOffsetY.value
                    }
                    .clip(RoundedCornerShape(14.dp)),
            )
        }

        IconButton(
            onClick = { triggerClose() },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
                .size(40.dp)
                .graphicsLayer {
                    val buttonAlpha = p.coerceIn(0f, 1f)
                    alpha = buttonAlpha
                    scaleX = lerp(0.8f, 1f, buttonAlpha)
                    scaleY = lerp(0.8f, 1f, buttonAlpha)
                }
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.6f))
                .border(0.75.dp, Color.White.copy(alpha = 0.25f), CircleShape),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close cover preview",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun computeFittedCoverRect(
    viewportSize: IntSize,
    horizontalPadPx: Float,
    verticalPadPx: Float,
): Rect {
    if (viewportSize.width <= 0 || viewportSize.height <= 0) return Rect.Zero
    val availW = (viewportSize.width - horizontalPadPx * 2f).coerceAtLeast(1f)
    val availH = (viewportSize.height - verticalPadPx * 2f).coerceAtLeast(1f)
    val coverAspect = 2f / 3f
    val fitW = min(availW, availH * coverAspect)
    val fitH = fitW / coverAspect
    val left = (viewportSize.width - fitW) / 2f
    val top = (viewportSize.height - fitH) / 2f
    return Rect(left = left, top = top, right = left + fitW, bottom = top + fitH)
}

private fun clampPanOffset(
    candidate: Offset,
    scale: Float,
    viewportSize: IntSize,
): Offset {
    val maxX = ((viewportSize.width * (scale - 1f)) / 2f).coerceAtLeast(0f)
    val maxY = ((viewportSize.height * (scale - 1f)) / 2f).coerceAtLeast(0f)
    return Offset(
        x = candidate.x.coerceIn(-maxX, maxX),
        y = candidate.y.coerceIn(-maxY, maxY),
    )
}

private const val CLOSE_DURATION_MS = 230
private const val DOUBLE_TAP_ZOOM = 2.2f
private const val MAX_COVER_ZOOM = 4f
