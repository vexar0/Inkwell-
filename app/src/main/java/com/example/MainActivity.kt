package com.example

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.UserProfileEntity
import com.example.di.AppContainer
import com.example.ui.components.EInkFullRefreshOverlay
import com.example.ui.screens.ButtonsScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.GitHubReleaseUpdateSheet
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ProfileAvatarTile
import com.example.ui.screens.ProfileEditorSheet
import com.example.ui.screens.ProfilePickerScreen
import com.example.ui.screens.ProfilePinDialog
import com.example.ui.screens.QuickProfileSwitcherSheet
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.InkwellTheme
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.viewmodel.DiscoverViewModel
import com.example.ui.viewmodel.InkwellViewModelFactory
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.ProfileUiState
import com.example.ui.viewmodel.ProfileViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.UpdateUiState
import com.example.ui.viewmodel.UpdateViewModel

private enum class InkwellTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    LIBRARY("library", R.string.nav_library, Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Filled.MenuBook),
    DISCOVER("discover", R.string.nav_discover, Icons.Filled.TravelExplore, Icons.Outlined.TravelExplore),
    BUTTONS("buttons", R.string.nav_buttons, Icons.Filled.Gamepad, Icons.Outlined.Gamepad),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {

    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        container = AppContainer(applicationContext)
        enableEdgeToEdge()

        setContent {
            InkwellAppRoot(container = container)
        }
    }

    /**
     * Intercepts physical Volume Up/Down, Boox Palma 2 Pro Left Smart Button,
     * and external Bluetooth page-turner KeyEvents before Android volume HUD handles them.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::container.isInitialized && container.hardwareKeyController.onDispatchKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
private fun InkwellAppRoot(container: AppContainer) {
    val factory = remember(container) { InkwellViewModelFactory(container) }
    val profileViewModel: ProfileViewModel = viewModel(factory = factory)
    val updateViewModel: UpdateViewModel = viewModel(factory = factory)
    val libraryViewModel: LibraryViewModel = viewModel(factory = factory)
    val discoverViewModel: DiscoverViewModel = viewModel(factory = factory)
    val settingsViewModel: SettingsViewModel = viewModel(factory = factory)

    val profileState by profileViewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()
    val prefs by settingsViewModel.preferences.collectAsStateWithLifecycle()

    // Keep HardwareKeyController synchronized with the active profile's button mappings
    LaunchedEffect(prefs.buttons) {
        container.hardwareKeyController.currentSettings = prefs.buttons
    }

    // Automatically check GitHub Releases once per session after profile is ready
    LaunchedEffect(profileState.isReady) {
        if (profileState.isReady) {
            updateViewModel.runAutoCheckIfEnabled()
        }
    }

    var currentTab by remember { mutableStateOf(InkwellTab.LIBRARY) }
    var activeBookId by remember { mutableStateOf<Long?>(null) }
    var refreshTriggerToken by remember { mutableIntStateOf(0) }

    // Multi-user UI overlays
    var gateStartInManageMode by remember { mutableStateOf(false) }
    var hasEnteredSession by remember { mutableStateOf(false) }
    var showQuickSwitcher by remember { mutableStateOf(false) }
    var showQuickCreateSheet by remember { mutableStateOf(false) }
    var quickEditProfile by remember { mutableStateOf<UserProfileEntity?>(null) }
    var quickPinPromptProfile by remember { mutableStateOf<UserProfileEntity?>(null) }

    // Close open book cleanly if active profile changes
    LaunchedEffect(prefs.activeProfileId) {
        activeBookId = null
    }

    BackHandler(enabled = !profileState.showProfileGate && activeBookId == null && currentTab != InkwellTab.LIBRARY) {
        currentTab = InkwellTab.LIBRARY
    }

    InkwellTheme(themeMode = prefs.display.themeMode) {
        val inkColors = LocalInkwellColors.current

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                !profileState.isReady -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                }

                profileState.showProfileGate -> {
                    val canDismissBack = hasEnteredSession && profileState.activeProfile?.isPinLocked != true
                    ProfilePickerScreen(
                        state = profileState,
                        sharedEapiSettings = prefs.zlibrary,
                        initialManageMode = gateStartInManageMode,
                        onSelectProfile = { chosen ->
                            hasEnteredSession = true
                            gateStartInManageMode = false
                            if (chosen.id != profileState.activeProfileId) {
                                activeBookId = null
                                currentTab = InkwellTab.LIBRARY
                            }
                            profileViewModel.selectProfile(chosen)
                        },
                        onVerifyPin = profileViewModel::verifyPin,
                        onCreateProfile = { name, iconIdx, colorIdx, pin ->
                            profileViewModel.createProfile(
                                name = name,
                                avatarIconIndex = iconIdx,
                                avatarColorIndex = colorIdx,
                                pin = pin,
                                selectAfterCreate = false
                            )
                        },
                        onUpdateProfile = { target, newName, iconIdx, colorIdx, pinUpdate ->
                            profileViewModel.updateProfile(target, newName, iconIdx, colorIdx, pinUpdate)
                        },
                        onDeleteProfile = { target ->
                            profileViewModel.deleteProfile(target)
                        },
                        onToggleAskOnLaunch = profileViewModel::setAskProfileOnLaunch,
                        onClearStatusMessage = profileViewModel::clearStatusMessage,
                        onBackDismiss = if (canDismissBack) {
                            {
                                gateStartInManageMode = false
                                profileViewModel.dismissProfileGate()
                            }
                        } else null
                    )
                }

                activeBookId != null -> {
                    ReaderScreen(
                        bookId = activeBookId!!,
                        libraryRepository = container.libraryRepository,
                        preferences = prefs,
                        hardwareKeyController = container.hardwareKeyController,
                        onUpdateDisplay = settingsViewModel::updateDisplay,
                        onUpdateButtons = settingsViewModel::updateButtons,
                        onTriggerRefresh = { refreshTriggerToken++ },
                        onClose = { activeBookId = null }
                    )
                }

                else -> {
                    hasEnteredSession = true
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 600.dp

                        if (useRail) {
                            Scaffold(
                                contentWindowInsets = WindowInsets.safeDrawing,
                                containerColor = MaterialTheme.colorScheme.background
                            ) { innerPadding ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    NavigationRail(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        header = {
                                            profileState.activeProfile?.let { active ->
                                                IconButton(
                                                    onClick = { showQuickSwitcher = true },
                                                    modifier = Modifier.testTag("rail_profile_switcher")
                                                ) {
                                                    ProfileAvatarTile(
                                                        name = active.name,
                                                        iconIndex = active.avatarIconIndex,
                                                        colorIndex = active.avatarColorIndex,
                                                        size = 34.dp,
                                                        isLocked = active.isPinLocked,
                                                        isActiveHighlight = true
                                                    )
                                                }
                                                Spacer(Modifier.height(6.dp))
                                            }
                                        }
                                    ) {
                                        InkwellTab.entries.forEach { tab ->
                                            val selected = currentTab == tab
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { currentTab = tab },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = stringResource(tab.labelRes)
                                                    )
                                                },
                                                label = { Text(stringResource(tab.labelRes)) },
                                                modifier = Modifier.testTag("nav_${tab.route}")
                                            )
                                        }
                                    }
                                    VerticalDivider(color = inkColors.borderSubtle)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        contentAlignment = Alignment.TopCenter
                                    ) {
                                        Box(modifier = Modifier.widthIn(max = 720.dp)) {
                                            MainTabContent(
                                                currentTab = currentTab,
                                                profileState = profileState,
                                                updateState = updateState,
                                                libraryViewModel = libraryViewModel,
                                                discoverViewModel = discoverViewModel,
                                                settingsViewModel = settingsViewModel,
                                                updateViewModel = updateViewModel,
                                                container = container,
                                                prefs = prefs,
                                                onOpenBook = { activeBookId = it },
                                                onSwitchTab = { currentTab = it },
                                                onTriggerRefresh = { refreshTriggerToken++ },
                                                onOpenQuickSwitcher = { showQuickSwitcher = true },
                                                onOpenProfileGate = { manageMode ->
                                                    gateStartInManageMode = manageMode
                                                    profileViewModel.openProfileGate()
                                                },
                                                onEditActiveProfile = {
                                                    quickEditProfile = profileState.activeProfile
                                                },
                                                onToggleAskOnLaunch = profileViewModel::setAskProfileOnLaunch
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Scaffold(
                                contentWindowInsets = WindowInsets.safeDrawing,
                                containerColor = MaterialTheme.colorScheme.background,
                                bottomBar = {
                                    Column {
                                        HorizontalDivider(color = inkColors.borderStrong, thickness = 1.dp)
                                        NavigationBar(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            tonalElevation = 0.dp,
                                            windowInsets = WindowInsets.navigationBars
                                        ) {
                                            InkwellTab.entries.forEach { tab ->
                                                val selected = currentTab == tab
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = { currentTab = tab },
                                                    icon = {
                                                        Icon(
                                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                            contentDescription = stringResource(tab.labelRes)
                                                        )
                                                    },
                                                    label = {
                                                        Text(
                                                            text = stringResource(tab.labelRes),
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    },
                                                    colors = NavigationBarItemDefaults.colors(
                                                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                                        indicatorColor = MaterialTheme.colorScheme.primary,
                                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                    ),
                                                    modifier = Modifier.testTag("nav_${tab.route}")
                                                )
                                            }
                                        }
                                    }
                                }
                            ) { innerPadding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    MainTabContent(
                                        currentTab = currentTab,
                                        profileState = profileState,
                                        updateState = updateState,
                                        libraryViewModel = libraryViewModel,
                                        discoverViewModel = discoverViewModel,
                                        settingsViewModel = settingsViewModel,
                                        updateViewModel = updateViewModel,
                                        container = container,
                                        prefs = prefs,
                                        onOpenBook = { activeBookId = it },
                                        onSwitchTab = { currentTab = it },
                                        onTriggerRefresh = { refreshTriggerToken++ },
                                        onOpenQuickSwitcher = { showQuickSwitcher = true },
                                        onOpenProfileGate = { manageMode ->
                                            gateStartInManageMode = manageMode
                                            profileViewModel.openProfileGate()
                                        },
                                        onEditActiveProfile = {
                                            quickEditProfile = profileState.activeProfile
                                        },
                                        onToggleAskOnLaunch = profileViewModel::setAskProfileOnLaunch
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Netflix-style Profile Switcher Sheet
            if (showQuickSwitcher) {
                QuickProfileSwitcherSheet(
                    profiles = profileState.profiles,
                    activeProfileId = profileState.activeProfileId,
                    onSelectProfile = { chosen ->
                        showQuickSwitcher = false
                        if (chosen.id == profileState.activeProfileId) return@QuickProfileSwitcherSheet
                        if (chosen.isPinLocked) {
                            quickPinPromptProfile = chosen
                        } else {
                            activeBookId = null
                            currentTab = InkwellTab.LIBRARY
                            profileViewModel.selectProfile(chosen)
                        }
                    },
                    onAddProfile = { showQuickCreateSheet = true },
                    onManageProfiles = {
                        gateStartInManageMode = true
                        profileViewModel.openProfileGate()
                    },
                    onDismiss = { showQuickSwitcher = false }
                )
            }

            // Quick Create Profile Sheet
            if (showQuickCreateSheet) {
                ProfileEditorSheet(
                    existingProfile = null,
                    canDelete = false,
                    onSaveCreate = { name, iconIdx, colorIdx, pin ->
                        profileViewModel.createProfile(
                            name = name,
                            avatarIconIndex = iconIdx,
                            avatarColorIndex = colorIdx,
                            pin = pin,
                            selectAfterCreate = true
                        )
                        currentTab = InkwellTab.LIBRARY
                        showQuickCreateSheet = false
                    },
                    onSaveEdit = { _, _, _, _ -> },
                    onDismiss = { showQuickCreateSheet = false }
                )
            }

            // Quick Edit Active Profile Sheet (from Settings)
            quickEditProfile?.let { target ->
                ProfileEditorSheet(
                    existingProfile = target,
                    canDelete = profileState.profiles.size > 1,
                    onSaveCreate = { _, _, _, _ -> },
                    onSaveEdit = { newName, iconIdx, colorIdx, pinUpdate ->
                        profileViewModel.updateProfile(target, newName, iconIdx, colorIdx, pinUpdate)
                        quickEditProfile = null
                    },
                    onDelete = {
                        profileViewModel.deleteProfile(target)
                        quickEditProfile = null
                    },
                    onDismiss = { quickEditProfile = null }
                )
            }

            // PIN Verification Prompt when switching into a locked profile from Quick Switcher
            quickPinPromptProfile?.let { lockedProfile ->
                ProfilePinDialog(
                    profile = lockedProfile,
                    onVerifyPin = { pin -> profileViewModel.verifyPin(lockedProfile, pin) },
                    onUnlocked = {
                        quickPinPromptProfile = null
                        activeBookId = null
                        currentTab = InkwellTab.LIBRARY
                        profileViewModel.selectProfile(lockedProfile)
                    },
                    onDismiss = { quickPinPromptProfile = null }
                )
            }

            // GitHub Release Update Sheet with in-app APK download & Package Installer handoff
            val availableRelease = updateState.availableRelease
            if (updateState.showUpdateSheet && availableRelease != null) {
                GitHubReleaseUpdateSheet(
                    currentVersion = updateState.currentVersion,
                    release = availableRelease,
                    downloadState = updateState.downloadState,
                    onStartDownload = updateViewModel::startApkDownload,
                    onCancelDownload = updateViewModel::cancelApkDownload,
                    onSkipVersion = { updateViewModel.skipVersion(availableRelease.tagName) },
                    onDismiss = updateViewModel::dismissUpdateSheet
                )
            }

            // Global E-Ink Full-Refresh anti-ghosting pulse
            EInkFullRefreshOverlay(triggerToken = refreshTriggerToken)
        }
    }
}

@Composable
private fun MainTabContent(
    currentTab: InkwellTab,
    profileState: ProfileUiState,
    updateState: UpdateUiState,
    libraryViewModel: LibraryViewModel,
    discoverViewModel: DiscoverViewModel,
    settingsViewModel: SettingsViewModel,
    updateViewModel: UpdateViewModel,
    container: AppContainer,
    prefs: com.example.data.local.AppPreferences,
    onOpenBook: (Long) -> Unit,
    onSwitchTab: (InkwellTab) -> Unit,
    onTriggerRefresh: () -> Unit,
    onOpenQuickSwitcher: () -> Unit,
    onOpenProfileGate: (manageMode: Boolean) -> Unit,
    onEditActiveProfile: () -> Unit,
    onToggleAskOnLaunch: (Boolean) -> Unit
) {
    when (currentTab) {
        InkwellTab.LIBRARY -> LibraryScreen(
            viewModel = libraryViewModel,
            activeProfile = profileState.activeProfile,
            updateState = updateState,
            onOpenUpdateSheet = updateViewModel::openUpdateSheet,
            onDismissUpdateBanner = updateViewModel::dismissBannerForSession,
            onOpenBook = onOpenBook,
            onGoToArchive = { onSwitchTab(InkwellTab.DISCOVER) },
            onOpenProfileSwitcher = onOpenQuickSwitcher,
            onTriggerRefresh = onTriggerRefresh
        )
        InkwellTab.DISCOVER -> DiscoverScreen(
            viewModel = discoverViewModel,
            zLibrarySettings = prefs.zlibrary,
            onOpenBook = onOpenBook,
            onOpenSettings = { onSwitchTab(InkwellTab.SETTINGS) }
        )
        InkwellTab.BUTTONS -> ButtonsScreen(
            settings = prefs.buttons,
            hardwareKeyController = container.hardwareKeyController,
            activeProfileName = profileState.activeProfile?.name,
            onUpdateButtons = settingsViewModel::updateButtons
        )
        InkwellTab.SETTINGS -> SettingsScreen(
            viewModel = settingsViewModel,
            profileState = profileState,
            updateState = updateState,
            onCheckForUpdates = { updateViewModel.checkForUpdates(userInitiated = true) },
            onOpenUpdateSheet = updateViewModel::openUpdateSheet,
            onStartApkDownload = updateViewModel::startApkDownload,
            onCancelApkDownload = updateViewModel::cancelApkDownload,
            onToggleAutoCheckUpdates = updateViewModel::setAutoCheckOnLaunch,
            onSwitchProfile = { onOpenProfileGate(false) },
            onManageProfiles = { onOpenProfileGate(true) },
            onEditActiveProfile = onEditActiveProfile,
            onToggleAskOnLaunch = onToggleAskOnLaunch,
            onTriggerRefresh = onTriggerRefresh
        )
    }
}
