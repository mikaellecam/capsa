package app.capsa.feature.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.feature.library.LibraryShelfItem
import kotlin.math.roundToInt

@Composable
internal fun DraggableShelfCardSlot(
    item: LibraryShelfItem,
    dragState: LibraryDragDropState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalCapsaColors.current
    val isBeingDragged = dragState.activeItem?.gridKey == item.gridKey
    val hover = dragState.hoverTarget

    val isDropContainerTarget = when (hover) {
        is LibraryDropTarget.IntoCollection ->
            item is LibraryShelfItem.CollectionTile && item.orderId == hover.summary.collection.id
        is LibraryDropTarget.GroupBooks ->
            item is LibraryShelfItem.WorkTile && item.orderId == hover.targetWork.id
        else -> false
    }

    val targetScale by animateFloatAsState(
        targetValue = if (isDropContainerTarget) 1.04f else 1f,
        label = "drag_target_scale",
    )

    DisposableEffect(item.gridKey, dragState) {
        onDispose { dragState.unregisterItemBounds(item.gridKey) }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                dragState.registerItemBounds(item, coords.boundsInRoot())
            }
            .scale(targetScale),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (isBeingDragged) 0f else 1f),
        ) {
            content()
        }

        if (isDropContainerTarget && !isBeingDragged) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f, matchHeightConstraintsFirst = false)
                    .clip(RoundedCornerShape(12.dp))
                    .border(2.dp, colors.accent, RoundedCornerShape(12.dp))
                    .background(colors.accent.copy(alpha = 0.16f)),
            )
        }

        if (isBeingDragged) {
            ShelfDropPlaceholder(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f, matchHeightConstraintsFirst = false),
            )
        }
    }
}

@Composable
private fun ShelfDropPlaceholder(
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(12.dp)
    val dashStrokeColor = colors.accent.copy(alpha = 0.55f)
    val fillColor = colors.accent.copy(alpha = 0.08f)

    Box(
        modifier = modifier
            .clip(shape)
            .background(fillColor)
            .drawBehind {
                val strokeWidth = 1.5.dp.toPx()
                val dashLength = 7.dp.toPx()
                val gapLength = 5.dp.toPx()
                drawRoundRect(
                    color = dashStrokeColor,
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(
                            intervals = floatArrayOf(dashLength, gapLength),
                            phase = 0f,
                        ),
                    ),
                )
            },
    )
}

@Composable
internal fun LibraryDragTopDock(
    dragState: LibraryDragDropState,
    moveOutLabel: String?,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = dragState.isDragging,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (moveOutLabel != null) {
                val active = dragState.hoverTarget is LibraryDropTarget.MoveOutDock
                DragDockPill(
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    label = "Move to $moveOutLabel",
                    highlighted = active,
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { coords ->
                            dragState.registerMoveOutDockBounds(coords.boundsInRoot())
                        },
                )
            }

            val newColActive = dragState.hoverTarget is LibraryDropTarget.NewCollectionDock
            DragDockPill(
                icon = Icons.Rounded.CreateNewFolder,
                label = "New Collection",
                highlighted = newColActive,
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { coords ->
                        dragState.registerNewCollectionDockBounds(coords.boundsInRoot())
                    },
            )
        }
    }
}

@Composable
private fun DragDockPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .shadow(elevation = if (highlighted) 10.dp else 4.dp, shape = shape)
            .clip(shape)
            .background(if (highlighted) colors.accent else colors.surfaceHigh)
            .border(
                width = if (highlighted) 1.5.dp else 1.dp,
                color = if (highlighted) colors.accent else colors.borderStrong,
                shape = shape,
            )
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) colors.onAccent else colors.accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = if (highlighted) colors.onAccent else colors.onSurface,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
internal fun LibraryDragFloatingPreview(
    dragState: LibraryDragDropState,
    modifier: Modifier = Modifier,
) {
    val dragged = dragState.activeItem ?: return
    val colors = LocalCapsaColors.current
    val density = LocalDensity.current
    val previewWidthDp = with(density) {
        dragState.draggedCardSizePx.width
            .takeIf { it > 0 }
            ?.toDp()
            ?.coerceIn(88.dp, 120.dp)
            ?: 104.dp
    }
    val previewWidthPx = with(density) { previewWidthDp.toPx() }
    val liftOffsetPx = with(density) { 44.dp.toPx() }
    val pointer = dragState.pointerInContainer
    val badge = resolveActionBadge(dragState.hoverTarget)

    Column(
        modifier = modifier.offset {
            IntOffset(
                x = (pointer.x - previewWidthPx / 2f).roundToInt(),
                y = (pointer.y - previewWidthPx * 0.75f - liftOffsetPx).roundToInt(),
            )
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (badge != null) {
            Row(
                modifier = Modifier
                    .widthIn(max = 180.dp)
                    .shadow(8.dp, CircleShape)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = badge.icon,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = badge.label,
                    color = colors.onAccent,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier = Modifier
                .width(previewWidthDp)
                .shadow(elevation = 16.dp, shape = RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceHigh)
                .border(1.5.dp, colors.accent, RoundedCornerShape(12.dp)),
        ) {
            when (dragged) {
                is LibraryShelfItem.WorkTile -> CapsaCoverArtwork(
                    title = dragged.work.title,
                    author = dragged.work.authors.firstOrNull(),
                    coverLocalPath = dragged.work.coverLocalPath,
                    coverRemoteUrl = dragged.work.coverRemoteUrl,
                    formatBadge = null,
                    modifier = Modifier.fillMaxWidth(),
                )
                is LibraryShelfItem.CollectionTile -> CollectionCoverArtwork(
                    summary = dragged.summary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private data class DragActionBadge(
    val icon: ImageVector,
    val label: String,
)

private fun resolveActionBadge(target: LibraryDropTarget?): DragActionBadge? = when (target) {
    is LibraryDropTarget.IntoCollection -> DragActionBadge(
        icon = Icons.Rounded.FolderOpen,
        label = "Into ${target.summary.collection.name}",
    )
    is LibraryDropTarget.GroupBooks -> DragActionBadge(
        icon = Icons.Rounded.CreateNewFolder,
        label = "Group collection",
    )
    LibraryDropTarget.NewCollectionDock -> DragActionBadge(
        icon = Icons.Rounded.CreateNewFolder,
        label = "New collection",
    )
    is LibraryDropTarget.MoveOutDock -> DragActionBadge(
        icon = Icons.AutoMirrored.Rounded.DriveFileMove,
        label = "Move to ${target.destinationLabel}",
    )
    null -> null
}
