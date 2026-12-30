package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.EpochDayUtil
import com.example.data.GoalPaceStatus
import com.example.data.ReadingGoalEngine
import com.example.data.local.GoalPreferences
import com.example.data.local.InkwellDatabase
import com.example.data.local.PreferencesRepository
import com.example.widget.InkwellGoalsWidgetUpdater
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit

object GoalNotificationHelper {

    const val CHANNEL_REMINDERS = "inkwell_goal_reminders"
    const val CHANNEL_DEADLINES = "inkwell_goal_deadlines"
    const val CHANNEL_MILESTONES = "inkwell_goal_milestones"

    const val EXTRA_OPEN_GOALS = "com.example.EXTRA_OPEN_GOALS"
    const val EXTRA_OPEN_BOOK_ID = "com.example.EXTRA_OPEN_BOOK_ID"

    private const val WORK_NAME = "inkwell_goal_periodic_sync"
    private const val NOTIF_ID_REMINDER = 4101
    private const val NOTIF_ID_DEADLINE = 4102
    private const val NOTIF_ID_MILESTONE = 4103

    fun hasNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val reminders = NotificationChannel(
            CHANNEL_REMINDERS,
            context.getString(R.string.notif_channel_reminders_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Scheduled reading sessions and missed-day catch-up nudges"
        }

        val deadlines = NotificationChannel(
            CHANNEL_DEADLINES,
            context.getString(R.string.notif_channel_deadlines_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Upcoming academic reading checkpoints and seminar meeting deadlines"
        }

        val milestones = NotificationChannel(
            CHANNEL_MILESTONES,
            context.getString(R.string.notif_channel_milestones_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Goal completions and syllabus checkpoint milestones"
        }

        nm.createNotificationChannel(reminders)
        nm.createNotificationChannel(deadlines)
        nm.createNotificationChannel(milestones)
    }

    /**
     * Schedules a battery-friendly periodic WorkManager sync that keeps the Glance widget fresh
     * across day rollovers and dispatches configured reading reminders & deadline alerts.
     */
    fun schedulePeriodicGoalSync(context: Context) {
        ensureChannels(context)
        val request = PeriodicWorkRequestBuilder<GoalSyncWorker>(2, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun postReminderNotification(
        context: Context,
        title: String,
        body: String,
        bookId: Long? = null
    ) {
        postNotification(
            context = context,
            channelId = CHANNEL_REMINDERS,
            notificationId = NOTIF_ID_REMINDER,
            title = title,
            body = body,
            bookId = bookId
        )
    }

    fun postDeadlineNotification(
        context: Context,
        title: String,
        body: String,
        bookId: Long? = null
    ) {
        postNotification(
            context = context,
            channelId = CHANNEL_DEADLINES,
            notificationId = NOTIF_ID_DEADLINE,
            title = title,
            body = body,
            bookId = bookId
        )
    }

    fun postMilestoneNotification(
        context: Context,
        title: String,
        body: String,
        bookId: Long? = null
    ) {
        postNotification(
            context = context,
            channelId = CHANNEL_MILESTONES,
            notificationId = NOTIF_ID_MILESTONE,
            title = title,
            body = body,
            bookId = bookId
        )
    }

    private fun postNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
        bookId: Long?
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (bookId != null && bookId > 0L) {
                putExtra(EXTRA_OPEN_BOOK_ID, bookId)
            } else {
                putExtra(EXTRA_OPEN_GOALS, true)
            }
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = PendingIntent.getActivity(context, notificationId, launchIntent, flags)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .setPriority(
                if (channelId == CHANNEL_DEADLINES) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1439)
        val hour24 = clamped / 60
        val min = clamped % 60
        val amPm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format("%d:%02d %s", hour12, min, amPm)
    }
}

class GoalSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = InkwellDatabase.getInstance(applicationContext)
        val prefsRepo = PreferencesRepository(applicationContext)
        val prefs = prefsRepo.preferencesFlow.first()
        val profileId = prefs.activeProfileId
        val goalPrefs = prefs.goals
        val today = EpochDayUtil.todayEpochDay()

        val goals = db.readingGoalDao().getActiveGoalsWithMilestones(profileId)
        val books = db.libraryDao().getBooksForProfile(profileId)
        val logs = db.readingGoalDao().getRecentLogs(profileId, today - 60L)

        val snapshots = goals.map {
            ReadingGoalEngine.evaluateGoal(
                item = it,
                allBooks = books,
                logs = logs,
                todayEpochDay = today,
                epubMode = goalPrefs.epubPageMode,
                wordsPerPage = goalPrefs.wordsPerPage
            )
        }

        // Always keep Boox Palma 2 Pro Glance widget fresh across day boundaries
        runCatching { InkwellGoalsWidgetUpdater.refreshAll(applicationContext) }

        if (goalPrefs.notificationsEnabled &&
            GoalNotificationHelper.hasNotificationPermission(applicationContext) &&
            snapshots.isNotEmpty()
        ) {
            maybeDispatchScheduledNotifications(goalPrefs, snapshots, today, prefsRepo)
        }

        return Result.success()
    }

    private suspend fun maybeDispatchScheduledNotifications(
        goalPrefs: GoalPreferences,
        snapshots: List<com.example.data.GoalStatusSnapshot>,
        today: Long,
        prefsRepo: PreferencesRepository
    ) {
        if (goalPrefs.lastReminderEpochDay == today) return

        val cal = Calendar.getInstance()
        val nowMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val duePrimary = nowMinute >= goalPrefs.primaryReminderMinute
        val dueSecondary = goalPrefs.secondaryReminderMinute >= 0 &&
            nowMinute in goalPrefs.secondaryReminderMinute until (goalPrefs.secondaryReminderMinute + 120)

        if (!duePrimary && !dueSecondary) return

        // Check upcoming academic deadlines within lead days
        if (goalPrefs.deadlineLeadDays > 0) {
            val urgentAcademic = snapshots
                .filter { it.goal.typeEnum.isAcademic && it.status != GoalPaceStatus.COMPLETED }
                .filter { snap ->
                    val days = snap.daysRemaining
                    days != null && days in 0..goalPrefs.deadlineLeadDays
                }
                .minByOrNull { it.daysRemaining ?: Int.MAX_VALUE }

            if (urgentAcademic != null) {
                val days = urgentAcademic.daysRemaining ?: 0
                val duePhrase = when (days) {
                    0 -> "due today"
                    1 -> "due tomorrow"
                    else -> "due in $days days"
                }
                val bookName = urgentAcademic.linkedBook?.title ?: urgentAcademic.goal.title
                GoalNotificationHelper.postDeadlineNotification(
                    context = applicationContext,
                    title = "Academic Reading: $bookName ($duePhrase)",
                    body = "${urgentAcademic.primarySummaryText} • ${urgentAcademic.secondaryDetailText}",
                    bookId = urgentAcademic.linkedBook?.id
                )
            }
        }

        // Scheduled daily reminder or missed-reading catch-up nudge
        val pendingToday = snapshots.filter { snap ->
            snap.status != GoalPaceStatus.COMPLETED &&
                snap.todayTarget > 0 &&
                snap.todayCompleted < snap.todayTarget &&
                (!goalPrefs.scheduledDaysOnly || snap.isReadingDayToday)
        }

        if (pendingToday.isNotEmpty()) {
            val top = pendingToday.first()
            val unchangedAllDay = top.todayCompleted == 0
            val title = if (unchangedAllDay && goalPrefs.missedReadingNudgeEnabled && duePrimary) {
                "Reading Check-In: ${top.goal.title}"
            } else {
                "Today's Reading Pace"
            }
            val body = if (unchangedAllDay && top.status == GoalPaceStatus.CATCH_UP) {
                "No progress logged yet today. ${top.primarySummaryText} (${top.secondaryDetailText})."
            } else {
                "${top.primarySummaryText} • ${top.secondaryDetailText}"
            }
            GoalNotificationHelper.postReminderNotification(
                context = applicationContext,
                title = title,
                body = body,
                bookId = top.linkedBook?.id
            )
            if (duePrimary) {
                prefsRepo.updateGoals { it.copy(lastReminderEpochDay = today) }
            }
        }
    }
}
