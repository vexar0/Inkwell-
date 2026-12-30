package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.PreferencesRepository
import com.example.data.remote.ApkDownloadResult
import com.example.data.remote.GitHubReleaseInfo
import com.example.data.remote.GitHubUpdateRepository
import com.example.data.remote.UpdateCheckResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(
        val progress: Float,
        val bytesRead: Long,
        val totalBytes: Long
    ) : ApkDownloadState

    data class ReadyToInstall(val apkFile: File) : ApkDownloadState
    data class Error(val message: String) : ApkDownloadState
}

data class UpdateUiState(
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val isChecking: Boolean = false,
    val lastResult: UpdateCheckResult? = null,
    val downloadState: ApkDownloadState = ApkDownloadState.Idle,
    val autoCheckOnLaunch: Boolean = true,
    val skippedVersionTag: String = "",
    val bannerDismissedForSession: Boolean = false,
    val showUpdateSheet: Boolean = false
) {
    val availableRelease: GitHubReleaseInfo?
        get() = (lastResult as? UpdateCheckResult.UpdateAvailable)?.release

    val shouldShowBanner: Boolean
        get() {
            val rel = availableRelease ?: return false
            if (bannerDismissedForSession) return false
            return !rel.tagName.equals(skippedVersionTag, ignoreCase = true)
        }
}

class UpdateViewModel(
    private val updateRepository: GitHubUpdateRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val checkingFlow = MutableStateFlow(false)
    private val resultFlow = MutableStateFlow<UpdateCheckResult?>(null)
    private val downloadStateFlow = MutableStateFlow<ApkDownloadState>(ApkDownloadState.Idle)
    private val sessionDismissedFlow = MutableStateFlow(false)
    private val showSheetFlow = MutableStateFlow(false)
    private var hasRunAutoCheck = false
    private var downloadJob: Job? = null

    val uiState: StateFlow<UpdateUiState> = combine(
        preferencesRepository.preferencesFlow.map { it.updates }.distinctUntilChanged(),
        combine(checkingFlow, resultFlow, downloadStateFlow) { chk, res, dl -> Triple(chk, res, dl) },
        combine(sessionDismissedFlow, showSheetFlow) { dismissed, sheet -> dismissed to sheet }
    ) { updatePrefs, (checking, result, dlState), (dismissed, showSheet) ->
        UpdateUiState(
            currentVersion = BuildConfig.VERSION_NAME,
            isChecking = checking,
            lastResult = result,
            downloadState = dlState,
            autoCheckOnLaunch = updatePrefs.autoCheckOnLaunch,
            skippedVersionTag = updatePrefs.skippedVersionTag,
            bannerDismissedForSession = dismissed,
            showUpdateSheet = showSheet
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UpdateUiState())

    init {
        viewModelScope.launch {
            var lastProfileId: Long? = null
            preferencesRepository.activeProfileIdFlow.distinctUntilChanged().collect { pid ->
                if (lastProfileId != null && lastProfileId != pid) {
                    sessionDismissedFlow.value = false
                    showSheetFlow.value = false
                }
                lastProfileId = pid
            }
        }
    }

    fun runAutoCheckIfEnabled() {
        if (hasRunAutoCheck) return
        hasRunAutoCheck = true
        viewModelScope.launch {
            val autoEnabled = preferencesRepository.preferencesFlow.first().updates.autoCheckOnLaunch
            if (autoEnabled) {
                checkForUpdates(userInitiated = false)
            }
        }
    }

    fun checkForUpdates(userInitiated: Boolean = true) {
        if (checkingFlow.value) return
        viewModelScope.launch {
            checkingFlow.value = true
            val result = updateRepository.checkForUpdates(BuildConfig.VERSION_NAME)
            resultFlow.value = result
            checkingFlow.value = false

            if (result is UpdateCheckResult.UpdateAvailable) {
                val cachedApk = updateRepository.getExistingDownloadedApk(result.release)
                if (cachedApk != null && downloadStateFlow.value !is ApkDownloadState.Downloading) {
                    downloadStateFlow.value = ApkDownloadState.ReadyToInstall(cachedApk)
                }
            }

            if (userInitiated) {
                sessionDismissedFlow.value = false
                if (result is UpdateCheckResult.UpdateAvailable) {
                    showSheetFlow.value = true
                }
            }
        }
    }

    fun startApkDownload() {
        val release = (resultFlow.value as? UpdateCheckResult.UpdateAvailable)?.release ?: return
        if (downloadStateFlow.value is ApkDownloadState.Downloading) return

        val cached = updateRepository.getExistingDownloadedApk(release)
        if (cached != null) {
            downloadStateFlow.value = ApkDownloadState.ReadyToInstall(cached)
            return
        }

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            downloadStateFlow.value = ApkDownloadState.Downloading(
                progress = 0f,
                bytesRead = 0L,
                totalBytes = release.apkAssetSizeBytes
            )
            when (
                val res = updateRepository.downloadApk(release) { progress, read, total ->
                    downloadStateFlow.value = ApkDownloadState.Downloading(
                        progress = progress,
                        bytesRead = read,
                        totalBytes = total
                    )
                }
            ) {
                is ApkDownloadResult.Success -> {
                    downloadStateFlow.value = ApkDownloadState.ReadyToInstall(res.apkFile)
                }
                is ApkDownloadResult.Error -> {
                    downloadStateFlow.value = ApkDownloadState.Error(res.message)
                }
            }
        }
    }

    fun cancelApkDownload() {
        downloadJob?.cancel()
        downloadJob = null
        downloadStateFlow.value = ApkDownloadState.Idle
    }

    fun openUpdateSheet() {
        showSheetFlow.value = true
    }

    fun dismissUpdateSheet() {
        showSheetFlow.value = false
    }

    fun dismissBannerForSession() {
        sessionDismissedFlow.value = true
        showSheetFlow.value = false
    }

    fun skipVersion(tag: String) {
        viewModelScope.launch {
            preferencesRepository.setSkippedUpdateTag(tag)
            sessionDismissedFlow.value = true
            showSheetFlow.value = false
        }
    }

    fun setAutoCheckOnLaunch(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoCheckUpdates(enabled)
        }
    }
}
