package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingGoalDao {

    @Transaction
    @Query("SELECT * FROM reading_goals WHERE profileId = :profileId AND isArchived = 0 ORDER BY createdAt DESC")
    fun observeActiveGoalsWithMilestones(profileId: Long): Flow<List<ReadingGoalWithMilestones>>

    @Transaction
    @Query("SELECT * FROM reading_goals WHERE profileId = :profileId AND isArchived = 0 ORDER BY createdAt DESC")
    suspend fun getActiveGoalsWithMilestones(profileId: Long): List<ReadingGoalWithMilestones>

    @Transaction
    @Query("SELECT * FROM reading_goals WHERE id = :goalId LIMIT 1")
    suspend fun getGoalWithMilestones(goalId: Long): ReadingGoalWithMilestones?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: ReadingGoalEntity): Long

    @Update
    suspend fun updateGoal(goal: ReadingGoalEntity)

    @Query("UPDATE reading_goals SET isArchived = :archived WHERE id = :goalId")
    suspend fun setGoalArchived(goalId: Long, archived: Boolean)

    @Query("UPDATE reading_goals SET completedAt = :completedAt WHERE id = :goalId")
    suspend fun setGoalCompletedAt(goalId: Long, completedAt: Long?)

    @Query("UPDATE reading_goals SET manualBooksOffset = :offset WHERE id = :goalId")
    suspend fun updateManualBooksOffset(goalId: Long, offset: Int)

    @Query("DELETE FROM reading_goals WHERE id = :goalId")
    suspend fun deleteGoalById(goalId: Long)

    @Query("DELETE FROM reading_goals WHERE profileId = :profileId")
    suspend fun deleteGoalsForProfile(profileId: Long)

    // Milestones
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMilestones(milestones: List<GoalMilestoneEntity>)

    @Query("DELETE FROM goal_milestones WHERE goalId = :goalId")
    suspend fun deleteMilestonesForGoal(goalId: Long)

    @Query("UPDATE goal_milestones SET completedAt = :completedAt WHERE id = :milestoneId")
    suspend fun setMilestoneCompletedAt(milestoneId: Long, completedAt: Long?)

    @Transaction
    suspend fun upsertGoalWithMilestones(
        goal: ReadingGoalEntity,
        milestones: List<GoalMilestoneEntity>
    ): Long {
        val goalId = insertGoal(goal)
        deleteMilestonesForGoal(goalId)
        if (milestones.isNotEmpty()) {
            insertMilestones(
                milestones.mapIndexed { index, m ->
                    m.copy(id = 0L, goalId = goalId, orderIndex = index)
                }
            )
        }
        return goalId
    }

    // Daily reading logs
    @Query("SELECT * FROM reading_progress_logs WHERE profileId = :profileId AND dateEpochDay >= :fromEpochDay ORDER BY dateEpochDay DESC")
    fun observeRecentLogs(profileId: Long, fromEpochDay: Long): Flow<List<ReadingProgressLogEntity>>

    @Query("SELECT * FROM reading_progress_logs WHERE profileId = :profileId AND dateEpochDay >= :fromEpochDay ORDER BY dateEpochDay DESC")
    suspend fun getRecentLogs(profileId: Long, fromEpochDay: Long): List<ReadingProgressLogEntity>

    @Query("SELECT * FROM reading_progress_logs WHERE profileId = :profileId AND bookId = :bookId AND dateEpochDay = :dateEpochDay LIMIT 1")
    suspend fun getLogForBookAndDay(
        profileId: Long,
        bookId: Long,
        dateEpochDay: Long
    ): ReadingProgressLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLog(log: ReadingProgressLogEntity): Long

    @Query("DELETE FROM reading_progress_logs WHERE profileId = :profileId")
    suspend fun deleteLogsForProfile(profileId: Long)
}
