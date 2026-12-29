package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PinUpdate
import com.example.data.local.ProfileWithBookCount
import com.example.data.local.UserProfileEntity
import com.example.data.local.ZLibrarySettings
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.viewmodel.ProfileUiState

/**
 * Full-screen Netflix-style "Who's Reading?" multi-user profile picker and manager,
 * designed for Inkwell's crisp E-Ink & OLED editorial aesthetic.
 */
@Composable
fun ProfilePickerScreen(
    state: ProfileUiState,
    sharedEapiSettings: ZLibrarySettings,
    initialManageMode: Boolean = false,
    onSelectProfile: (UserProfileEntity) -> Unit,
    onVerifyPin: (UserProfileEntity, String) -> Boolean,
    onCreateProfile: (name: String, iconIdx: Int, colorIdx: Int, pin: String?) -> Unit,
    onUpdateProfile: (UserProfileEntity, String, Int, Int, PinUpdate) -> Unit,
    onDeleteProfile: (UserProfileEntity) -> Unit,
    onToggleAskOnLaunch: (Boolean) -> Unit,
    onClearStatusMessage: () -> Unit,
    onBackDismiss: (() -> Unit)? = null
) {
    val inkColors = LocalInkwellColors.current
    var isManageMode by remember(initialManageMode) { mutableStateOf(initialManageMode) }
    var editingProfile by remember { mutableStateOf<UserProfileEntity?>(null) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var pinPromptProfile by remember { mutableStateOf<UserProfileEntity?>(null) }

    BackHandler(enabled = isManageMode || onBackDismiss != null) {
        if (isManageMode) {
            isManageMode = false
        } else {
            onBackDismiss?.invoke()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Editorial Masthead + Manage Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "INKWELL MULTI-USER",
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColors.accentRibbon
                )
                Text(
                    text = if (isManageMode) "Manage Profiles" else "Who’s Reading?",
                    fontFamily = NewsreaderFontFamily,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            TextButton(
                onClick = { isManageMode = !isManageMode },
                modifier = Modifier.testTag("profile_picker_manage_toggle")
            ) {
                if (!isManageMode) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = inkColors.accentRibbon
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = if (isManageMode) "Done" else "Manage",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = inkColors.accentRibbon
                )
            }
        }

        Text(
            text = if (isManageMode) {
                "Tap any reader profile to customize emblem, PIN lock, or remove their private library."
            } else {
                "Each reader keeps a private library, bookmarks, typography, theme, and Palma button map."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
        )

        // Status Feedback Strip
        state.statusMessage?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .border(1.dp, inkColors.borderStrong, RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                    .clickable(onClick = onClearStatusMessage)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(
                    text = "OK",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = inkColors.accentRibbon
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = inkColors.borderSubtle)

        // Centered Responsive Netflix-Style Profile Grid
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            val columns = if (maxWidth >= 560.dp) 3 else 2
            val tileSize = if (maxWidth >= 560.dp) 128.dp else 118.dp

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
            ) {
                items(state.profiles, key = { it.profile.id }) { entry ->
                    ProfileGridItem(
                        entry = entry,
                        tileSize = tileSize,
                        isActive = entry.profile.id == state.activeProfileId,
                        isManageMode = isManageMode,
                        onClick = {
                            if (isManageMode) {
                                editingProfile = entry.profile
                            } else if (entry.profile.isPinLocked) {
                                pinPromptProfile = entry.profile
                            } else {
                                onSelectProfile(entry.profile)
                            }
                        }
                    )
                }

                // "+ Add Profile" Netflix-style tile
                item(key = "add_profile_tile") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showCreateSheet = true }
                            .padding(vertical = 4.dp)
                            .testTag("profile_add_tile")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(tileSize)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.5.dp, inkColors.borderStrong, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Add profile",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Add Profile",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "New private shelf",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = inkColors.borderSubtle)

        // Shared EAPI Status + Ask-on-Launch Footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Icon(
                        imageVector = if (sharedEapiSettings.isSignedIn) Icons.Default.CloudDone else Icons.Default.CloudQueue,
                        contentDescription = null,
                        tint = if (sharedEapiSettings.isSignedIn) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "SHARED Z-LIBRARY EAPI CREDENTIALS",
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColors.accentRibbon
                        )
                        Text(
                            text = if (sharedEapiSettings.isSignedIn) {
                                "${sharedEapiSettings.accountName.ifBlank { sharedEapiSettings.accountEmail.ifBlank { "Connected" } }} • ${sharedEapiSettings.downloadsLeft}/${sharedEapiSettings.downloadsLimit} left today"
                            } else {
                                "Not signed in • Configure once in Settings for all readers"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ask \"Who’s Reading?\" on launch",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = state.askProfileOnLaunch,
                    onCheckedChange = onToggleAskOnLaunch,
                    modifier = Modifier.testTag("profile_picker_ask_on_launch_switch")
                )
            }
        }
    }

    // Create Profile Sheet
    if (showCreateSheet) {
        ProfileEditorSheet(
            existingProfile = null,
            canDelete = false,
            onSaveCreate = { name, iconIdx, colorIdx, pin ->
                onCreateProfile(name, iconIdx, colorIdx, pin)
                showCreateSheet = false
            },
            onSaveEdit = { _, _, _, _ -> },
            onDismiss = { showCreateSheet = false }
        )
    }

    // Edit Existing Profile Sheet
    editingProfile?.let { target ->
        ProfileEditorSheet(
            existingProfile = target,
            canDelete = state.profiles.size > 1,
            onSaveCreate = { _, _, _, _ -> },
            onSaveEdit = { newName, iconIdx, colorIdx, pinUpdate ->
                onUpdateProfile(target, newName, iconIdx, colorIdx, pinUpdate)
                editingProfile = null
            },
            onDelete = {
                onDeleteProfile(target)
                editingProfile = null
            },
            onDismiss = { editingProfile = null }
        )
    }

    // PIN Prompt for Locked Profiles
    pinPromptProfile?.let { lockedProfile ->
        ProfilePinDialog(
            profile = lockedProfile,
            onVerifyPin = { pin -> onVerifyPin(lockedProfile, pin) },
            onUnlocked = {
                pinPromptProfile = null
                onSelectProfile(lockedProfile)
            },
            onDismiss = { pinPromptProfile = null }
        )
    }
}

@Composable
private fun ProfileGridItem(
    entry: ProfileWithBookCount,
    tileSize: androidx.compose.ui.unit.Dp,
    isActive: Boolean,
    isManageMode: Boolean,
    onClick: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val profile = entry.profile

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("profile_card_${profile.id}")
    ) {
        ProfileAvatarTile(
            name = profile.name,
            iconIndex = profile.avatarIconIndex,
            colorIndex = profile.avatarColorIndex,
            size = tileSize,
            isLocked = profile.isPinLocked,
            isEditOverlayVisible = isManageMode,
            isActiveHighlight = isActive && !isManageMode
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = profile.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(2.dp))
        val subtitle = when (entry.bookCount) {
            0 -> "New shelf"
            1 -> "1 book"
            else -> "${entry.bookCount} books"
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (isActive && !isManageMode) {
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = inkColors.accentRibbon,
                    border = BorderStroke(0.5.dp, inkColors.accentRibbon)
                ) {
                    Text(
                        text = "LAST",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}
