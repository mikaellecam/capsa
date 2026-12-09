package app.capsa.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Clean translucent press-fade indication replacing Android 12+'s noisy sparkle ripple.
 */
data class CapsaPressIndication(
    val tintColor: Color,
    val pressedAlpha: Float = 0.11f,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        SmoothPressIndicationNode(
            interactionSource = interactionSource,
            tintColor = tintColor,
            pressedAlpha = pressedAlpha,
        )
}

private class SmoothPressIndicationNode(
    private val interactionSource: InteractionSource,
    private val tintColor: Color,
    private val pressedAlpha: Float,
) : Modifier.Node(), DrawModifierNode {

    private val alphaAnim = Animatable(0f)
    private var alphaJob: Job? = null
    private var isPressed = false
    private var isHovered = false
    private var isFocused = false

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> isPressed = true
                    is PressInteraction.Release,
                    is PressInteraction.Cancel,
                    -> isPressed = false
                    is HoverInteraction.Enter -> isHovered = true
                    is HoverInteraction.Exit -> isHovered = false
                    is FocusInteraction.Focus -> isFocused = true
                    is FocusInteraction.Unfocus -> isFocused = false
                }
                animateToCurrentState()
            }
        }
    }

    private fun animateToCurrentState() {
        val target = when {
            isPressed -> pressedAlpha
            isHovered || isFocused -> pressedAlpha * 0.55f
            else -> 0f
        }
        val durationMs = if (target > alphaAnim.value) PRESS_IN_MS else PRESS_OUT_MS
        alphaJob?.cancel()
        alphaJob = coroutineScope.launch {
            alphaAnim.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = durationMs),
            ) {
                invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val currentAlpha = alphaAnim.value
        if (currentAlpha > 0.001f) {
            drawRect(color = tintColor.copy(alpha = currentAlpha))
        }
    }

    private companion object {
        const val PRESS_IN_MS = 85
        const val PRESS_OUT_MS = 160
    }
}
