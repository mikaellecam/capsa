package app.capsa.feature.library

import app.capsa.core.database.ShelfOrderItem
import app.capsa.core.database.ShelfOrderKind
import app.capsa.core.model.CollectionEntry
import app.capsa.core.model.CollectionKind
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.Work
import java.util.Locale

sealed interface LibraryShelfItem {
    val gridKey: String
    val orderId: String
    val orderKind: ShelfOrderKind

    data class CollectionTile(
        val summary: CollectionNodeSummary,
    ) : LibraryShelfItem {
        override val gridKey: String get() = "col_${summary.collection.id}"
        override val orderId: String get() = summary.collection.id
        override val orderKind: ShelfOrderKind get() = ShelfOrderKind.COLLECTION
    }

    data class WorkTile(
        val work: Work,
    ) : LibraryShelfItem {
        override val gridKey: String get() = "work_${work.id}"
        override val orderId: String get() = work.id
        override val orderKind: ShelfOrderKind get() = ShelfOrderKind.WORK
    }

    fun toShelfOrderItem(): ShelfOrderItem = ShelfOrderItem(id = orderId, kind = orderKind)
}

data class CollectionNodeSummary(
    val collection: ReadingCollection,
    val directChildCount: Int,
    val recursiveWorkCount: Int,
    val previewWorks: List<Work>,
)

data class FlattenedCollectionOption(
    val collection: ReadingCollection,
    val depth: Int,
    val pathLabel: String,
)

internal fun shelfCollectionsOnly(
    collections: List<ReadingCollection>,
): List<ReadingCollection> = collections
    .filter { it.kind == CollectionKind.SHELF }
    .sortedWith(
        compareBy<ReadingCollection>(
            { it.sortOrder ?: Int.MAX_VALUE },
            { it.name.lowercase(Locale.ROOT) },
        ),
    )

internal fun canNestCollection(
    sourceCollectionId: String,
    targetCollectionId: String,
    collections: List<ReadingCollection>,
): Boolean {
    if (sourceCollectionId == targetCollectionId) return false
    val validIds = collections.mapTo(HashSet()) { it.id }
    val childrenByParent = collections.groupBy { node ->
        val parent = node.parentCollectionId
        if (parent != null && parent in validIds && parent != node.id) parent else null
    }
    val subtree = collectSubtreeIds(sourceCollectionId, childrenByParent)
    return targetCollectionId !in subtree
}

internal fun buildHomeShelfItems(
    rootCollections: List<CollectionNodeSummary>,
    libraryWorks: List<Work>,
    collectedWorkIds: Set<String>,
): List<LibraryShelfItem> {
    val looseWorks = libraryWorks.filter { it.id !in collectedWorkIds }
    val ordered = mutableListOf<Pair<HomeSortKey, LibraryShelfItem>>()
    rootCollections.forEach { summary ->
        ordered.add(
            HomeSortKey(
                explicitOrder = summary.collection.sortOrder ?: Int.MAX_VALUE,
                kindRank = 0,
                recencyDesc = 0L,
                nameKey = summary.collection.name.lowercase(Locale.ROOT),
            ) to LibraryShelfItem.CollectionTile(summary),
        )
    }
    looseWorks.forEach { work ->
        ordered.add(
            HomeSortKey(
                explicitOrder = work.libraryOrder ?: Int.MAX_VALUE,
                kindRank = 1,
                recencyDesc = -(work.lastReadAt ?: work.updatedAt),
                nameKey = work.sortTitle.lowercase(Locale.ROOT),
            ) to LibraryShelfItem.WorkTile(work),
        )
    }
    return ordered
        .sortedWith(
            compareBy<Pair<HomeSortKey, LibraryShelfItem>>(
                { it.first.explicitOrder },
                { it.first.kindRank },
                { it.first.recencyDesc },
                { it.first.nameKey },
            ),
        )
        .map { it.second }
}

internal fun buildCollectionShelfItems(
    childCollections: List<CollectionNodeSummary>,
    directEntries: List<CollectionEntry>,
    worksById: Map<String, Work>,
    query: String,
): List<LibraryShelfItem> {
    val ordered = mutableListOf<Pair<CollectionItemSortKey, LibraryShelfItem>>()
    childCollections
        .filter { query.isEmpty() || it.collection.name.contains(query, ignoreCase = true) }
        .forEach { summary ->
            ordered.add(
                CollectionItemSortKey(
                    explicitOrder = summary.collection.sortOrder ?: -1,
                    kindRank = 0,
                    nameKey = summary.collection.name.lowercase(Locale.ROOT),
                ) to LibraryShelfItem.CollectionTile(summary),
            )
        }
    directEntries.forEach { entry ->
        val work = worksById[entry.workId] ?: return@forEach
        if (query.isEmpty() || workMatchesQuery(work, query)) {
            ordered.add(
                CollectionItemSortKey(
                    explicitOrder = entry.rankPosition,
                    kindRank = 1,
                    nameKey = work.sortTitle.lowercase(Locale.ROOT),
                ) to LibraryShelfItem.WorkTile(work),
            )
        }
    }
    return ordered
        .sortedWith(
            compareBy<Pair<CollectionItemSortKey, LibraryShelfItem>>(
                { it.first.explicitOrder },
                { it.first.kindRank },
                { it.first.nameKey },
            ),
        )
        .map { it.second }
}

internal fun reorderShelfItems(
    items: List<LibraryShelfItem>,
    draggedKey: String,
    targetKey: String,
    insertAfter: Boolean,
): List<LibraryShelfItem>? {
    if (draggedKey == targetKey) return null
    val fromIndex = items.indexOfFirst { it.gridKey == draggedKey }
    val targetIndex = items.indexOfFirst { it.gridKey == targetKey }
    if (fromIndex == -1 || targetIndex == -1) return null
    val mutable = items.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    val adjustedTarget = mutable.indexOfFirst { it.gridKey == targetKey }
    if (adjustedTarget == -1) return null
    val insertIndex = (if (insertAfter) adjustedTarget + 1 else adjustedTarget)
        .coerceIn(0, mutable.size)
    mutable.add(insertIndex, moved)
    return if (mutable.map { it.gridKey } == items.map { it.gridKey }) null else mutable
}

private data class HomeSortKey(
    val explicitOrder: Int,
    val kindRank: Int,
    val recencyDesc: Long,
    val nameKey: String,
)

private data class CollectionItemSortKey(
    val explicitOrder: Int,
    val kindRank: Int,
    val nameKey: String,
)

private fun workMatchesQuery(work: Work, query: String): Boolean =
    work.title.contains(query, ignoreCase = true) ||
        work.authors.any { it.contains(query, ignoreCase = true) } ||
        work.tags.any { it.contains(query, ignoreCase = true) }

internal fun buildCollectionBreadcrumbs(
    collections: List<ReadingCollection>,
    activeCollectionId: String?,
): List<ReadingCollection> {
    if (activeCollectionId == null) return emptyList()
    val byId = collections.associateBy { it.id }
    val trail = mutableListOf<ReadingCollection>()
    val visited = mutableSetOf<String>()
    var cursorId: String? = activeCollectionId
    while (cursorId != null && visited.add(cursorId)) {
        val node = byId[cursorId] ?: break
        trail.add(node)
        cursorId = node.parentCollectionId
    }
    return trail.reversed()
}

internal fun buildChildCollectionSummaries(
    collections: List<ReadingCollection>,
    entries: List<CollectionEntry>,
    worksById: Map<String, Work>,
    parentId: String?,
): List<CollectionNodeSummary> {
    val validIds = collections.mapTo(HashSet()) { it.id }
    val childrenByParent = collections.groupBy { node ->
        val parent = node.parentCollectionId
        if (parent != null && parent in validIds && parent != node.id) parent else null
    }
    val entriesByCollection = entries.groupBy { it.collectionId }
    val directChildren = childrenByParent[parentId].orEmpty()

    return directChildren.map { child ->
        val subtreeIds = collectSubtreeIds(child.id, childrenByParent)
        val distinctWorkIds = linkedSetOf<String>()
        for (cid in subtreeIds) {
            entriesByCollection[cid].orEmpty().forEach { entry ->
                if (entry.workId in worksById) {
                    distinctWorkIds.add(entry.workId)
                }
            }
        }
        val previewWorks = distinctWorkIds.take(4).mapNotNull { worksById[it] }
        CollectionNodeSummary(
            collection = child,
            directChildCount = childrenByParent[child.id].orEmpty().size,
            recursiveWorkCount = distinctWorkIds.size,
            previewWorks = previewWorks,
        )
    }
}

internal fun flattenCollectionHierarchy(
    collections: List<ReadingCollection>,
    excludeSubtreeOfId: String? = null,
): List<FlattenedCollectionOption> {
    val validIds = collections.mapTo(HashSet()) { it.id }
    val childrenByParent = collections.groupBy { node ->
        val parent = node.parentCollectionId
        if (parent != null && parent in validIds && parent != node.id) parent else null
    }
    val excludedIds = if (excludeSubtreeOfId != null) {
        collectSubtreeIds(excludeSubtreeOfId, childrenByParent)
    } else {
        emptySet()
    }
    val result = mutableListOf<FlattenedCollectionOption>()
    val visited = mutableSetOf<String>()

    fun walk(parentId: String?, depth: Int, prefix: String) {
        childrenByParent[parentId].orEmpty().forEach { node ->
            if (node.id in excludedIds || !visited.add(node.id)) return@forEach
            val path = if (prefix.isEmpty()) node.name else "$prefix › ${node.name}"
            result.add(FlattenedCollectionOption(collection = node, depth = depth, pathLabel = path))
            walk(parentId = node.id, depth = depth + 1, prefix = path)
        }
    }

    walk(parentId = null, depth = 0, prefix = "")
    return result
}

internal fun formatCollectionPath(
    collectionId: String,
    collectionsById: Map<String, ReadingCollection>,
): String {
    val parts = mutableListOf<String>()
    val visited = mutableSetOf<String>()
    var cursor: String? = collectionId
    while (cursor != null && visited.add(cursor)) {
        val node = collectionsById[cursor] ?: break
        parts.add(node.name)
        cursor = node.parentCollectionId
    }
    return parts.reversed().joinToString(" › ")
}

private fun collectSubtreeIds(
    rootId: String,
    childrenByParent: Map<String?, List<ReadingCollection>>,
): Set<String> {
    val visited = linkedSetOf<String>()
    val queue = ArrayDeque<String>()
    queue.addLast(rootId)
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        if (!visited.add(current)) continue
        childrenByParent[current].orEmpty().forEach { child ->
            queue.addLast(child.id)
        }
    }
    return visited
}
