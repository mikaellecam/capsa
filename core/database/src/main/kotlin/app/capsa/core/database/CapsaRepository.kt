package app.capsa.core.database

import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.ImageReaderPreferences
import app.capsa.core.model.SourceType
import app.capsa.core.model.ThemePreferences
import kotlinx.coroutines.flow.Flow
import java.io.File

class CapsaRepository(
    database: CapsaDatabase,
    val preferencesStore: ThemePreferencesStore,
    private val openOnlineDatabase: () -> CapsaDatabase,
) : WorkRepository by RoomWorkRepository(database),
    ReaderContentRepository by RoomReaderContentRepository(database),
    StoredFileRepository by RoomStoredFileRepository(database),
    CollectionBackupRepository by RoomCollectionBackupRepository(database),
    SyncRepository by RoomSyncRepository(database) {

    /**
     * Holds what is read on websites and on a Capsa Server without being in the library. The readers treat it like the library, but it is gone when the app closes
     * and nothing in it shows up in the library, the stats or a backup.
     */
    val online: CapsaRepository by lazy { CapsaRepository(openOnlineDatabase(), preferencesStore, openOnlineDatabase) }

    fun forWork(workId: String): CapsaRepository = if (workId.startsWith(ONLINE_WORK_PREFIX)) online else this

    /** Whether reading on means going to the website: the current chapter is finished, or not on the device. */
    suspend fun continuesOnWebsite(workId: String): Boolean {
        val source = getSourcesForWork(workId).firstOrNull()?.takeIf { it.sourceType == SourceType.WEB } ?: return false
        val isCached = source.localCachePath?.let { File(it).isFile } == true
        return !isCached || getChaptersForWork(workId).any { it.sourceId == source.id && it.isRead }
    }

    val themePreferences: Flow<ThemePreferences>
        get() = preferencesStore.themePreferences

    val bookReaderPreferences: Flow<BookReaderPreferences>
        get() = preferencesStore.bookReaderPreferences

    val imageReaderPreferences: Flow<ImageReaderPreferences>
        get() = preferencesStore.imageReaderPreferences

    companion object {
        const val ONLINE_WORK_PREFIX = "online-"

        /** A title of a Capsa Server, which is also an online one. */
        const val SERVER_WORK_PREFIX = "online-server-"

        /** Whether this is a chapter of a website that is not followed. */
        fun isWebChapter(workId: String): Boolean =
            workId.startsWith(ONLINE_WORK_PREFIX) && !workId.startsWith(SERVER_WORK_PREFIX)
    }
}
