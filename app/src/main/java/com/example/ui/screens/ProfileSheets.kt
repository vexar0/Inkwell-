package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PinUpdate
import com.example.data.local.ProfileWithBookCount
import com.example.data.local.UserProfileEntity
import com.example.ui.theme.LocalInkwellColors

/**
 * Create or Edit a reader profile: name, literary emblem, bookplate color, optional 4-digit PIN lock, and deletion.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditorSheet(
    existingProfile: UserProfileEntity?,
    canDelete: Boolean,
    onSaveCreate: (name: String, iconIdx: Int, colorIdx: Int, pin: String?) -> Unit,
    onSaveEdit: (name: String, iconIdx: Int, colorIdx: Int, pinUpdate: PinUpdate) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = existingProfile != null

    var nameDraft by remember(existingProfile?.id) { mutableStateOf(existingProfile?.name ?: "") }
    var iconIndex by remember(existingProfile?.id) { mutableIntStateOf(existingProfile?.avatarIconIndex ?: 0) }
    var colorIndex by remember(existingProfile?.id) { mutableIntStateOf(existingProfile?.avatarColorIndex ?: 0) }

    var pinLockEnabled by remember(existingProfile?.id) { mutableStateOf(existingProfile?.isPinLocked ?: false) }
    var pinDraft by remember(existingProfile?.id) { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isEditing) "EDIT PROFILE" else "NEW READER PROFILE",
                        style = MaterialTheme.typography.labelSmall,
                        color = inkColors.accentRibbon
                    )
                    Text(
                        text = if (isEditing) existingProfile.name else "Add Profile",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
                ProfileAvatarTile(
                    name = nameDraft.ifBlank { "R" },
                    iconIndex = iconIndex,
                    colorIndex = colorIndex,
                    size = 56.dp,
                    isLocked = pinLockEnabled
                )
            }

            OutlinedTextField(
                value = nameDraft,
                onValueChange = {
                    if (it.length <= 24) {
                        nameDraft = it
                        validationError = null
                    }
                },
                label = { Text("Reader Name") },
                placeholder = { Text("e.g., Alex, Maya, Guest") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_name_input")
            )

            // Emblem Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "BOOKPLATE EMBLEM",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileEmblems.forEachIndexed { idx, spec ->
                        val selected = iconIndex == idx
                        Surface(
                            onClick = { iconIndex = idx },
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else inkColors.borderSubtle
                            ),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("profile_emblem_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                                Icon(
                                    imageVector = spec.icon,
                                    contentDescription = spec.label,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Tone Picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "BOOKPLATE TONE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProfileTones.forEachIndexed { idx, tone ->
                        val selected = colorIndex == idx
                        Surface(
                            onClick = { colorIndex = idx },
                            shape = CircleShape,
                            color = tone.containerColor,
                            border = BorderStroke(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) inkColors.accentRibbon else inkColors.borderStrong
                            ),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("profile_tone_$idx")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(48.dp)
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = tone.label,
                                        tint = tone.contentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = inkColors.borderSubtle)

            // Optional 4-digit Profile Lock PIN (Netflix-style)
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
                        imageVector = if (pinLockEnabled) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("4-Digit Profile Lock", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (isEditing && existingProfile.isPinLocked) {
                                "Require a PIN to enter this profile (leave blank to keep current)"
                            } else {
                                "Optional PIN to keep library & notes private"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = pinLockEnabled,
                    onCheckedChange = { enabled ->
                        pinLockEnabled = enabled
                        if (!enabled) pinDraft = ""
                        validationError = null
                    },
                    modifier = Modifier.testTag("profile_pin_switch")
                )
            }

            if (pinLockEnabled) {
                OutlinedTextField(
                    value = pinDraft,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(4)
                        pinDraft = digits
                        validationError = null
                    },
                    label = {
                        Text(
                            if (isEditing && existingProfile.isPinLocked) "New 4-Digit PIN (optional)"
                            else "4-Digit PIN"
                        )
                    },
                    placeholder = { Text("••••") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_pin_input")
                )
            }

            // Clear isolation reminder
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, inkColors.borderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "This profile gets its own library, reading progress, bookmarks, highlights, typography, theme, and Palma button layout. Only Z-Library EAPI credentials are shared.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(10.dp)
                )
            }

            validationError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = inkColors.accentRibbon,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val trimmed = nameDraft.trim()
                        if (trimmed.isEmpty()) {
                            validationError = "Please enter a reader name."
                            return@Button
                        }
                        if (!isEditing) {
                            if (pinLockEnabled && pinDraft.length != 4) {
                                validationError = "Enter a 4-digit PIN or disable Profile Lock."
                                return@Button
                            }
                            onSaveCreate(
                                trimmed,
                                iconIndex,
                                colorIndex,
                                if (pinLockEnabled) pinDraft else null
                            )
                        } else {
                            val pinUpdate = when {
                                !pinLockEnabled -> PinUpdate.Remove
                                pinDraft.isEmpty() && existingProfile.isPinLocked -> PinUpdate.KeepExisting
                                pinDraft.length == 4 -> PinUpdate.SetNew(pinDraft)
                                else -> {
                                    validationError = "Enter a 4-digit PIN or disable Profile Lock."
                                    return@Button
                                }
                            }
                            onSaveEdit(trimmed, iconIndex, colorIndex, pinUpdate)
                        }
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("profile_save_button")
                ) {
                    Text(if (isEditing) "Save Changes" else "Create Profile")
                }
            }

            if (isEditing && canDelete && onDelete != null) {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, inkColors.accentRibbon),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = inkColors.accentRibbon),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_delete_button")
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Delete Profile & Private Library")
                }
            }
        }
    }

    if (showDeleteConfirm && existingProfile != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete \"${existingProfile.name}\"?") },
            text = {
                Text(
                    "This permanently removes ${existingProfile.name}'s books, reading progress, bookmarks, highlights, and settings. Shared Z-Library EAPI credentials and other profiles will not be affected."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("profile_delete_confirm_button")
                ) {
                    Text("Delete", color = inkColors.accentRibbon, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Tactile 4-digit Netflix-style Profile Lock PIN prompt.
 */
@Composable
fun ProfilePinDialog(
    profile: UserProfileEntity,
    onVerifyPin: (String) -> Boolean,
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    var entered by remember(profile.id) { mutableStateOf("") }
    var errorText by remember(profile.id) { mutableStateOf<String?>(null) }

    fun pushDigit(digit: String) {
        if (entered.length >= 4) return
        val next = entered + digit
        entered = next
        errorText = null
        if (next.length == 4) {
            if (onVerifyPin(next)) {
                onUnlocked()
            } else {
                errorText = "Incorrect PIN. Try again."
                entered = ""
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProfileAvatarTile(
                    name = profile.name,
                    iconIndex = profile.avatarIconIndex,
                    colorIndex = profile.avatarColorIndex,
                    size = 40.dp,
                    isLocked = true
                )
                Column {
                    Text("Profile Locked", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Enter PIN for ${profile.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 4 PIN dot indicators
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < entered.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .border(1.5.dp, inkColors.borderStrong, CircleShape)
                        )
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = inkColors.accentRibbon,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }

                // Crisp 3x4 numeric keypad with >=48.dp touch targets
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9")
                )
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { digit ->
                            OutlinedButton(
                                onClick = { pushDigit(digit) },
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, inkColors.borderStrong),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pin_key_$digit")
                            ) {
                                Text(digit, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { pushDigit("0") },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pin_key_0")
                    ) {
                        Text("0", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            if (entered.isNotEmpty()) {
                                entered = entered.dropLast(1)
                                errorText = null
                            }
                        },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pin_key_backspace")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Backspace,
                            contentDescription = "Delete digit",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Fast Netflix-style profile switcher modal bottom sheet accessible from the Library header.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickProfileSwitcherSheet(
    profiles: List<ProfileWithBookCount>,
    activeProfileId: Long,
    onSelectProfile: (UserProfileEntity) -> Unit,
    onAddProfile: () -> Unit,
    onManageProfiles: () -> Unit,
    onDismiss: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SWITCH READER",
                        style = MaterialTheme.typography.labelSmall,
                        color = inkColors.accentRibbon
                    )
                    Text(
                        text = "Who’s Reading?",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
                TextButton(
                    onClick = {
                        onDismiss()
                        onManageProfiles()
                    },
                    modifier = Modifier.testTag("quick_switcher_manage_button")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Manage")
                }
            }

            HorizontalDivider(color = inkColors.borderSubtle)

            profiles.forEach { entry ->
                val p = entry.profile
                val isActive = p.id == activeProfileId
                Surface(
                    onClick = { onSelectProfile(p) },
                    shape = MaterialTheme.shapes.medium,
                    color = if (isActive) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) inkColors.accentRibbon else inkColors.borderSubtle
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_profile_row_${p.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileAvatarTile(
                            name = p.name,
                            iconIndex = p.avatarIconIndex,
                            colorIndex = p.avatarColorIndex,
                            size = 44.dp,
                            isLocked = p.isPinLocked,
                            isActiveHighlight = isActive
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when (entry.bookCount) {
                                    0 -> "Empty shelf"
                                    1 -> "1 book"
                                    else -> "${entry.bookCount} books"
                                } + if (p.isPinLocked) " • PIN locked" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isActive) {
                            Text(
                                text = "ACTIVE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = inkColors.accentRibbon
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onAddProfile()
                },
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.5.dp, inkColors.borderStrong),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("quick_switcher_add_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add New Reader Profile")
            }
        }
    }
}
