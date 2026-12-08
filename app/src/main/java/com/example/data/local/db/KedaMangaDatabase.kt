package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        LibrarySourceEntity::class,
        MangaItemEntity::class,
        MangaPreferenceEntity::class,
        BookshelfNodeEntity::class
    ],
    version = 5,
    exportSchema = false
)
@TypeConverters(MangaTypeConverters::class)
abstract class KedaMangaDatabase : RoomDatabase() {
    abstract fun librarySourceDao(): LibrarySourceDao
    abstract fun mangaItemDao(): MangaItemDao
    abstract fun mangaPreferenceDao(): MangaPreferenceDao
    abstract fun bookshelfNodeDao(): BookshelfNodeDao

    fun compactDatabase() {
        runCatching {
            openHelper.writableDatabase.apply {
                query("PRAGMA wal_checkpoint(TRUNCATE)").close()
                execSQL("VACUUM")
            }
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: KedaMangaDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE manga_preferences ADD COLUMN pdfRenderQuality TEXT NOT NULL DEFAULT 'HD_CRISP'"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE library_sources ADD COLUMN trustSelfSignedCert INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE library_sources ADD COLUMN showInBookshelf INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS bookshelf_nodes (
                        id TEXT NOT NULL PRIMARY KEY,
                        sourceId TEXT NOT NULL,
                        parentPath TEXT NOT NULL,
                        pathOrUrl TEXT NOT NULL,
                        name TEXT NOT NULL,
                        nodeKind TEXT NOT NULL,
                        format TEXT NOT NULL,
                        sizeBytes INTEGER NOT NULL,
                        totalPages INTEGER NOT NULL,
                        childCountHint INTEGER NOT NULL,
                        linkedMangaId TEXT,
                        coverPath TEXT
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE manga_preferences ADD COLUMN plainScaleAlgorithm TEXT NOT NULL DEFAULT 'LANCZOS3'"
                )
                db.execSQL(
                    "ALTER TABLE manga_preferences ADD COLUMN waifu2xPreset TEXT NOT NULL DEFAULT 'MANGA_2X_NOISE1'"
                )
                db.execSQL(
                    "ALTER TABLE manga_preferences ADD COLUMN anime4kThinLines INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE manga_preferences ADD COLUMN anime4kDarkenLines INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        fun getInstance(context: Context): KedaMangaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KedaMangaDatabase::class.java,
                    "keda_manga_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
