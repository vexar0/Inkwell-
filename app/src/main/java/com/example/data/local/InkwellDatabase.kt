package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        BookEntity::class,
        BookmarkEntity::class,
        HighlightEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class InkwellDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun profileDao(): ProfileDao

    companion object {
        const val DEFAULT_PROFILE_ID = 1L

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `user_profiles` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `avatarIconIndex` INTEGER NOT NULL,
                        `avatarColorIndex` INTEGER NOT NULL,
                        `pinHash` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `lastActiveAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `user_profiles`
                    (`id`, `name`, `avatarIconIndex`, `avatarColorIndex`, `pinHash`, `createdAt`, `lastActiveAt`)
                    VALUES (1, 'Reader 1', 0, 0, NULL, $now, $now)
                    """.trimIndent()
                )
                db.execSQL(
                    "ALTER TABLE `books` ADD COLUMN `profileId` INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_books_profileId` ON `books` (`profileId`)"
                )
            }
        }

        private val SEED_DEFAULT_PROFILE_CALLBACK = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `user_profiles`
                    (`id`, `name`, `avatarIconIndex`, `avatarColorIndex`, `pinHash`, `createdAt`, `lastActiveAt`)
                    VALUES (1, 'Reader 1', 0, 0, NULL, $now, $now)
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: InkwellDatabase? = null

        fun getInstance(context: Context): InkwellDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    InkwellDatabase::class.java,
                    "inkwell_library.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(SEED_DEFAULT_PROFILE_CALLBACK)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
