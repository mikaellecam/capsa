package app.capsa.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun CapsaFilterChipRow(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(999.dp)

    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(0.dp),
    ) {
        itemsIndexed(
            items = options,
            key = { index, option -> "$index:$option" },
        ) { _, option ->
            CapsaFilterChip(
                label = option,
                isSelected = option == selected,
                shape = pillShape,
                onClick = { onSelect(option) },
            )
        }
    }
}

@Composable
private fun CapsaFilterChip(
    label: String,
    isSelected: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) colors.accent else colors.surfaceHigh,
        animationSpec = tween(durationMillis = 160),
        label = "chipContainer",
    )
    val labelColor by animateColorAsState(
        targetValue = if (isSelected) colors.onAccent else colors.muted,
        animationSpec = tween(durationMillis = 160),
        label = "chipLabel",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) colors.accent else colors.border,
        animationSpec = tween(durationMillis = 160),
        label = "chipBorder",
    )

    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(shape)
            .background(containerColor)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = shape,
            )
            .selectable(
                selected = isSelected,
                onClick = onClick,
                role = Role.Tab,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = labelColor,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}
