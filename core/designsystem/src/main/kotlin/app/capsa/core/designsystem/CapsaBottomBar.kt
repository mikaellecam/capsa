package app.capsa.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Floating glass navigation pill. [backdrop] is the page content recorded by [glassBackdropSource];
 * it is blurred and refracted on Android 12+, older versions get a near-opaque fill instead.
 */
@Composable
fun CapsaLiquidGlassBottomBar(
    selectedTab: CapsaTab,
    onSelectTab: (CapsaTab) -> Unit,
    backdrop: GraphicsLayer,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val shadowColor = Color.Black.copy(alpha = if (colors.isDark) 0.72f else 0.18f)

    // Finger position in tab units while dragging; held after release until the new tab is selected.
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(selectedTab) { dragPosition = null }

    // The two edges chase the same target at different speeds, so the pill stretches as it slides.
    val target = dragPosition ?: selectedTab.ordinal.toFloat()
    val leadingEdge = animateFloatAsState(target, spring(EDGE_DAMPING, LEADING_STIFFNESS), label = "leadingEdge")
    val trailingEdge = animateFloatAsState(target, spring(EDGE_DAMPING, TRAILING_STIFFNESS), label = "trailingEdge")

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = if (colors.isDark) 18.dp else 12.dp,
                    shape = CircleShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                )
                .clip(CircleShape),
        ) {
            GlassSurface(backdrop = backdrop, modifier = Modifier.matchParentSize())

            Box(
                modifier = Modifier
                    .padding(horizontal = 6.dp, vertical = 5.dp)
                    .tabDrag(
                        onDrag = { dragPosition = it },
                        onRelease = {
                            val tab = dragPosition?.let { CapsaTab.entries[it.roundToInt()] }
                            if (tab == null || tab == selectedTab) {
                                dragPosition = null
                            } else {
                                dragPosition = tab.ordinal.toFloat()
                                onSelectTab(tab)
                            }
                        },
                        onCancel = { dragPosition = null },
                    ),
            ) {
                TabRow(contentColor = colors.onSurface.copy(alpha = 0.82f), filledIcons = false) { tab ->
                    Modifier.selectable(
                        selected = tab == selectedTab,
                        onClick = { onSelectTab(tab) },
                        role = Role.Tab,
                        interactionSource = null,
                        indication = null,
                    )
                }
                // Same row in selected colors, revealed only through the sliding pill.
                TabRow(
                    contentColor = colors.onAccent,
                    filledIcons = true,
                    modifier = Modifier
                        .clearAndSetSemantics { }
                        .slidingPill(colors.accent, leadingEdge, trailingEdge),
                )
            }
        }
    }
}

/** Reports the finger as a fractional tab index, so the pill is centered under it. */
@Composable
private fun Modifier.tabDrag(
    onDrag: (Float) -> Unit,
    onRelease: () -> Unit,
    onCancel: () -> Unit,
): Modifier {
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val currentOnCancel by rememberUpdatedState(onCancel)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return pointerInput(isRtl) {
        detectHorizontalDragGestures(
            onDragEnd = { currentOnRelease() },
            onDragCancel = { currentOnCancel() },
        ) { change, _ ->
            change.consume()
            val x = if (isRtl) size.width - change.position.x else change.position.x
            val tabCount = CapsaTab.entries.size
            currentOnDrag((x / size.width * tabCount - 0.5f).coerceIn(0f, tabCount - 1f))
        }
    }
}

private fun Modifier.slidingPill(color: Color, edgeA: State<Float>, edgeB: State<Float>): Modifier {
    val path = Path()
    return drawWithContent {
        val slot = size.width / CapsaTab.entries.size
        val start = min(edgeA.value, edgeB.value) * slot
        val end = (max(edgeA.value, edgeB.value) + 1f) * slot
        val left = if (layoutDirection == LayoutDirection.Rtl) size.width - end else start
        path.rewind()
        path.addRoundRect(
            RoundRect(left, 0f, left + end - start, size.height, CornerRadius(size.height / 2f)),
        )
        clipPath(path) {
            drawRect(color)
            this@drawWithContent.drawContent()
        }
    }
}

@Composable
private fun TabRow(
    contentColor: Color,
    filledIcons: Boolean,
    modifier: Modifier = Modifier,
    itemModifier: (CapsaTab) -> Modifier = { Modifier },
) {
    Row(modifier = modifier) {
        CapsaTab.entries.forEach { tab ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(itemModifier(tab))
                    .heightIn(min = 50.dp)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = tab.icon(selected = filledIcons),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tab.label,
                    color = contentColor,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        letterSpacing = 0.2.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun CapsaTab.icon(selected: Boolean): ImageVector = when (this) {
    CapsaTab.LIBRARY -> if (selected) Icons.Rounded.AutoStories else Icons.Outlined.AutoStories
    CapsaTab.DISCOVER -> if (selected) Icons.Rounded.Explore else Icons.Outlined.Explore
    CapsaTab.RANKINGS -> if (selected) Icons.Rounded.Leaderboard else Icons.Outlined.Leaderboard
    CapsaTab.PROFILE -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
}

private const val EDGE_DAMPING = 1f
private const val LEADING_STIFFNESS = 700f
private const val TRAILING_STIFFNESS = 260f
