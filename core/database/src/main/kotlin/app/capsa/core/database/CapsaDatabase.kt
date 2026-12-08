package app.capsa.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
    version = 2,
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

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE collections ADD COLUMN parentCollectionId TEXT DEFAULT NULL")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_collections_parentCollectionId " +
                        "ON collections(parentCollectionId)",
                )
            }
        }

        fun create(context: Context): CapsaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CapsaDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
