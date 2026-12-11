package app.capsa.feature.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.capsa.core.designsystem.LocalCapsaColors

/**
 * Anchored dropdown menu that springs open from the corner nearest its anchor and shrinks
 * away on dismiss. Place it inside the same `Box` as the anchor, like `DropdownMenu`.
 */
@Composable
internal fun PopMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visibleState = remember { MutableTransitionState(false) }
    visibleState.targetState = expanded
    if (!visibleState.currentState && !visibleState.targetState) return

    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(16.dp)
    val origin = TransformOrigin(if (alignEnd) 1f else 0f, 0f)

    Popup(
        popupPositionProvider = remember(alignEnd) { BelowAnchorPositionProvider(alignEnd) },
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = visibleState,
            enter = scaleIn(
                initialScale = 0.4f,
                transformOrigin = origin,
                animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
            ) + fadeIn(tween(durationMillis = 110)),
            exit = scaleOut(
                targetScale = 0.8f,
                transformOrigin = origin,
                animationSpec = tween(durationMillis = 120),
            ) + fadeOut(tween(durationMillis = 100)),
        ) {
            Surface(
                modifier = modifier
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .width(IntrinsicSize.Max),
                shape = shape,
                color = colors.surface,
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier = Modifier
                        .border(0.75.dp, colors.border, shape)
                        .padding(vertical = 6.dp),
                    content = content,
                )
            }
        }
    }
}

private class BelowAnchorPositionProvider(
    private val alignEnd: Boolean,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val rawX = if (alignEnd) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val x = rawX.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val below = anchorBounds.bottom
        val y = if (below + popupContentSize.height <= windowSize.height) {
            below
        } else {
            (anchorBounds.top - popupContentSize.height).coerceAtLeast(0)
        }
        return IntOffset(x, y)
    }
}
