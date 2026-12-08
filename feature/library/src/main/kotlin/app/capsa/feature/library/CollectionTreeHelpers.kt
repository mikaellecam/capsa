package app.capsa.feature.library

import app.capsa.core.model.CollectionEntry
import app.capsa.core.model.CollectionKind
import app.capsa.core.model.ReadingCollection
import app.capsa.core.model.Work
import java.util.Locale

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
    .sortedBy { it.name.lowercase(Locale.ROOT) }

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
