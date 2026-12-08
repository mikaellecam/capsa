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

internal sealed interface LibraryDropTarget {
    data class IntoCollection(val summary: CollectionNodeSummary) : LibraryDropTarget
    data class GroupBooks(val targetWork: Work) : LibraryDropTarget
    data object NewCollectionDock : LibraryDropTarget
    data class MoveOutDock(val destinationLabel: String) : LibraryDropTarget
}

internal data class LibraryDragResult(
    val draggedItem: LibraryShelfItem,
    val dropTarget: LibraryDropTarget?,
    val reorderedItems: List<LibraryShelfItem>?,
)

@Stable
internal class LibraryDragDropState {
    var containerTopLeft: Offset = Offset.Zero
    var containerSize: IntSize = IntSize.Zero

    private val itemBounds = LinkedHashMap<String, Rect>()
    private val itemByKey = LinkedHashMap<String, LibraryShelfItem>()
    private var newCollectionDockBounds: Rect? = null
    private var moveOutDockBounds: Rect? = null

    private var originalOrderKeys: List<String> = emptyList()
    private var pendingEdgeTargetKey: String? = null
    private var pendingEdgeInsertAfter: Boolean = false
    private var pendingEdgeSinceMs: Long = 0L
    private var recentlyDisplacedKey: String? = null
    private var recentlyDisplacedUntilMs: Long = 0L

    var activeItem: LibraryShelfItem? by mutableStateOf(null)
        private set
    var previewItems: List<LibraryShelfItem>? by mutableStateOf(null)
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

    fun startDrag(
        item: LibraryShelfItem,
        visibleItems: List<LibraryShelfItem>,
        startOffsetInContainer: Offset,
    ) {
        val bounds = itemBounds[item.gridKey]
        activeItem = item
        previewItems = visibleItems
        originalOrderKeys = visibleItems.map { it.gridKey }
        pointerInContainer = startOffsetInContainer
        draggedCardSizePx = if (bounds != null) {
            IntSize(bounds.width.toInt(), bounds.height.toInt())
        } else {
            IntSize.Zero
        }
        hoverTarget = null
        resetEdgeTracking()
    }

    fun updateDrag(
        offsetInContainer: Offset,
        allCollections: List<ReadingCollection>,
        moveOutLabel: String?,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        pointerInContainer = offsetInContainer
        evaluateHoverAndReorder(
            allCollections = allCollections,
            moveOutLabel = moveOutLabel,
            nowMs = nowMs,
        )
    }

    fun tickHoverDwell(
        allCollections: List<ReadingCollection>,
        moveOutLabel: String?,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (!isDragging || pendingEdgeTargetKey == null) return
        evaluateHoverAndReorder(
            allCollections = allCollections,
            moveOutLabel = moveOutLabel,
            nowMs = nowMs,
        )
    }

    fun finishDrag(): LibraryDragResult? {
        val item = activeItem ?: return null
        val target = hoverTarget
        val currentPreview = previewItems
        val changedOrder = if (target == null && currentPreview != null) {
            currentPreview.takeIf { it.map { entry -> entry.gridKey } != originalOrderKeys }
        } else {
            null
        }
        activeItem = null
        hoverTarget = null
        newCollectionDockBounds = null
        moveOutDockBounds = null
        resetEdgeTracking()
        // Keep previewItems momentarily after reorder so the grid never flickers while Room writes.
        previewItems = changedOrder
        originalOrderKeys = emptyList()
        return LibraryDragResult(
            draggedItem = item,
            dropTarget = target,
            reorderedItems = changedOrder,
        )
    }

    fun clearPendingPreviewIfNotDragging() {
        if (!isDragging) {
            previewItems = null
        }
    }

    fun clearDrag() {
        activeItem = null
        previewItems = null
        originalOrderKeys = emptyList()
        hoverTarget = null
        newCollectionDockBounds = null
        moveOutDockBounds = null
        resetEdgeTracking()
    }

    private fun resetEdgeTracking() {
        pendingEdgeTargetKey = null
        pendingEdgeSinceMs = 0L
        recentlyDisplacedKey = null
        recentlyDisplacedUntilMs = 0L
    }

    private fun evaluateHoverAndReorder(
        allCollections: List<ReadingCollection>,
        moveOutLabel: String?,
        nowMs: Long,
    ) {
        val dragged = activeItem ?: return
        val pointerInRoot = containerTopLeft + pointerInContainer

        if (moveOutLabel != null && moveOutDockBounds?.contains(pointerInRoot) == true) {
            hoverTarget = LibraryDropTarget.MoveOutDock(moveOutLabel)
            pendingEdgeTargetKey = null
            return
        }
        if (newCollectionDockBounds?.contains(pointerInRoot) == true) {
            hoverTarget = LibraryDropTarget.NewCollectionDock
            pendingEdgeTargetKey = null
            return
        }

        val candidates = itemBounds.entries.filter { (key, _) -> key != dragged.gridKey }
        val directHit = candidates.firstOrNull { (_, rect) -> rect.contains(pointerInRoot) }
        if (directHit != null) {
            handleDirectCardHit(
                dragged = dragged,
                targetKey = directHit.key,
                rect = directHit.value,
                pointerInRoot = pointerInRoot,
                allCollections = allCollections,
                nowMs = nowMs,
            )
            return
        }

        // Hovering in a gap or after the last item in a row -> shift immediately to nearest slot.
        hoverTarget = null
        val sameRow = candidates.filter { (_, rect) ->
            pointerInRoot.y in rect.top..rect.bottom
        }
        val nearest = sameRow.minByOrNull { (_, rect) ->
            abs(pointerInRoot.x - (rect.left + rect.right) / 2f)
        }
        if (nearest != null) {
            val insertAfter = pointerInRoot.x >= (nearest.value.left + nearest.value.right) / 2f
            applyLiveShift(
                draggedKey = dragged.gridKey,
                targetKey = nearest.key,
                insertAfter = insertAfter,
                nowMs = nowMs,
            )
        }
        pendingEdgeTargetKey = null
    }

    private fun handleDirectCardHit(
        dragged: LibraryShelfItem,
        targetKey: String,
        rect: Rect,
        pointerInRoot: Offset,
        allCollections: List<ReadingCollection>,
        nowMs: Long,
    ) {
        val targetItem = itemByKey[targetKey] ?: return
        if (targetKey == recentlyDisplacedKey && nowMs < recentlyDisplacedUntilMs) {
            return
        }

        val fractionX = if (rect.width > 1f) {
            ((pointerInRoot.x - rect.left) / rect.width).coerceIn(0f, 1f)
        } else {
            0.5f
        }
        val fractionY = if (rect.height > 1f) {
            ((pointerInRoot.y - rect.top) / rect.height).coerceIn(0f, 1f)
        } else {
            0.5f
        }
        val dropContainerTarget = resolveContainerDropTarget(
            dragged = dragged,
            target = targetItem,
            fractionX = fractionX,
            fractionY = fractionY,
            allCollections = allCollections,
        )
        if (dropContainerTarget != null) {
            hoverTarget = dropContainerTarget
            pendingEdgeTargetKey = null
            return
        }

        hoverTarget = null
        val canBeDroppedInto = supportsContainerDrop(dragged, targetItem, allCollections)
        val currentList = previewItems.orEmpty()
        val draggedIndex = currentList.indexOfFirst { it.gridKey == dragged.gridKey }
        val targetIndex = currentList.indexOfFirst { it.gridKey == targetKey }
        if (draggedIndex == -1 || targetIndex == -1) return

        val insertAfter = targetIndex > draggedIndex ||
            (targetIndex == draggedIndex && fractionX >= 0.5f)
        val isFarEdge = if (targetIndex > draggedIndex) {
            fractionX >= FAR_EDGE_THRESHOLD
        } else {
            fractionX <= 1f - FAR_EDGE_THRESHOLD
        }

        // Shift immediately when target cannot receive a drop, or when dragging to its far edge.
        if (!canBeDroppedInto || isFarEdge) {
            applyLiveShift(dragged.gridKey, targetKey, insertAfter, nowMs)
            pendingEdgeTargetKey = null
            return
        }

        // Brief dwell on near edge prevents folders from jumping away when dragging toward center.
        if (pendingEdgeTargetKey != targetKey || pendingEdgeInsertAfter != insertAfter) {
            pendingEdgeTargetKey = targetKey
            pendingEdgeInsertAfter = insertAfter
            pendingEdgeSinceMs = nowMs
        } else if (nowMs - pendingEdgeSinceMs >= NEAR_EDGE_DWELL_MS) {
            applyLiveShift(dragged.gridKey, targetKey, insertAfter, nowMs)
            pendingEdgeTargetKey = null
        }
    }

    private fun applyLiveShift(
        draggedKey: String,
        targetKey: String,
        insertAfter: Boolean,
        nowMs: Long,
    ) {
        if (targetKey == recentlyDisplacedKey && nowMs < recentlyDisplacedUntilMs) return
        val current = previewItems ?: return
        val fromIndex = current.indexOfFirst { it.gridKey == draggedKey }
        val targetIndex = current.indexOfFirst { it.gridKey == targetKey }
        if (fromIndex == -1 || targetIndex == -1 || fromIndex == targetIndex) return

        val mutable = current.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        val adjustedTarget = mutable.indexOfFirst { it.gridKey == targetKey }
        if (adjustedTarget == -1) return
        val insertIndex = (if (insertAfter) adjustedTarget + 1 else adjustedTarget)
            .coerceIn(0, mutable.size)
        mutable.add(insertIndex, moved)

        if (mutable.map { it.gridKey } != current.map { it.gridKey }) {
            previewItems = mutable
            recentlyDisplacedKey = targetKey
            recentlyDisplacedUntilMs = nowMs + DISPLACE_COOLDOWN_MS
        }
    }

    private fun supportsContainerDrop(
        dragged: LibraryShelfItem,
        target: LibraryShelfItem,
        allCollections: List<ReadingCollection>,
    ): Boolean = when (target) {
        is LibraryShelfItem.CollectionTile -> when (dragged) {
            is LibraryShelfItem.WorkTile -> true
            is LibraryShelfItem.CollectionTile -> canNestCollection(
                sourceCollectionId = dragged.orderId,
                targetCollectionId = target.orderId,
                collections = allCollections,
            )
        }
        is LibraryShelfItem.WorkTile -> dragged is LibraryShelfItem.WorkTile
    }

    private fun resolveContainerDropTarget(
        dragged: LibraryShelfItem,
        target: LibraryShelfItem,
        fractionX: Float,
        fractionY: Float,
        allCollections: List<ReadingCollection>,
    ): LibraryDropTarget? = when (target) {
        is LibraryShelfItem.CollectionTile -> {
            val valid = supportsContainerDrop(dragged, target, allCollections)
            val inCenter = fractionX in COLLECTION_CENTER_MIN..COLLECTION_CENTER_MAX &&
                fractionY in VERTICAL_CENTER_MIN..VERTICAL_CENTER_MAX
            if (valid && inCenter) LibraryDropTarget.IntoCollection(target.summary) else null
        }
        is LibraryShelfItem.WorkTile -> {
            val valid = dragged is LibraryShelfItem.WorkTile
            val inCenter = fractionX in BOOK_GROUP_CENTER_MIN..BOOK_GROUP_CENTER_MAX &&
                fractionY in VERTICAL_CENTER_MIN..VERTICAL_CENTER_MAX
            if (valid && inCenter) LibraryDropTarget.GroupBooks(target.work) else null
        }
    }

    private companion object {
        private const val COLLECTION_CENTER_MIN = 0.22f
        private const val COLLECTION_CENTER_MAX = 0.78f
        private const val BOOK_GROUP_CENTER_MIN = 0.30f
        private const val BOOK_GROUP_CENTER_MAX = 0.70f
        private const val VERTICAL_CENTER_MIN = 0.14f
        private const val VERTICAL_CENTER_MAX = 0.86f
        private const val FAR_EDGE_THRESHOLD = 0.72f
        private const val NEAR_EDGE_DWELL_MS = 135L
        private const val DISPLACE_COOLDOWN_MS = 280L
    }
}

@Composable
internal fun rememberLibraryDragDropState(): LibraryDragDropState =
    remember { LibraryDragDropState() }

@Composable
internal fun Modifier.libraryDragAndDropGesture(
    enabled: Boolean,
    visibleItems: List<LibraryShelfItem>,
    dragState: LibraryDragDropState,
    allCollections: List<ReadingCollection>,
    moveOutLabel: String?,
    haptics: HapticFeedback,
    onCommitDrop: (LibraryDragResult) -> Unit,
): Modifier {
    val latestEnabled by rememberUpdatedState(enabled)
    val latestVisibleItems by rememberUpdatedState(visibleItems)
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
            dragState.startDrag(hitItem, latestVisibleItems, longPress.position)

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
                    latestOnCommitDrop(result)
                }
            } else {
                dragState.clearDrag()
            }
        }
    }
}
