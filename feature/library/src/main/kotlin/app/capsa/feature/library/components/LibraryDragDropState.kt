package app.capsa.feature.library.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.Work
import app.capsa.feature.library.CollectionNodeSummary
import app.capsa.feature.library.LibraryShelfItem
import app.capsa.feature.library.canNestCollection
import kotlin.math.abs

internal enum class DragSlotSide {
    BEFORE,
    AFTER,
}

internal sealed interface LibraryDropTarget {
    data class IntoCollection(val summary: CollectionNodeSummary) : LibraryDropTarget
    data class GroupBooks(val targetWork: Work) : LibraryDropTarget
    data class ReorderAt(val targetKey: String, val side: DragSlotSide) : LibraryDropTarget
    data object NewCollectionDock : LibraryDropTarget
    data class MoveOutDock(val destinationLabel: String) : LibraryDropTarget
}

@Stable
internal class LibraryDragDropState {
    var containerTopLeft: Offset = Offset.Zero
    var containerSize: IntSize = IntSize.Zero

    private val itemBounds = LinkedHashMap<String, Rect>()
    private val itemByKey = LinkedHashMap<String, LibraryShelfItem>()
    private var newCollectionDockBounds: Rect? = null
    private var moveOutDockBounds: Rect? = null

    var activeItem: LibraryShelfItem? by mutableStateOf(null)
        private set
    var pointerInContainer: Offset by mutableStateOf(Offset.Zero)
        private set
    var draggedCardSizePx: IntSize by mutableStateOf(IntSize.Zero)
        private set
    var hoverTarget: LibraryDropTarget? by mutableStateOf(null)
        private set

    val isDragging: Boolean
        get() = activeItem != null

    fun registerItemBounds(item: LibraryShelfItem, boundsInRoot: Rect) {
        itemBounds[item.gridKey] = boundsInRoot
        itemByKey[item.gridKey] = item
    }

    fun unregisterItemBounds(gridKey: String) {
        itemBounds.remove(gridKey)
        itemByKey.remove(gridKey)
    }

    fun registerNewCollectionDockBounds(boundsInRoot: Rect?) {
        newCollectionDockBounds = boundsInRoot
    }

    fun registerMoveOutDockBounds(boundsInRoot: Rect?) {
        moveOutDockBounds = boundsInRoot
    }

    fun findItemAtContainerOffset(offsetInContainer: Offset): LibraryShelfItem? {
        val pointInRoot = containerTopLeft + offsetInContainer
        val hitKey = itemBounds.entries.firstOrNull { (_, rect) -> rect.contains(pointInRoot) }?.key
        return hitKey?.let { itemByKey[it] }
    }

    fun startDrag(item: LibraryShelfItem, startOffsetInContainer: Offset) {
        val bounds = itemBounds[item.gridKey]
        activeItem = item
        pointerInContainer = startOffsetInContainer
        draggedCardSizePx = if (bounds != null) {
            IntSize(bounds.width.toInt(), bounds.height.toInt())
        } else {
            IntSize.Zero
        }
        hoverTarget = null
    }

    fun updateDrag(
        offsetInContainer: Offset,
        allCollections: List<ReadingCollection>,
        moveOutLabel: String?,
    ) {
        val dragged = activeItem ?: return
        pointerInContainer = offsetInContainer
        hoverTarget = resolveHoverTarget(
            pointerInRoot = containerTopLeft + offsetInContainer,
            dragged = dragged,
            allCollections = allCollections,
            moveOutLabel = moveOutLabel,
        )
    }

    fun finishDrag(): Pair<LibraryShelfItem, LibraryDropTarget?>? {
        val item = activeItem ?: return null
        val target = hoverTarget
        clearDrag()
        return item to target
    }

    fun clearDrag() {
        activeItem = null
        hoverTarget = null
        newCollectionDockBounds = null
        moveOutDockBounds = null
    }

    private fun resolveHoverTarget(
        pointerInRoot: Offset,
        dragged: LibraryShelfItem,
        allCollections: List<ReadingCollection>,
        moveOutLabel: String?,
    ): LibraryDropTarget? {
        if (moveOutLabel != null && moveOutDockBounds?.contains(pointerInRoot) == true) {
            return LibraryDropTarget.MoveOutDock(moveOutLabel)
        }
        if (newCollectionDockBounds?.contains(pointerInRoot) == true) {
            return LibraryDropTarget.NewCollectionDock
        }

        val candidates = itemBounds.entries.filter { (key, _) -> key != dragged.gridKey }
        val directHit = candidates.firstOrNull { (_, rect) -> rect.contains(pointerInRoot) }
        if (directHit != null) {
            val targetItem = itemByKey[directHit.key] ?: return null
            return classifyCardTarget(
                dragged = dragged,
                target = targetItem,
                rect = directHit.value,
                pointerX = pointerInRoot.x,
                allCollections = allCollections,
            )
        }

        // Handle pointer hovering inside the horizontal gap between two cards in the same row.
        val sameRow = candidates.filter { (_, rect) ->
            pointerInRoot.y in rect.top..rect.bottom
        }
        val nearest = sameRow.minByOrNull { (_, rect) ->
            val centerX = (rect.left + rect.right) / 2f
            abs(pointerInRoot.x - centerX)
        } ?: return null

        val side = if (pointerInRoot.x < (nearest.value.left + nearest.value.right) / 2f) {
            DragSlotSide.BEFORE
        } else {
            DragSlotSide.AFTER
        }
        return LibraryDropTarget.ReorderAt(targetKey = nearest.key, side = side)
    }

    private fun classifyCardTarget(
        dragged: LibraryShelfItem,
        target: LibraryShelfItem,
        rect: Rect,
        pointerX: Float,
        allCollections: List<ReadingCollection>,
    ): LibraryDropTarget {
        val fractionX = if (rect.width > 1f) {
            ((pointerX - rect.left) / rect.width).coerceIn(0f, 1f)
        } else {
            0.5f
        }
        val edgeSide = if (fractionX < 0.5f) DragSlotSide.BEFORE else DragSlotSide.AFTER

        return when (target) {
            is LibraryShelfItem.CollectionTile -> {
                val canDropInside = when (dragged) {
                    is LibraryShelfItem.WorkTile -> true
                    is LibraryShelfItem.CollectionTile -> canNestCollection(
                        sourceCollectionId = dragged.orderId,
                        targetCollectionId = target.orderId,
                        collections = allCollections,
                    )
                }
                if (canDropInside && fractionX in COLLECTION_CENTER_MIN..COLLECTION_CENTER_MAX) {
                    LibraryDropTarget.IntoCollection(target.summary)
                } else {
                    LibraryDropTarget.ReorderAt(targetKey = target.gridKey, side = edgeSide)
                }
            }
            is LibraryShelfItem.WorkTile -> {
                val canGroup = dragged is LibraryShelfItem.WorkTile &&
                    fractionX in BOOK_GROUP_CENTER_MIN..BOOK_GROUP_CENTER_MAX
                if (canGroup) {
                    LibraryDropTarget.GroupBooks(target.work)
                } else {
                    LibraryDropTarget.ReorderAt(targetKey = target.gridKey, side = edgeSide)
                }
            }
        }
    }

    private companion object {
        private const val COLLECTION_CENTER_MIN = 0.18f
        private const val COLLECTION_CENTER_MAX = 0.82f
        private const val BOOK_GROUP_CENTER_MIN = 0.28f
        private const val BOOK_GROUP_CENTER_MAX = 0.72f
    }
}

@Composable
internal fun rememberLibraryDragDropState(): LibraryDragDropState =
    remember { LibraryDragDropState() }

@Composable
internal fun Modifier.libraryDragAndDropGesture(
    enabled: Boolean,
    dragState: LibraryDragDropState,
    allCollections: List<ReadingCollection>,
    moveOutLabel: String?,
    haptics: HapticFeedback,
    onCommitDrop: (LibraryShelfItem, LibraryDropTarget?) -> Unit,
): Modifier {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestCollections by rememberUpdatedState(allCollections)
    val latestMoveOutLabel by rememberUpdatedState(moveOutLabel)
    val latestOnCommitDrop by rememberUpdatedState(onCommitDrop)

    return this.pointerInput(dragState) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!latestEnabled) return@awaitEachGesture
            val hitItem = dragState.findItemAtContainerOffset(down.position) ?: return@awaitEachGesture
            val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture

            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            longPress.consume()
            dragState.startDrag(hitItem, longPress.position)

            var tracking = true
            var finishedNormally = false
            while (tracking) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val tracked = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (tracked == null) {
                    tracking = false
                } else {
                    tracked.consume()
                    if (!tracked.pressed) {
                        finishedNormally = true
                        tracking = false
                    } else {
                        dragState.updateDrag(
                            offsetInContainer = tracked.position,
                            allCollections = latestCollections,
                            moveOutLabel = latestMoveOutLabel,
                        )
                    }
                }
            }

            if (finishedNormally) {
                val result = dragState.finishDrag()
                if (result != null) {
                    latestOnCommitDrop(result.first, result.second)
                }
            } else {
                dragState.clearDrag()
            }
        }
    }
}
