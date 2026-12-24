package app.capsa.source.local

import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Chapter
import app.capsa.core.model.Work
import kotlinx.coroutines.flow.first

/**
 * A backup holds no book files, so restored books wait for theirs. Importing the file has to give it back to that book:
 * a second copy would start from zero, with the reading progress stuck on the first.
 */
internal suspend fun findWorkMissingItsFile(
    repository: CapsaRepository,
    imported: Work,
    chapters: List<Chapter>,
): Work? {
    val workIdsWithFile = repository.getLiveFileSources().mapTo(HashSet()) { it.workId }
    return repository.observeAllWorks().first().firstOrNull { work ->
        work.id !in workIdsWithFile &&
            isSameBook(imported, chapters, work, repository.getChaptersForWork(work.id))
    }
}

/**
 * Chapter titles are left out because the reader improves them after import. The numbering tells the volumes of a
 * series apart, and books that were only bookmarked have no chapters, so they never match.
 */
internal fun isSameBook(a: Work, aChapters: List<Chapter>, b: Work, bChapters: List<Chapter>): Boolean =
    a.mediaType == b.mediaType && a.title == b.title && a.authors == b.authors &&
        aChapters.isNotEmpty() && numbering(aChapters) == numbering(bChapters)

private fun numbering(chapters: List<Chapter>): Map<Pair<Float?, Float?>, Int> =
    chapters.groupingBy { it.volume to it.number }.eachCount()
