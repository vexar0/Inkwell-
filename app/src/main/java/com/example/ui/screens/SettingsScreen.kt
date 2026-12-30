package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.EInkCard
import com.example.ui.theme.EInkThemeMode
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.viewmodel.ProfileUiState
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.UpdateUiState

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    profileState: ProfileUiState,
    updateState: UpdateUiState = UpdateUiState(),
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {},
    onStartApkDownload: () -> Unit = {},
    onCancelApkDownload: () -> Unit = {},
    onToggleAutoCheckUpdates: (Boolean) -> Unit = {},
    onOpenGoalsManager: () -> Unit = {},
    onSwitchProfile: () -> Unit,
    onManageProfiles: () -> Unit,
    onEditActiveProfile: () -> Unit,
    onToggleAskOnLaunch: (Boolean) -> Unit,
    onTriggerRefresh: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val accountStatus by viewModel.accountStatus.collectAsStateWithLifecycle()
    val isAuthBusy by viewModel.isAuthBusy.collectAsStateWithLifecycle()
    val inkColors = LocalInkwellColors.current
    val activeProfile = profileState.activeProfile
    val profileLabel = activeProfile?.name ?: "Reader"

    val z = prefs.zlibrary
    var authTab by remember { mutableIntStateOf(0) }
    var domainDraft by remember { mutableStateOf(z.domainUrl) }
    var emailDraft by remember { mutableStateOf(z.accountEmail) }
    var passwordDraft by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var userIdDraft by remember { mutableStateOf(z.remixUserId) }
    var userKeyDraft by remember { mutableStateOf(z.remixUserKey) }
    var showUserKey by remember { mutableStateOf(false) }

    LaunchedEffect(z.domainUrl, z.remixUserId, z.remixUserKey, z.accountEmail) {
        if (z.domainUrl.isNotBlank()) domainDraft = z.domainUrl
        if (z.remixUserId.isNotBlank()) userIdDraft = z.remixUserId
        if (z.remixUserKey.isNotBlank()) userKeyDraft = z.remixUserKey
        if (z.accountEmail.isNotBlank()) emailDraft = z.accountEmail
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = "PROFILES • SHARED EAPI • ${profileLabel.uppercase()}",
                style = MaterialTheme.typography.labelSmall,
                color = inkColors.accentRibbon
            )
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        HorizontalDivider(color = inkColors.borderSubtle)

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Active Multi-User Reader Profile Card
            item {
                EInkCard(strongBorder = true, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (activeProfile != null) {
                                    ProfileAvatarTile(
                                        name = activeProfile.name,
                                        iconIndex = activeProfile.avatarIconIndex,
                                        colorIndex = activeProfile.avatarColorIndex,
                                        size = 48.dp,
                                        isLocked = activeProfile.isPinLocked,
                                        isActiveHighlight = true
                                    )
                                    Spacer(Modifier.width(12.dp))
                                }
                                Column {
                                    Text(
                                        text = "ACTIVE READER PROFILE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = inkColors.accentRibbon
                                    )
                                    Text(
                                        text = profileLabel,
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Text(
                                        text = "${profileState.activeProfileBookCount} books • ${profileState.profiles.size} total profiles",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = onEditActiveProfile,
                                modifier = Modifier.testTag("settings_edit_profile_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit active profile",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onSwitchProfile,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_switch_profile_btn")
                            ) {
                                Icon(Icons.Default.SwitchAccount, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Switch Profile")
                            }
                            OutlinedButton(
                                onClick = onManageProfiles,
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, inkColors.borderStrong),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_manage_profiles_btn")
                            ) {
                                Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Manage All")
                            }
                        }

                        HorizontalDivider(color = inkColors.borderSubtle)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Ask \"Who’s Reading?\" on Launch", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Show the Netflix-style profile screen each time Inkwell opens",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = profileState.askProfileOnLaunch,
                                onCheckedChange = onToggleAskOnLaunch,
                                modifier = Modifier.testTag("settings_ask_on_launch_switch")
                            )
                        }
                    }
                }
            }

            // Reading Goals, EPUB Page Measurement (Paperback Sync) & Configurable Notifications
            item {
                ReadingGoalSettingsCards(
                    goalPrefs = prefs.goals,
                    profileLabel = profileLabel,
                    onUpdateGoals = viewModel::updateGoals,
                    onOpenGoalsManager = onOpenGoalsManager
                )
            }

            // Direct Z-Library EAPI Account & Quota Card (ONLY SHARED CREDENTIALS)
            item {
                EInkCard(strongBorder = true, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, inkColors.borderSubtle)
                        ) {
                            Text(
                                text = "SHARED ACROSS ALL PROFILES • EAPI CREDENTIALS ONLY",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = inkColors.accentRibbon,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = if (z.isSignedIn) Icons.Default.CloudDone else Icons.Default.CloudQueue,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = if (z.isSignedIn) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Direct Z-Library EAPI", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = if (z.isSignedIn) {
                                            "${z.accountName.ifBlank { "Connected" }} • ${z.domainUrl.removePrefix("https://")}"
                                        } else {
                                            "Native Kotlin client • Shared across all reader profiles"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (z.isSignedIn) {
                                IconButton(
                                    onClick = viewModel::refreshProfileQuota,
                                    enabled = !isAuthBusy,
                                    modifier = Modifier.testTag("settings_refresh_quota_btn")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Z-Library quota")
                                }
                            }
                        }

                        // Live Daily Quota Bar when signed in
                        if (z.isSignedIn) {
                            val ratio = (z.downloadsToday.toFloat() / z.downloadsLimit.coerceAtLeast(1).toFloat())
                                .coerceIn(0f, 1f)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("DAILY DOWNLOAD QUOTA", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        text = "${z.downloadsLeft} / ${z.downloadsLimit} remaining",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = inkColors.accentRibbon
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = inkColors.accentRibbon,
                                    trackColor = inkColors.borderSubtle
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = z.accountEmail.ifBlank { "ID ${z.remixUserId}" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            passwordDraft = ""
                                            userIdDraft = ""
                                            userKeyDraft = ""
                                            viewModel.signOut()
                                        },
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.testTag("settings_signout_button")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Logout,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Sign Out")
                                    }
                                }
                            }
                        }

                        // Domain selector
                        OutlinedTextField(
                            value = domainDraft,
                            onValueChange = { domainDraft = it },
                            label = { Text("Active Z-Library Domain") },
                            placeholder = { Text("https://z-library.sk") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_zlib_domain_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("https://z-library.sk", "https://z-lib.gd", "https://1lib.sk").forEach { mirror ->
                                FilterChip(
                                    selected = domainDraft.trim().equals(mirror, ignoreCase = true),
                                    onClick = {
                                        domainDraft = mirror
                                        viewModel.updateZLibrary { it.copy(domainUrl = mirror) }
                                    },
                                    label = { Text(mirror.removePrefix("https://")) }
                                )
                            }
                        }

                        // Auth Mode Tabs (Email Login vs Manual Tokens)
                        TabRow(
                            selectedTabIndex = authTab,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Tab(
                                selected = authTab == 0,
                                onClick = { authTab = 0 },
                                text = { Text("Email Login") }
                            )
                            Tab(
                                selected = authTab == 1,
                                onClick = { authTab = 1 },
                                text = { Text("Manual Tokens") }
                            )
                        }

                        if (authTab == 0) {
                            OutlinedTextField(
                                value = emailDraft,
                                onValueChange = { emailDraft = it },
                                label = { Text("Z-Library Email") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_zlib_email_input")
                            )
                            OutlinedTextField(
                                value = passwordDraft,
                                onValueChange = { passwordDraft = it },
                                label = { Text("Password (never stored on device)") },
                                singleLine = true,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle password visibility"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_zlib_password_input")
                            )
                            Button(
                                onClick = {
                                    val pw = passwordDraft
                                    passwordDraft = ""
                                    viewModel.signInWithEmail(domainDraft, emailDraft, pw)
                                },
                                enabled = !isAuthBusy && emailDraft.isNotBlank() && passwordDraft.isNotBlank(),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_email_signin_btn")
                            ) {
                                if (isAuthBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text("Sign In via /eapi/user/login")
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = userIdDraft,
                                onValueChange = { userIdDraft = it },
                                label = { Text("remix_userid") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_zlib_userid_input")
                            )
                            OutlinedTextField(
                                value = userKeyDraft,
                                onValueChange = { userKeyDraft = it },
                                label = { Text("remix_userkey") },
                                singleLine = true,
                                visualTransformation = if (showUserKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showUserKey = !showUserKey }) {
                                        Icon(
                                            imageVector = if (showUserKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle user key visibility"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_zlib_userkey_input")
                            )
                            Button(
                                onClick = {
                                    viewModel.verifyAndSaveTokens(domainDraft, userIdDraft, userKeyDraft)
                                },
                                enabled = !isAuthBusy && userIdDraft.isNotBlank() && userKeyDraft.isNotBlank(),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_verify_tokens_btn")
                            ) {
                                if (isAuthBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text("Verify Tokens & Sync Quota")
                                }
                            }
                        }

                        accountStatus?.let { status ->
                            Text(
                                text = status,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = inkColors.accentRibbon
                            )
                        }
                    }
                }
            }

            // Free Open Library Hybrid Enrichment Toggle (Per-Profile)
            item {
                EInkCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${profileLabel.uppercase()} • DISCOVER",
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColors.accentRibbon
                            )
                            Text("Open Library Hybrid Enrichment", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Free, keyless cover upgrades, book synopses, and subject tags from openlibrary.org",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = z.openLibraryEnrichmentEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateZLibrary { it.copy(openLibraryEnrichmentEnabled = enabled) }
                            },
                            modifier = Modifier.testTag("settings_openlibrary_switch")
                        )
                    }
                }
            }

            // E-Ink Display & Palma Calibration (Per-Profile)
            item {
                EInkCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column {
                            Text(
                                text = "${profileLabel.uppercase()} • PERSONAL DISPLAY",
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColors.accentRibbon
                            )
                            Text("E-Ink Display Defaults", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EInkThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = prefs.display.themeMode == mode,
                                    onClick = { viewModel.updateDisplay { it.copy(themeMode = mode) } },
                                    label = { Text(mode.label, maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Zero-Animation Page Flips", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Reduces Carta/Kaleido ghosting during rapid reading",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.display.eInkZeroAnimation,
                                onCheckedChange = { v -> viewModel.updateDisplay { it.copy(eInkZeroAnimation = v) } }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Keep Screen Awake While Reading", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Prevents premature sleep during long chapters",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = prefs.display.keepScreenOn,
                                onCheckedChange = { v -> viewModel.updateDisplay { it.copy(keepScreenOn = v) } }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Show Reading Progress Footer", style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = prefs.display.showStatusFooter,
                                onCheckedChange = { v -> viewModel.updateDisplay { it.copy(showStatusFooter = v) } }
                            )
                        }

                        OutlinedButton(
                            onClick = onTriggerRefresh,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, inkColors.borderStrong),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_manual_refresh_btn")
                        ) {
                            Text("Run Full E-Ink Refresh Now")
                        }
                    }
                }
            }

            // GitHub Releases Update Checker & In-App APK Downloader (vexar0/Inkwell-)
            item {
                GitHubUpdateCard(
                    state = updateState,
                    profileLabel = profileLabel,
                    onCheckNow = onCheckForUpdates,
                    onOpenReleaseSheet = onOpenUpdateSheet,
                    onStartDownload = onStartApkDownload,
                    onCancelDownload = onCancelApkDownload,
                    onToggleAutoCheck = onToggleAutoCheckUpdates
                )
            }

            // Boox Palma 2 Pro OS Setup Tips
            item {
                EInkCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "BOOX PALMA 2 PRO OPTIMIZE CHECKLIST",
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColors.accentRibbon
                        )
                        Text(
                            text = "1. Long-press Inkwell on your BOOX home screen → Optimize.\n" +
                                "2. Under Display, select Regal or HD mode for crisp serif rendering.\n" +
                                "3. Under Others → Customize Buttons, choose Volume so side rocker keys dispatch directly to Inkwell.\n" +
                                "4. In BOOX Smart Button settings, assign None or Custom Key so Inkwell can capture it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
