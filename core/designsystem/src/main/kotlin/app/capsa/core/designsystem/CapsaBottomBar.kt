package app.capsa.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CapsaLiquidGlassBottomBar(
    selectedTab: CapsaTab,
    onSelectTab: (CapsaTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val pillShape = RoundedCornerShape(999.dp)
    val glassFillBrush = buildGlassFillBrush(colors)
    val specularRimBrush = buildSpecularRimBrush(colors)
    val shadowColor = if (colors.isDark) {
        Color.Black.copy(alpha = 0.72f)
    } else {
        Color.Black.copy(alpha = 0.18f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = if (colors.isDark) 18.dp else 12.dp,
                    shape = pillShape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
                )
                .clip(pillShape)
                .background(brush = glassFillBrush)
                .background(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = if (colors.isDark) 0.08f else 0.35f),
                        0.38f to Color.Transparent,
                        1.0f to Color.Transparent,
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = specularRimBrush,
                    shape = pillShape,
                )
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CapsaTab.entries.forEach { tab ->
                CapsaBottomBarTabItem(
                    tab = tab,
                    isSelected = tab == selectedTab,
                    pillShape = pillShape,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CapsaBottomBarTabItem(
    tab: CapsaTab,
    isSelected: Boolean,
    pillShape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val pillFill by animateColorAsState(
        targetValue = if (isSelected) colors.accent else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "tabPillFill",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) colors.onAccent else colors.muted,
        animationSpec = tween(durationMillis = 180),
        label = "tabContentColor",
    )
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(pillShape)
            .background(pillFill)
            .selectable(
                selected = isSelected,
                onClick = onClick,
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = null,
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = tab.icon(selected = isSelected),
            contentDescription = tab.label,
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
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun CapsaTab.icon(selected: Boolean): ImageVector = when (this) {
    CapsaTab.LIBRARY -> if (selected) Icons.Rounded.AutoStories else Icons.Outlined.AutoStories
    CapsaTab.DISCOVER -> if (selected) Icons.Rounded.Explore else Icons.Outlined.Explore
    CapsaTab.RANKINGS -> if (selected) Icons.Rounded.Leaderboard else Icons.Outlined.Leaderboard
    CapsaTab.PROFILE -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
}

private fun buildGlassFillBrush(colors: CapsaExtendedColors): Brush {
    val glassTop = if (colors.isDark) {
        colors.surfaceHighest.copy(alpha = 0.88f)
    } else {
        colors.surface.copy(alpha = 0.92f)
    }
    val glassBottom = if (colors.isDark) {
        colors.surface.copy(alpha = 0.82f)
    } else {
        colors.surfaceHigh.copy(alpha = 0.86f)
    }
    return Brush.verticalGradient(colors = listOf(glassTop, glassBottom))
}

private fun buildSpecularRimBrush(colors: CapsaExtendedColors): Brush = Brush.verticalGradient(
    colors = if (colors.isDark) {
        listOf(
            Color.White.copy(alpha = 0.30f),
            Color.White.copy(alpha = 0.11f),
            colors.border.copy(alpha = 0.45f),
        )
    } else {
        listOf(
            Color.White.copy(alpha = 0.92f),
            colors.borderStrong.copy(alpha = 0.40f),
            colors.borderStrong.copy(alpha = 0.55f),
        )
    },
)
