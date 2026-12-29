package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {

    @Query(
        """
        SELECT p.*, COUNT(b.id) AS bookCount
        FROM user_profiles p
        LEFT JOIN books b ON b.profileId = p.id
        GROUP BY p.id
        ORDER BY p.id ASC
        """
    )
    fun observeProfilesWithCounts(): Flow<List<ProfileWithBookCount>>

    @Query("SELECT * FROM user_profiles ORDER BY id ASC")
    fun observeAllProfiles(): Flow<List<UserProfileEntity>>

    @Query("SELECT * FROM user_profiles ORDER BY id ASC")
    suspend fun getAllProfiles(): List<UserProfileEntity>

    @Query("SELECT * FROM user_profiles WHERE id = :profileId LIMIT 1")
    fun observeProfileById(profileId: Long): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE id = :profileId LIMIT 1")
    suspend fun getProfileById(profileId: Long): UserProfileEntity?

    @Query("SELECT COUNT(*) FROM user_profiles")
    suspend fun getProfileCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: UserProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: UserProfileEntity)

    @Query("UPDATE user_profiles SET lastActiveAt = :timestamp WHERE id = :profileId")
    suspend fun touchLastActive(profileId: Long, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM user_profiles WHERE id = :profileId")
    suspend fun deleteProfileById(profileId: Long)
}
