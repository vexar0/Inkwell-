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
        HighlightEntity::class,
        ReadingGoalEntity::class,
        GoalMilestoneEntity::class,
        ReadingProgressLogEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class InkwellDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun profileDao(): ProfileDao
    abstract fun readingGoalDao(): ReadingGoalDao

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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Paperback edition sync & cached EPUB word count on books
                db.execSQL("ALTER TABLE `books` ADD COLUMN `printPageCount` INTEGER")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `printEditionLabel` TEXT")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `printEditionIsbn` TEXT")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `estimatedWordCount` INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reading_goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `profileId` INTEGER NOT NULL,
                        `bookId` INTEGER,
                        `title` TEXT NOT NULL,
                        `goalType` TEXT NOT NULL,
                        `targetUnit` TEXT NOT NULL,
                        `targetValue` INTEGER NOT NULL,
                        `startBaselineValue` INTEGER NOT NULL,
                        `startDateEpochDay` INTEGER NOT NULL,
                        `dueDateEpochDay` INTEGER,
                        `intervalType` TEXT NOT NULL,
                        `intervalCount` INTEGER NOT NULL,
                        `intervalSpanDays` INTEGER NOT NULL,
                        `activeWeekdaysMask` INTEGER NOT NULL,
                        `rebalancePolicy` TEXT NOT NULL,
                        `manualBooksOffset` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `completedAt` INTEGER,
                        FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reading_goals_profileId` ON `reading_goals` (`profileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reading_goals_bookId` ON `reading_goals` (`bookId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `goal_milestones` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `goalId` INTEGER NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `label` TEXT NOT NULL,
                        `targetUnit` TEXT NOT NULL,
                        `targetValue` INTEGER NOT NULL,
                        `dueDateEpochDay` INTEGER NOT NULL,
                        `completedAt` INTEGER,
                        FOREIGN KEY(`goalId`) REFERENCES `reading_goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_milestones_goalId` ON `goal_milestones` (`goalId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reading_progress_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `profileId` INTEGER NOT NULL,
                        `bookId` INTEGER NOT NULL,
                        `dateEpochDay` INTEGER NOT NULL,
                        `pagesReadDelta` INTEGER NOT NULL,
                        `chaptersCompletedDelta` INTEGER NOT NULL,
                        `endPageNumber` INTEGER NOT NULL,
                        `endChapterIndex` INTEGER NOT NULL,
                        `endProgressPercent` REAL NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_reading_progress_logs_profileId_bookId_dateEpochDay` ON `reading_progress_logs` (`profileId`, `bookId`, `dateEpochDay`)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reading_progress_logs_profileId` ON `reading_progress_logs` (`profileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reading_progress_logs_dateEpochDay` ON `reading_progress_logs` (`dateEpochDay`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `chapterWordCountsCsv` TEXT")
                db.execSQL("ALTER TABLE `reading_goals` ADD COLUMN `baselinePagesToday` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `reading_goals` ADD COLUMN `baselineChaptersToday` INTEGER NOT NULL DEFAULT 0")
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
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .addCallback(SEED_DEFAULT_PROFILE_CALLBACK)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
