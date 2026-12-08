package app.capsa.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WorkEntity::class,
        WorkSourceEntity::class,
        ChapterEntity::class,
        AnnotationEntity::class,
        CollectionEntity::class,
        CollectionEntryEntity::class,
        ReadingSessionEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class CapsaDatabase : RoomDatabase() {
    abstract fun workDao(): WorkDao
    abstract fun wishlistDao(): WishlistDao
    abstract fun workSourceDao(): WorkSourceDao
    abstract fun chapterDao(): ChapterDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun collectionDao(): CollectionDao
    abstract fun readingSessionDao(): ReadingSessionDao

    companion object {
        const val DATABASE_NAME: String = "capsa.db"

        fun create(context: Context): CapsaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CapsaDatabase::class.java,
                DATABASE_NAME,
            ).build()
    }
}
