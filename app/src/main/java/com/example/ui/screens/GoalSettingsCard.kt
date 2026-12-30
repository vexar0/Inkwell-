package com.example.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.EpubPageMeasurementMode
import com.example.data.local.GoalPreferences
import com.example.data.local.ReaderGoalDisplayStyle
import com.example.notifications.GoalNotificationHelper
import com.example.ui.components.EInkCard
import com.example.ui.theme.LocalInkwellColors

/**
 * Settings cards for:
 * 1) Reading Goals, EPUB Page Measurement (Paperback Sync / Standardized Words / Screen Pages),
 *    and per-goal-type While-Reading indicator styles.
 * 2) Configurable Reading Goal Notifications with Android 13+ runtime permission handling.
 */
@Composable
fun ReadingGoalSettingsCards(
    goalPrefs: GoalPreferences,
    profileLabel: String,
    onUpdateGoals: ((GoalPreferences) -> GoalPreferences) -> Unit,
    onOpenGoalsManager: () -> Unit
) {
    val context = LocalContext.current
    val inkColors = LocalInkwellColors.current
    var notifFeedback by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onUpdateGoals { it.copy(notificationsEnabled = true) }
            GoalNotificationHelper.schedulePeriodicGoalSync(context)
            notifFeedback = "Goal notifications enabled and scheduled."
        } else {
            onUpdateGoals { it.copy(notificationsEnabled = false) }
            notifFeedback = "Notification permission denied. Enable it in Android App Settings to receive reminders."
        }
    }

    fun requestOrEnableNotifications(enable: Boolean) {
        if (!enable) {
            onUpdateGoals { it.copy(notificationsEnabled = false) }
            notifFeedback = null
            return
        }
        if (GoalNotificationHelper.hasNotificationPermission(context)) {
            onUpdateGoals { it.copy(notificationsEnabled = true) }
            GoalNotificationHelper.schedulePeriodicGoalSync(context)
            notifFeedback = "Goal notifications enabled."
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun showTimePicker(initialMinute: Int, onPicked: (Int) -> Unit) {
        val safe = initialMinute.coerceIn(0, 1439)
        TimePickerDialog(
            context,
            { _, hour, minute -> onPicked(hour * 60 + minute) },
            safe / 60,
            safe % 60,
            false
        ).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Card 1: Reading Goals, EPUB Page Measurement & Per-Goal-Type Reader Indicators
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${profileLabel.uppercase()} • READING GOALS",
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColors.accentRibbon
                        )
                        Text(
                            text = "Goals, EPUB Paging & Reader Display",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenGoalsManager,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("settings_open_goals_btn")
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Goals")
                    }
                }

                HorizontalDivider(color = inkColors.borderSubtle)

                // Custom EPUB Page Measurement Mode + Paperback Sync fallback
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "EPUB PAGE MEASUREMENT",
                        style = MaterialTheme.typography.labelSmall,
                        color = inkColors.accentRibbon,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EpubPageMeasurementMode.entries.forEach { mode ->
                            FilterChip(
                                selected = goalPrefs.epubPageMode == mode,
                                onClick = { onUpdateGoals { it.copy(epubPageMode = mode) } },
                                label = { Text(mode.label, maxLines = 1) },
                                modifier = Modifier.testTag("settings_epub_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = goalPrefs.epubPageMode.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (goalPrefs.epubPageMode != EpubPageMeasurementMode.SCREEN_PAGES) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Standardized Words per Page", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (goalPrefs.epubPageMode == EpubPageMeasurementMode.PAPERBACK_SYNC) {
                                    "Used automatically when a book has no paperback edition synced"
                                } else {
                                    "Controls how many words equal 1 stable page"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onUpdateGoals { it.copy(wordsPerPage = (it.wordsPerPage - 25).coerceAtLeast(150)) }
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("settings_wpp_minus_btn")
                            ) { Text("−") }
                            Text(
                                text = "${goalPrefs.wordsPerPage}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedButton(
                                onClick = {
                                    onUpdateGoals { it.copy(wordsPerPage = (it.wordsPerPage + 25).coerceAtMost(450)) }
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("settings_wpp_plus_btn")
                            ) { Text("+") }
                        }
                    }
                }

                HorizontalDivider(color = inkColors.borderSubtle)

                // Per-Goal-Type While-Reading Display Controls
                Text(
                    text = "WHILE-READING INDICATOR (BY GOAL TYPE)",
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColors.accentRibbon,
                    fontWeight = FontWeight.Bold
                )

                ReaderStyleSelectorRow(
                    title = "General Daily Goals",
                    subtitle = "Pages of any book / specific book today",
                    selected = goalPrefs.generalDailyReaderStyle,
                    tagPrefix = "general",
                    onSelect = { style -> onUpdateGoals { it.copy(generalDailyReaderStyle = style) } }
                )

                ReaderStyleSelectorRow(
                    title = "Academic Book Schedules",
                    subtitle = "Deadlines, finish-by-date & multi-meeting syllabi",
                    selected = goalPrefs.academicScheduleReaderStyle,
                    tagPrefix = "academic",
                    onSelect = { style -> onUpdateGoals { it.copy(academicScheduleReaderStyle = style) } }
                )

                ReaderStyleSelectorRow(
                    title = "Annual Books Challenge",
                    subtitle = "Yearly completed books count",
                    selected = goalPrefs.annualGoalReaderStyle,
                    tagPrefix = "annual",
                    onSelect = { style -> onUpdateGoals { it.copy(annualGoalReaderStyle = style) } }
                )
            }
        }

        // Card 2: Configurable Reading Goal Notifications
        EInkCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = if (goalPrefs.notificationsEnabled) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "${profileLabel.uppercase()} • NOTIFICATIONS",
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColors.accentRibbon
                            )
                            Text("Reading Goal Alerts", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Switch(
                        checked = goalPrefs.notificationsEnabled,
                        onCheckedChange = ::requestOrEnableNotifications,
                        modifier = Modifier.testTag("settings_goal_notif_switch")
                    )
                }

                notifFeedback?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = inkColors.accentRibbon
                    )
                }

                if (goalPrefs.notificationsEnabled) {
                    HorizontalDivider(color = inkColors.borderSubtle)

                    // Primary Reminder Time
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily Reading Reminder", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Checks remaining pace & sends check-in alert",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                showTimePicker(goalPrefs.primaryReminderMinute) { picked ->
                                    onUpdateGoals { it.copy(primaryReminderMinute = picked) }
                                }
                            },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_primary_reminder_time_btn")
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(GoalNotificationHelper.formatMinuteOfDay(goalPrefs.primaryReminderMinute))
                        }
                    }

                    // Optional 2nd Session Reminder Time (for X times/day intervals)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("2nd Daily Session Reminder", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Optional extra reminder for 2× or 3×/day schedules",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (goalPrefs.secondaryReminderMinute >= 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = {
                                        showTimePicker(goalPrefs.secondaryReminderMinute) { picked ->
                                            onUpdateGoals { it.copy(secondaryReminderMinute = picked) }
                                        }
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(GoalNotificationHelper.formatMinuteOfDay(goalPrefs.secondaryReminderMinute))
                                }
                                TextButton(onClick = {
                                    onUpdateGoals { it.copy(secondaryReminderMinute = -1) }
                                }) {
                                    Text("Off")
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    showTimePicker(9 * 60) { picked ->
                                        onUpdateGoals { it.copy(secondaryReminderMinute = picked) }
                                    }
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Add Time")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Scheduled Reading Days Only", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Silence reminders on rest days in your interval",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = goalPrefs.scheduledDaysOnly,
                            onCheckedChange = { v -> onUpdateGoals { it.copy(scheduledDaysOnly = v) } }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Missed-Reading Catch-Up Nudge", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Alert when progress hasn't moved and pace rebalances",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = goalPrefs.missedReadingNudgeEnabled,
                            onCheckedChange = { v -> onUpdateGoals { it.copy(missedReadingNudgeEnabled = v) } }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Milestone & Completion Alerts", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Celebrate completed daily goals and seminar meetings",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = goalPrefs.milestoneAlertsEnabled,
                            onCheckedChange = { v -> onUpdateGoals { it.copy(milestoneAlertsEnabled = v) } }
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "ACADEMIC DEADLINE LEAD-TIME ALERT",
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColors.accentRibbon
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0 to "Off", 1 to "1d before", 2 to "2d before", 3 to "3d before", 5 to "5d before").forEach { (days, label) ->
                                FilterChip(
                                    selected = goalPrefs.deadlineLeadDays == days,
                                    onClick = { onUpdateGoals { it.copy(deadlineLeadDays = days) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (GoalNotificationHelper.hasNotificationPermission(context)) {
                                GoalNotificationHelper.postReminderNotification(
                                    context = context,
                                    title = "Inkwell Reading Check-In",
                                    body = "Your Boox Palma reading goal reminders are active and ready."
                                )
                                notifFeedback = "Sent test notification."
                            } else {
                                notifFeedback = "Grant notification permission first."
                            }
                        },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_test_goal_notification_btn")
                    ) {
                        Text("Send Test Notification")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderStyleSelectorRow(
    title: String,
    subtitle: String,
    selected: ReaderGoalDisplayStyle,
    tagPrefix: String,
    onSelect: (ReaderGoalDisplayStyle) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ReaderGoalDisplayStyle.entries.forEach { style ->
                FilterChip(
                    selected = selected == style,
                    onClick = { onSelect(style) },
                    label = { Text(style.shortLabel) },
                    modifier = Modifier.testTag("settings_reader_style_${tagPrefix}_${style.name.lowercase()}")
                )
            }
        }
    }
}
