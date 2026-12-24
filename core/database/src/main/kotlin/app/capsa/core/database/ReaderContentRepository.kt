package app.capsa.core.database

import app.capsa.core.model.Annotation
import app.capsa.core.model.Chapter
import app.capsa.core.model.ReadingSession
import app.capsa.core.model.WorkSource
import kotlinx.coroutines.flow.Flow

interface ReaderContentRepository {
    fun observeSourcesForWork(workId: String): Flow<List<WorkSource>>
    suspend fun getSourcesForWork(workId: String): List<WorkSource>
    fun observeChaptersForWork(workId: String): Flow<List<Chapter>>
    suspend fun getChaptersForWork(workId: String): List<Chapter>
    fun observeAnnotationsForWork(workId: String): Flow<List<Annotation>>
    fun observeReadingSessions(): Flow<List<ReadingSession>>
    suspend fun upsertSource(source: WorkSource)
    suspend fun softDeleteSource(sourceId: String)
    suspend fun upsertChapters(chapters: List<Chapter>)
    suspend fun upsertAnnotation(annotation: Annotation)
    suspend fun recordSession(session: ReadingSession)
    suspend fun deleteSession(sessionId: String)
    suspend fun softDeleteAnnotation(annotationId: String)
    suspend fun updateChapterProgress(
        chapterId: String,
        currentPage: Int,
        isRead: Boolean,
        progressLocator: String? = null,
    )
}

internal class RoomReaderContentRepository(
    database: CapsaDatabase,
) : ReaderContentRepository {
    private val sourceDao = database.workSourceDao()
    private val chapterDao = database.chapterDao()
    private val annotationDao = database.annotationDao()
    private val sessionDao = database.readingSessionDao()

    override fun observeSourcesForWork(workId: String): Flow<List<WorkSource>> =
        sourceDao.observeSourcesForWork(workId).mapRows { it.toDomain() }

    override suspend fun getSourcesForWork(workId: String): List<WorkSource> =
        sourceDao.getSourcesForWorkOnce(workId).map { it.toDomain() }

    override fun observeChaptersForWork(workId: String): Flow<List<Chapter>> =
        chapterDao.observeChaptersForWork(workId).mapRows { it.toDomain() }

    override suspend fun getChaptersForWork(workId: String): List<Chapter> =
        chapterDao.getChaptersForWorkOnce(workId).map { it.toDomain() }

    override fun observeAnnotationsForWork(workId: String): Flow<List<Annotation>> =
        annotationDao.observeAnnotationsForWork(workId).mapRows { it.toDomain() }

    override fun observeReadingSessions(): Flow<List<ReadingSession>> =
        sessionDao.observeReadingSessions().mapRows { it.toDomain() }

    override suspend fun upsertSource(source: WorkSource) {
        sourceDao.upsertSource(source.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun softDeleteSource(sourceId: String) {
        sourceDao.softDeleteSource(sourceId, System.currentTimeMillis())
    }

    override suspend fun upsertChapters(chapters: List<Chapter>) {
        if (chapters.isEmpty()) return
        val now = System.currentTimeMillis()
        chapterDao.upsertChapters(chapters.map { it.copy(updatedAt = now).toEntity() })
    }

    override suspend fun upsertAnnotation(annotation: Annotation) {
        annotationDao.upsertAnnotation(annotation.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    override suspend fun recordSession(session: ReadingSession) {
        sessionDao.insertSession(session.toEntity())
    }

    override suspend fun deleteSession(sessionId: String) {
        sessionDao.deleteSession(sessionId)
    }

    override suspend fun softDeleteAnnotation(annotationId: String) {
        annotationDao.softDeleteAnnotation(annotationId, System.currentTimeMillis())
    }

    override suspend fun updateChapterProgress(
        chapterId: String,
        currentPage: Int,
        isRead: Boolean,
        progressLocator: String?,
    ) {
        chapterDao.updateChapterProgress(
            chapterId = chapterId,
            currentPage = currentPage.coerceAtLeast(0),
            isRead = isRead,
            progressLocator = progressLocator,
            nowMs = System.currentTimeMillis(),
        )
    }
}
