package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PinUpdate
import com.example.data.ProfileRepository
import com.example.data.local.InkwellDatabase
import com.example.data.local.ProfileWithBookCount
import com.example.data.local.UserProfileEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfileUiState(
    val profiles: List<ProfileWithBookCount> = emptyList(),
    val activeProfileId: Long = InkwellDatabase.DEFAULT_PROFILE_ID,
    val activeProfile: UserProfileEntity? = null,
    val activeProfileBookCount: Int = 0,
    val askProfileOnLaunch: Boolean = true,
    val showProfileGate: Boolean = true,
    val isReady: Boolean = false,
    val statusMessage: String? = null
)

class ProfileViewModel(
    private val profileRepository: ProfileRepository
) : ViewModel() {

    private val isReadyFlow = MutableStateFlow(false)
    private val showGateFlow = MutableStateFlow(true)
    private val statusMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ProfileUiState> = combine(
        profileRepository.profilesWithCounts,
        profileRepository.activeProfileId,
        profileRepository.askProfileOnLaunch,
        combine(isReadyFlow, showGateFlow, statusMessageFlow) { ready, gate, msg ->
            Triple(ready, gate, msg)
        }
    ) { profiles, activeId, askOnLaunch, (ready, showGate, msg) ->
        val activeEntry = profiles.firstOrNull { it.profile.id == activeId } ?: profiles.firstOrNull()
        ProfileUiState(
            profiles = profiles,
            activeProfileId = activeEntry?.profile?.id ?: activeId,
            activeProfile = activeEntry?.profile,
            activeProfileBookCount = activeEntry?.bookCount ?: 0,
            askProfileOnLaunch = askOnLaunch,
            showProfileGate = showGate,
            isReady = ready,
            statusMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfileUiState())

    init {
        viewModelScope.launch {
            val active = profileRepository.ensureDefaultProfileExists()
            val askOnLaunch = profileRepository.askProfileOnLaunch.first()
            // Always prompt on launch if askOnLaunch is enabled OR active profile is PIN-locked
            showGateFlow.value = askOnLaunch || active.isPinLocked
            isReadyFlow.value = true
        }
    }

    fun openProfileGate() {
        showGateFlow.value = true
    }

    fun dismissProfileGate() {
        showGateFlow.value = false
    }

    fun verifyPin(profile: UserProfileEntity, pin: String): Boolean {
        return profileRepository.verifyPin(profile, pin)
    }

    fun selectProfile(profile: UserProfileEntity, onSelected: () -> Unit = {}) {
        viewModelScope.launch {
            profileRepository.selectProfile(profile.id)
            showGateFlow.value = false
            onSelected()
        }
    }

    fun createProfile(
        name: String,
        avatarIconIndex: Int,
        avatarColorIndex: Int,
        pin: String?,
        selectAfterCreate: Boolean = false,
        onResult: (Result<UserProfileEntity>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = profileRepository.createProfile(
                name = name,
                avatarIconIndex = avatarIconIndex,
                avatarColorIndex = avatarColorIndex,
                pin = pin
            )
            res.onSuccess { created ->
                statusMessageFlow.value = "Created profile \"${created.name}\""
                if (selectAfterCreate) {
                    profileRepository.selectProfile(created.id)
                    showGateFlow.value = false
                }
            }.onFailure { err ->
                statusMessageFlow.value = err.localizedMessage ?: "Could not create profile"
            }
            onResult(res)
        }
    }

    fun updateProfile(
        profile: UserProfileEntity,
        newName: String,
        newAvatarIconIndex: Int,
        newAvatarColorIndex: Int,
        pinUpdate: PinUpdate,
        onResult: (Result<UserProfileEntity>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = profileRepository.updateProfile(
                profile = profile,
                newName = newName,
                newAvatarIconIndex = newAvatarIconIndex,
                newAvatarColorIndex = newAvatarColorIndex,
                pinUpdate = pinUpdate
            )
            res.onSuccess { updated ->
                statusMessageFlow.value = "Updated profile \"${updated.name}\""
            }.onFailure { err ->
                statusMessageFlow.value = err.localizedMessage ?: "Could not update profile"
            }
            onResult(res)
        }
    }

    fun deleteProfile(profile: UserProfileEntity, onResult: (Result<Long>) -> Unit = {}) {
        viewModelScope.launch {
            val res = profileRepository.deleteProfile(profile.id)
            res.onSuccess {
                statusMessageFlow.value = "Deleted profile \"${profile.name}\""
            }.onFailure { err ->
                statusMessageFlow.value = err.localizedMessage ?: "Cannot delete profile"
            }
            onResult(res)
        }
    }

    fun setAskProfileOnLaunch(ask: Boolean) {
        viewModelScope.launch {
            profileRepository.setAskProfileOnLaunch(ask)
        }
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }
}
