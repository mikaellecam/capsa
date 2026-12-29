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
        SyncShadowEntity::class,
        SyncStateEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class CapsaDatabase : RoomDatabase() {
    abstract fun workDao(): WorkDao
    abstract fun wishlistDao(): WishlistDao
    abstract fun workSourceDao(): WorkSourceDao
    abstract fun chapterDao(): ChapterDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun collectionDao(): CollectionDao
    abstract fun collectionEntryDao(): CollectionEntryDao
    abstract fun readingSessionDao(): ReadingSessionDao
    abstract fun syncDao(): SyncDao
    abstract fun serverCopyDao(): ServerCopyDao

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

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE works ADD COLUMN libraryOrder INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE collections ADD COLUMN sortOrder INTEGER DEFAULT NULL")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chapters ADD COLUMN firstPage INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE chapters ADD COLUMN deletedAt INTEGER DEFAULT NULL")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE work_sources ADD COLUMN contentHash TEXT DEFAULT NULL")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE works ADD COLUMN readingRound INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_shadow (kind TEXT NOT NULL, recordId TEXT NOT NULL, " +
                        "groupName TEXT NOT NULL, value TEXT NOT NULL, rev INTEGER NOT NULL, " +
                        "mustSend INTEGER NOT NULL, PRIMARY KEY(kind, recordId, groupName))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sync_state (id INTEGER NOT NULL, accountName TEXT NOT NULL, " +
                        "epoch TEXT, cursor INTEGER NOT NULL, PRIMARY KEY(id))",
                )
            }
        }

        fun create(context: Context): CapsaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CapsaDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()

        /** Same tables, never written to disk. */
        fun createInMemory(context: Context): CapsaDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, CapsaDatabase::class.java).build()
    }
}
