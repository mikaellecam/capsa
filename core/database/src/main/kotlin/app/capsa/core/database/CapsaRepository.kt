package app.capsa.core.database

import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.ImageReaderPreferences
import app.capsa.core.model.ThemePreferences
import kotlinx.coroutines.flow.Flow

class CapsaRepository(
    database: CapsaDatabase,
    val preferencesStore: ThemePreferencesStore,
) : WorkRepository by RoomWorkRepository(database),
    ReaderContentRepository by RoomReaderContentRepository(database),
    StoredFileRepository by RoomStoredFileRepository(database),
    CollectionBackupRepository by RoomCollectionBackupRepository(database) {

    val themePreferences: Flow<ThemePreferences>
        get() = preferencesStore.themePreferences

    val bookReaderPreferences: Flow<BookReaderPreferences>
        get() = preferencesStore.bookReaderPreferences

    val imageReaderPreferences: Flow<ImageReaderPreferences>
        get() = preferencesStore.imageReaderPreferences
}
