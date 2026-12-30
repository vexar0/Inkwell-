package com.example.data

import com.example.data.local.InkwellDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.ProfileDao
import com.example.data.local.ProfilePinHasher
import com.example.data.local.ProfileWithBookCount
import com.example.data.local.UserProfileEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class ProfileRepository(
    private val profileDao: ProfileDao,
    private val libraryRepository: LibraryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val onProfileSelected: suspend (Long) -> Unit = {},
    private val onProfileDeleted: suspend (Long) -> Unit = {}
) {
    val profilesWithCounts: Flow<List<ProfileWithBookCount>> = profileDao.observeProfilesWithCounts()
    val activeProfileId: Flow<Long> = preferencesRepository.activeProfileIdFlow
    val askProfileOnLaunch: Flow<Boolean> = preferencesRepository.askProfileOnLaunchFlow

    suspend fun ensureDefaultProfileExists(): UserProfileEntity {
        val existing = profileDao.getAllProfiles()
        if (existing.isNotEmpty()) {
            val currentActiveId = preferencesRepository.activeProfileIdFlow.first()
            val active = existing.firstOrNull { it.id == currentActiveId } ?: existing.first()
            if (active.id != currentActiveId) {
                preferencesRepository.setActiveProfileId(active.id)
            }
            return active
        }
        val now = System.currentTimeMillis()
        val defaultProfile = UserProfileEntity(
            id = InkwellDatabase.DEFAULT_PROFILE_ID,
            name = "Reader 1",
            avatarIconIndex = 0,
            avatarColorIndex = 0,
            pinHash = null,
            createdAt = now,
            lastActiveAt = now
        )
        val insertedId = profileDao.insertProfile(defaultProfile)
        preferencesRepository.setActiveProfileId(insertedId)
        return defaultProfile.copy(id = insertedId)
    }

    suspend fun createProfile(
        name: String,
        avatarIconIndex: Int,
        avatarColorIndex: Int,
        pin: String? = null
    ): Result<UserProfileEntity> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a profile name."))
        }
        val cleanPin = pin?.trim().orEmpty()
        if (cleanPin.isNotEmpty() && (cleanPin.length != 4 || !cleanPin.all { it.isDigit() })) {
            return Result.failure(IllegalArgumentException("Profile PIN must be 4 digits."))
        }

        val now = System.currentTimeMillis()
        val hash = if (cleanPin.isNotEmpty()) ProfilePinHasher.hashPin(cleanPin, now) else null
        val entity = UserProfileEntity(
            name = trimmed.take(24),
            avatarIconIndex = avatarIconIndex.coerceIn(0, 7),
            avatarColorIndex = avatarColorIndex.coerceIn(0, 5),
            pinHash = hash,
            createdAt = now,
            lastActiveAt = now
        )
        val id = profileDao.insertProfile(entity)
        return Result.success(entity.copy(id = id))
    }

    suspend fun updateProfile(
        profile: UserProfileEntity,
        newName: String,
        newAvatarIconIndex: Int,
        newAvatarColorIndex: Int,
        pinUpdate: PinUpdate = PinUpdate.KeepExisting
    ): Result<UserProfileEntity> {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a profile name."))
        }
        val nextHash = when (pinUpdate) {
            PinUpdate.KeepExisting -> profile.pinHash
            PinUpdate.Remove -> null
            is PinUpdate.SetNew -> {
                val clean = pinUpdate.pin.trim()
                if (clean.length != 4 || !clean.all { it.isDigit() }) {
                    return Result.failure(IllegalArgumentException("Profile PIN must be 4 digits."))
                }
                ProfilePinHasher.hashPin(clean, profile.createdAt)
            }
        }
        val updated = profile.copy(
            name = trimmed.take(24),
            avatarIconIndex = newAvatarIconIndex.coerceIn(0, 7),
            avatarColorIndex = newAvatarColorIndex.coerceIn(0, 5),
            pinHash = nextHash
        )
        profileDao.updateProfile(updated)
        return Result.success(updated)
    }

    fun verifyPin(profile: UserProfileEntity, enteredPin: String): Boolean {
        return ProfilePinHasher.verifyPin(enteredPin, profile.createdAt, profile.pinHash)
    }

    suspend fun selectProfile(profileId: Long) {
        profileDao.touchLastActive(profileId)
        preferencesRepository.setActiveProfileId(profileId)
        onProfileSelected(profileId)
    }

    suspend fun setAskProfileOnLaunch(ask: Boolean) {
        preferencesRepository.setAskProfileOnLaunch(ask)
    }

    /**
     * Deletes a profile along with its private books, goals, logs, bookmarks, highlights, and preferences.
     * Shared Z-Library EAPI credentials remain untouched.
     */
    suspend fun deleteProfile(profileId: Long): Result<Long> {
        val all = profileDao.getAllProfiles()
        if (all.size <= 1) {
            return Result.failure(IllegalStateException("At least one reader profile is required."))
        }
        onProfileDeleted(profileId)
        libraryRepository.deleteAllBooksForProfile(profileId)
        preferencesRepository.clearPreferencesForProfile(profileId)
        profileDao.deleteProfileById(profileId)

        val remaining = profileDao.getAllProfiles()
        val activeId = preferencesRepository.activeProfileIdFlow.first()
        val nextActive = if (activeId == profileId) {
            remaining.first().id.also {
                preferencesRepository.setActiveProfileId(it)
                profileDao.touchLastActive(it)
                onProfileSelected(it)
            }
        } else {
            activeId
        }
        return Result.success(nextActive)
    }
}

sealed interface PinUpdate {
    data object KeepExisting : PinUpdate
    data object Remove : PinUpdate
    data class SetNew(val pin: String) : PinUpdate
}
