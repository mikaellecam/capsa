package app.capsa.core.database

import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.ImageReaderPreferences
import app.capsa.core.model.ThemePreferences
import kotlinx.coroutines.flow.Flow

class CapsaRepository(
    database: CapsaDatabase,
    val preferencesStore: ThemePreferencesStore,
    private val openOnlineDatabase: () -> CapsaDatabase,
) : WorkRepository by RoomWorkRepository(database),
    ReaderContentRepository by RoomReaderContentRepository(database),
    StoredFileRepository by RoomStoredFileRepository(database),
    CollectionBackupRepository by RoomCollectionBackupRepository(database) {

    /**
     * Holds the chapters read on websites. The readers treat it like the library, but it is gone when the app closes
     * and nothing in it shows up in the library, the stats or a backup.
     */
    val online: CapsaRepository by lazy { CapsaRepository(openOnlineDatabase(), preferencesStore, openOnlineDatabase) }

    fun forWork(workId: String): CapsaRepository = if (workId.startsWith(ONLINE_WORK_PREFIX)) online else this

    val themePreferences: Flow<ThemePreferences>
        get() = preferencesStore.themePreferences

    val bookReaderPreferences: Flow<BookReaderPreferences>
        get() = preferencesStore.bookReaderPreferences

    val imageReaderPreferences: Flow<ImageReaderPreferences>
        get() = preferencesStore.imageReaderPreferences

    companion object {
        const val ONLINE_WORK_PREFIX = "online-"
    }
}
