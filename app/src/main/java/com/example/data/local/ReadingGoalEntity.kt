package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class ReadingGoalType(
    val label: String,
    val shortLabel: String,
    val isAcademic: Boolean,
    val requiresBook: Boolean
) {
    DAILY_PAGES_ANY("Pages of Any Book", "Daily Pages", false, false),
    DAILY_PAGES_BOOK("Pages of Specific Book", "Book Daily", false, true),
    ANNUAL_BOOKS("Books This Year", "Annual Books", false, false),
    BOOK_TARGET_BY_DATE("Page / Chapter by Date", "Checkpoint", true, true),
    BOOK_MEETING_SCHEDULE("Multi-Meeting Syllabus", "Syllabus", true, true),
    FINISH_BOOK_BY_DATE("Finish Book by Date", "Finish By", true, true);

    companion object {
        fun fromName(raw: String?): ReadingGoalType =
            runCatching { valueOf(raw.orEmpty()) }.getOrDefault(DAILY_PAGES_ANY)
    }
}

enum class GoalTargetUnit(val label: String, val shortPlural: String, val shortSingular: String) {
    PAGES("Pages", "pg", "pg"),
    CHAPTERS("Chapters", "ch", "ch"),
    BOOKS("Books", "books", "book");

    companion object {
        fun fromName(raw: String?): GoalTargetUnit =
            runCatching { valueOf(raw.orEmpty()) }.getOrDefault(PAGES)
    }
}

enum class ReadingIntervalType(val label: String) {
    TIMES_PER_DAY("Times per day"),
    TIMES_EVERY_N_DAYS("Times every N days"),
    TIMES_PER_WEEK("Times per week");

    companion object {
        fun fromName(raw: String?): ReadingIntervalType =
            runCatching { valueOf(raw.orEmpty()) }.getOrDefault(TIMES_PER_DAY)
    }
}

enum class PaceRebalancePolicy(val label: String, val description: String) {
    REBALANCE_REMAINING(
        "Rebalance Remaining Days",
        "Spread missed or extra pages smoothly across remaining scheduled reading days"
    ),
    ROLL_TO_NEXT_SESSION(
        "Roll Over to Next Session",
        "Carry missed pages directly onto your next scheduled reading session"
    ),
    SHIFT_DEADLINE_FORWARD(
        "Shift Target Dates",
        "Keep your daily pace fixed and project deadlines forward or earlier"
    );

    companion object {
        fun fromName(raw: String?): PaceRebalancePolicy =
            runCatching { valueOf(raw.orEmpty()) }.getOrDefault(REBALANCE_REMAINING)
    }
}

@Entity(
    tableName = "reading_goals",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("profileId"), Index("bookId")]
)
data class ReadingGoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val profileId: Long = InkwellDatabase.DEFAULT_PROFILE_ID,
    val bookId: Long? = null,
    val title: String,
    val goalType: String = ReadingGoalType.DAILY_PAGES_ANY.name,
    val targetUnit: String = GoalTargetUnit.PAGES.name,
    val targetValue: Int = 25,
    val startBaselineValue: Int = 0,
    val baselinePagesToday: Int = 0,
    val baselineChaptersToday: Int = 0,
    val startDateEpochDay: Long = 0L,
    val dueDateEpochDay: Long? = null,
    val intervalType: String = ReadingIntervalType.TIMES_PER_DAY.name,
    val intervalCount: Int = 1,
    val intervalSpanDays: Int = 1,
    val activeWeekdaysMask: Int = 0b1111111, // bit 0=Mon .. bit 6=Sun
    val rebalancePolicy: String = PaceRebalancePolicy.REBALANCE_REMAINING.name,
    val manualBooksOffset: Int = 0,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
) {
    val typeEnum: ReadingGoalType get() = ReadingGoalType.fromName(goalType)
    val unitEnum: GoalTargetUnit get() = GoalTargetUnit.fromName(targetUnit)
    val intervalEnum: ReadingIntervalType get() = ReadingIntervalType.fromName(intervalType)
    val policyEnum: PaceRebalancePolicy get() = PaceRebalancePolicy.fromName(rebalancePolicy)
}

@Entity(
    tableName = "goal_milestones",
    foreignKeys = [
        ForeignKey(
            entity = ReadingGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("goalId")]
)
data class GoalMilestoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val goalId: Long,
    val orderIndex: Int,
    val label: String,
    val targetUnit: String = GoalTargetUnit.PAGES.name,
    val targetValue: Int,
    val dueDateEpochDay: Long,
    val completedAt: Long? = null
) {
    val unitEnum: GoalTargetUnit get() = GoalTargetUnit.fromName(targetUnit)
}

data class ReadingGoalWithMilestones(
    @Embedded val goal: ReadingGoalEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "goalId"
    )
    val milestones: List<GoalMilestoneEntity>
) {
    val sortedMilestones: List<GoalMilestoneEntity>
        get() = milestones.sortedWith(compareBy<GoalMilestoneEntity> { it.dueDateEpochDay }.thenBy { it.orderIndex })
}

@Entity(
    tableName = "reading_progress_logs",
    indices = [
        Index(value = ["profileId", "bookId", "dateEpochDay"], unique = true),
        Index("profileId"),
        Index("dateEpochDay")
    ]
)
data class ReadingProgressLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val profileId: Long = InkwellDatabase.DEFAULT_PROFILE_ID,
    val bookId: Long,
    val dateEpochDay: Long,
    val pagesReadDelta: Int = 0,
    val chaptersCompletedDelta: Int = 0,
    val endPageNumber: Int = 0,
    val endChapterIndex: Int = 0,
    val endProgressPercent: Float = 0f,
    val updatedAt: Long = System.currentTimeMillis()
)
