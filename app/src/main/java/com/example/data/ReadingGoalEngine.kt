package com.example.data

import com.example.data.local.BookEntity
import com.example.data.local.BookFormat
import com.example.data.local.EpubPageMeasurementMode
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.GoalTargetUnit
import com.example.data.local.PaceRebalancePolicy
import com.example.data.local.ReadingGoalEntity
import com.example.data.local.ReadingGoalType
import com.example.data.local.ReadingGoalWithMilestones
import com.example.data.local.ReadingIntervalType
import com.example.data.local.ReadingProgressLogEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * API 24-safe local calendar day helpers (no java.time desugaring required).
 * Epoch days are computed in the device's local calendar so day boundaries match the user's clock.
 */
object EpochDayUtil {
    private const val MILLIS_PER_DAY = 86_400_000L

    fun todayEpochDay(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return epochDayOf(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun epochDayOf(year: Int, month1Based: Int, dayOfMonth: Int): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month1Based - 1, dayOfMonth, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return Math.floorDiv(utc.timeInMillis, MILLIS_PER_DAY)
    }

    fun toCalendarParts(epochDay: Long): Triple<Int, Int, Int> {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        return Triple(
            utc.get(Calendar.YEAR),
            utc.get(Calendar.MONTH) + 1,
            utc.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun yearOf(epochDay: Long): Int = toCalendarParts(epochDay).first

    /**
     * Returns 0 for Monday .. 6 for Sunday (matching ReadingGoalEntity.activeWeekdaysMask bits 0..6).
     */
    fun dayOfWeekMon0(epochDay: Long): Int {
        // 1970-01-01 (epochDay 0) was Thursday -> index 3 (Mon=0, Tue=1, Wed=2, Thu=3)
        return Math.floorMod(epochDay + 3L, 7L).toInt()
    }

    fun formatShortDate(epochDay: Long): String {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        val fmt = SimpleDateFormat("MMM d", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(utc.timeInMillis))
    }

    fun formatFullDate(epochDay: Long): String {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        val fmt = SimpleDateFormat("MMM d, yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(utc.timeInMillis))
    }

    fun weekdayShortLabel(mon0Index: Int): String = when (mon0Index) {
        0 -> "Mon"
        1 -> "Tue"
        2 -> "Wed"
        3 -> "Thu"
        4 -> "Fri"
        5 -> "Sat"
        else -> "Sun"
    }
}

enum class GoalPaceStatus(val label: String) {
    ON_TRACK("On Track"),
    AHEAD("Ahead"),
    CATCH_UP("Catch-Up"),
    COMPLETED("Completed"),
    OVERDUE("Overdue"),
    REST_DAY("Rest Day")
}

data class BookPageMetrics(
    val currentPage: Int,
    val totalPages: Int,
    val currentChapter1Based: Int,
    val totalChapters: Int,
    val sourceLabel: String
)

data class GoalStatusSnapshot(
    val goalWithMilestones: ReadingGoalWithMilestones,
    val linkedBook: BookEntity?,
    val unit: GoalTargetUnit,
    val todayTarget: Int,
    val todayCompleted: Int,
    val sessionsPerDay: Int,
    val perSessionTarget: Int,
    val overallCurrent: Int,
    val overallTarget: Int,
    val overallProgress: Float,
    val todayProgress: Float,
    val activeMilestone: GoalMilestoneEntity?,
    val completedMilestonesCount: Int,
    val totalMilestonesCount: Int,
    val effectiveDueDateEpochDay: Long?,
    val daysRemaining: Int?,
    val scheduledSessionsRemaining: Int,
    val paceDelta: Int, // > 0 ahead, < 0 behind
    val nextSessionProjectedTarget: Int,
    val streakDays: Int,
    val isReadingDayToday: Boolean,
    val status: GoalPaceStatus,
    val primarySummaryText: String,
    val secondaryDetailText: String,
    val compactReaderPillText: String,
    val companionPageCurrent: Int? = null,
    val companionPageTarget: Int? = null,
    val companionPageTodayCompleted: Int? = null,
    val companionPageTodayTarget: Int? = null,
    val companionPageLabel: String? = null
) {
    val goal: ReadingGoalEntity get() = goalWithMilestones.goal
    val isCompletedToday: Boolean
        get() = status == GoalPaceStatus.COMPLETED || (todayTarget > 0 && todayCompleted >= todayTarget)
}

/**
 * Pure deterministic reading goal engine calculating:
 * - Paperback-synced / word-standardized / layout page metrics
 * - Flexible intervals (X/day, X every N days, X/week)
 * - Automatic missed-reading catch-up and over-reading reductions across remaining days
 * - Multi-meeting academic syllabus milestone rollovers
 */
object ReadingGoalEngine {

    const val DEFAULT_WORDS_PER_PAGE = 275

    fun resolveBookMetrics(
        book: BookEntity,
        epubMode: EpubPageMeasurementMode,
        wordsPerPage: Int = DEFAULT_WORDS_PER_PAGE,
        liveScreenPageIndex: Int? = null,
        liveScreenTotalPages: Int? = null
    ): BookPageMetrics {
        val isPdf = book.format.equals(BookFormat.PDF.extension, ignoreCase = true)
        if (isPdf) {
            val total = book.totalPages.coerceAtLeast(1)
            val current = (book.currentPageIndex + 1).coerceIn(if (book.progressPercent > 0f || book.lastReadAt > 0L) 1 else 0, total)
            return BookPageMetrics(
                currentPage = current,
                totalPages = total,
                currentChapter1Based = current,
                totalChapters = total,
                sourceLabel = "PDF pages"
            )
        }

        val totalChapters = book.totalPages.coerceAtLeast(1)
        val completedChapters = when {
            book.progressPercent >= 0.99f -> totalChapters
            book.lastReadAt == 0L && book.progressPercent <= 0f -> 0
            else -> (book.currentChapterIndex + 1).coerceIn(1, totalChapters)
        }
        val safeWpp = wordsPerPage.coerceIn(150, 500)
        val estimatedFromWords = if (book.estimatedWordCount > 0) {
            ceil(book.estimatedWordCount.toDouble() / safeWpp.toDouble()).toInt().coerceAtLeast(1)
        } else {
            (totalChapters * 14).coerceAtLeast(10)
        }

        val (resolvedTotal, label) = when (epubMode) {
            EpubPageMeasurementMode.PAPERBACK_SYNC -> {
                val printPages = book.printPageCount?.takeIf { it > 0 }
                if (printPages != null) {
                    printPages to (book.printEditionLabel ?: "Paperback (${printPages} pp.)")
                } else {
                    estimatedFromWords to "~$safeWpp wpp est."
                }
            }
            EpubPageMeasurementMode.STANDARDIZED_WORDS -> {
                estimatedFromWords to "~$safeWpp words/pg"
            }
            EpubPageMeasurementMode.SCREEN_PAGES -> {
                val screenTotal = liveScreenTotalPages?.takeIf { it > 0 } ?: estimatedFromWords
                screenTotal to "Screen pages"
            }
        }

        val currentPage = when {
            epubMode == EpubPageMeasurementMode.SCREEN_PAGES && liveScreenPageIndex != null -> {
                (liveScreenPageIndex + 1).coerceIn(0, resolvedTotal)
            }
            book.progressPercent >= 0.99f -> resolvedTotal
            book.progressPercent <= 0f && book.lastReadAt == 0L -> 0
            else -> (book.progressPercent * resolvedTotal).roundToInt().coerceIn(1, resolvedTotal)
        }

        return BookPageMetrics(
            currentPage = currentPage,
            totalPages = resolvedTotal,
            currentChapter1Based = completedChapters,
            totalChapters = totalChapters,
            sourceLabel = label
        )
    }

    fun parseChapterWordCounts(csv: String?): List<Int> {
        if (csv.isNullOrBlank()) return emptyList()
        return csv.split(',')
            .mapNotNull { it.trim().toIntOrNull()?.takeIf { count -> count > 0 } }
    }

    /**
     * Maps a 1-based chapter index to its cumulative end page within [totalPages],
     * weighted by cached per-chapter word counts when available, or proportional chapter count otherwise.
     */
    fun estimatePageForChapter(
        book: BookEntity?,
        chapter1Based: Int,
        totalPages: Int,
        totalChapters: Int
    ): Int {
        if (chapter1Based <= 0) return 0
        val safeTotalPages = totalPages.coerceAtLeast(1)
        val safeTotalChapters = totalChapters.coerceAtLeast(1)
        val clampedChapter = chapter1Based.coerceIn(1, safeTotalChapters)
        val wordCounts = parseChapterWordCounts(book?.chapterWordCountsCsv)
        if (wordCounts.isNotEmpty()) {
            val totalWords = wordCounts.sum().coerceAtLeast(1)
            val cumulativeWords = wordCounts.take(clampedChapter.coerceAtMost(wordCounts.size)).sum()
            return ((cumulativeWords.toDouble() / totalWords.toDouble()) * safeTotalPages.toDouble())
                .roundToInt()
                .coerceIn(1, safeTotalPages)
        }
        return ((clampedChapter.toDouble() / safeTotalChapters.toDouble()) * safeTotalPages.toDouble())
            .roundToInt()
            .coerceIn(1, safeTotalPages)
    }

    fun estimatePagesInChapter(
        book: BookEntity?,
        chapter1Based: Int,
        totalPages: Int,
        totalChapters: Int
    ): Int {
        val endPage = estimatePageForChapter(book, chapter1Based, totalPages, totalChapters)
        val prevPage = if (chapter1Based <= 1) 0 else {
            estimatePageForChapter(book, chapter1Based - 1, totalPages, totalChapters)
        }
        return (endPage - prevPage).coerceAtLeast(1)
    }

    fun isScheduledReadingDay(goal: ReadingGoalEntity, epochDay: Long): Boolean {
        return when (goal.intervalEnum) {
            ReadingIntervalType.TIMES_PER_DAY -> true
            ReadingIntervalType.TIMES_EVERY_N_DAYS -> {
                val span = goal.intervalSpanDays.coerceAtLeast(1)
                val delta = epochDay - goal.startDateEpochDay
                Math.floorMod(delta, span.toLong()) == 0L
            }
            ReadingIntervalType.TIMES_PER_WEEK -> {
                val mask = goal.activeWeekdaysMask and 0b1111111
                val dow = EpochDayUtil.dayOfWeekMon0(epochDay)
                if (mask != 0 && mask != 0b1111111) {
                    ((mask shr dow) and 1) == 1
                } else {
                    // Spread intervalCount days evenly across Mon..Sun
                    val count = goal.intervalCount.coerceIn(1, 7)
                    val selectedDays = evenlySpacedWeekdays(count)
                    dow in selectedDays
                }
            }
        }
    }

    fun evenlySpacedWeekdays(timesPerWeek: Int): Set<Int> {
        val count = timesPerWeek.coerceIn(1, 7)
        if (count == 7) return (0..6).toSet()
        val result = mutableSetOf<Int>()
        for (i in 0 until count) {
            result.add((i * 7) / count)
        }
        return result
    }

    fun countScheduledReadingDays(
        goal: ReadingGoalEntity,
        fromEpochDay: Long,
        toEpochDayInclusive: Long
    ): Int {
        if (toEpochDayInclusive < fromEpochDay) return 0
        var count = 0
        var day = fromEpochDay
        val limit = minOf(toEpochDayInclusive, fromEpochDay + 1500L)
        while (day <= limit) {
            if (isScheduledReadingDay(goal, day)) count++
            day++
        }
        return count
    }

    fun projectDueDateForRemaining(
        goal: ReadingGoalEntity,
        fromEpochDay: Long,
        remainingUnits: Int,
        unitsPerReadingDay: Int
    ): Long {
        if (remainingUnits <= 0) return fromEpochDay
        val pace = unitsPerReadingDay.coerceAtLeast(1)
        val sessionsNeeded = ceil(remainingUnits.toDouble() / pace.toDouble()).toInt().coerceAtLeast(1)
        var found = 0
        var day = fromEpochDay
        val maxDay = fromEpochDay + 1500L
        while (day <= maxDay) {
            if (isScheduledReadingDay(goal, day)) {
                found++
                if (found >= sessionsNeeded) return day
            }
            day++
        }
        return maxDay
    }

    fun sessionsPerReadingDay(goal: ReadingGoalEntity): Int = when (goal.intervalEnum) {
        ReadingIntervalType.TIMES_PER_DAY -> goal.intervalCount.coerceIn(1, 6)
        ReadingIntervalType.TIMES_EVERY_N_DAYS -> goal.intervalCount.coerceIn(1, 6)
        ReadingIntervalType.TIMES_PER_WEEK -> 1
    }

    fun evaluateGoal(
        item: ReadingGoalWithMilestones,
        allBooks: List<BookEntity>,
        logs: List<ReadingProgressLogEntity>,
        todayEpochDay: Long,
        epubMode: EpubPageMeasurementMode,
        wordsPerPage: Int = DEFAULT_WORDS_PER_PAGE
    ): GoalStatusSnapshot {
        val goal = item.goal
        val linkedBook = goal.bookId?.let { id -> allBooks.firstOrNull { it.id == id } }
        return when (goal.typeEnum) {
            ReadingGoalType.DAILY_PAGES_ANY,
            ReadingGoalType.DAILY_PAGES_BOOK -> evaluateDailyHabitGoal(
                item = item,
                linkedBook = linkedBook,
                logs = logs,
                todayEpochDay = todayEpochDay
            )
            ReadingGoalType.ANNUAL_BOOKS -> evaluateAnnualBooksGoal(
                item = item,
                allBooks = allBooks,
                todayEpochDay = todayEpochDay
            )
            ReadingGoalType.BOOK_TARGET_BY_DATE,
            ReadingGoalType.BOOK_MEETING_SCHEDULE,
            ReadingGoalType.FINISH_BOOK_BY_DATE -> evaluateAcademicGoal(
                item = item,
                linkedBook = linkedBook,
                logs = logs,
                todayEpochDay = todayEpochDay,
                epubMode = epubMode,
                wordsPerPage = wordsPerPage
            )
        }
    }

    private fun evaluateDailyHabitGoal(
        item: ReadingGoalWithMilestones,
        linkedBook: BookEntity?,
        logs: List<ReadingProgressLogEntity>,
        todayEpochDay: Long
    ): GoalStatusSnapshot {
        val goal = item.goal
        val relevantLogs = if (goal.typeEnum == ReadingGoalType.DAILY_PAGES_BOOK && goal.bookId != null) {
            logs.filter { it.bookId == goal.bookId }
        } else {
            logs
        }
        // Only credit reading logged AFTER the goal was created (exclude prior days and pre-creation same-day reading)
        val logsByDay = relevantLogs
            .filter { it.dateEpochDay >= goal.startDateEpochDay }
            .groupBy { it.dateEpochDay }
            .mapValues { (day, list) ->
                val rawPages = list.sumOf { it.pagesReadDelta }
                if (day == goal.startDateEpochDay) {
                    (rawPages - goal.baselinePagesToday).coerceAtLeast(0)
                } else {
                    rawPages.coerceAtLeast(0)
                }
            }

        val todayLogged = (logsByDay[todayEpochDay] ?: 0).coerceAtLeast(0)
        val isReadingDay = isScheduledReadingDay(goal, todayEpochDay)
        val baseTarget = goal.targetValue.coerceAtLeast(1)

        // Inspect recent scheduled days (up to last 6 days) to account for missed or over-reading automatically
        val weekStart = todayEpochDay - EpochDayUtil.dayOfWeekMon0(todayEpochDay)
        val scheduledDaysElapsedBeforeToday = countScheduledReadingDays(
            goal = goal,
            fromEpochDay = max(goal.startDateEpochDay, weekStart),
            toEpochDayInclusive = todayEpochDay - 1L
        )
        val loggedEarlierThisWeek = logsByDay.entries
            .filter { (d, _) -> d in max(goal.startDateEpochDay, weekStart) until todayEpochDay }
            .sumOf { it.value }
        val expectedEarlier = scheduledDaysElapsedBeforeToday * baseTarget
        val priorDelta = loggedEarlierThisWeek - expectedEarlier // negative = missed, positive = over-read

        val remainingDaysInWeekIncludingToday = countScheduledReadingDays(
            goal = goal,
            fromEpochDay = todayEpochDay,
            toEpochDayInclusive = weekStart + 6L
        ).coerceAtLeast(1)

        val adjustedTodayTarget = when {
            !isReadingDay -> 0
            goal.policyEnum == PaceRebalancePolicy.REBALANCE_REMAINING && scheduledDaysElapsedBeforeToday > 0 -> {
                val weekTargetTotal = (scheduledDaysElapsedBeforeToday + remainingDaysInWeekIncludingToday) * baseTarget
                val remainingForWeek = (weekTargetTotal - loggedEarlierThisWeek).coerceAtLeast(0)
                ceil(remainingForWeek.toDouble() / remainingDaysInWeekIncludingToday.toDouble())
                    .toInt()
                    .coerceIn(0, baseTarget * 2)
            }
            goal.policyEnum == PaceRebalancePolicy.ROLL_TO_NEXT_SESSION && scheduledDaysElapsedBeforeToday > 0 -> {
                (baseTarget - priorDelta).coerceIn(0, baseTarget * 2)
            }
            else -> baseTarget
        }

        val sessions = sessionsPerReadingDay(goal)
        val perSession = if (adjustedTodayTarget > 0) {
            ceil(adjustedTodayTarget.toDouble() / sessions.toDouble()).toInt().coerceAtLeast(1)
        } else 0

        val streak = calculateStreak(goal, logsByDay, todayEpochDay)
        val paceDelta = (loggedEarlierThisWeek + todayLogged) - ((scheduledDaysElapsedBeforeToday + if (isReadingDay) 1 else 0) * baseTarget)
        val todayProgress = when {
            adjustedTodayTarget <= 0 -> if (todayLogged > 0) 1f else 0f
            else -> (todayLogged.toFloat() / adjustedTodayTarget.toFloat()).coerceIn(0f, 1f)
        }

        val status = when {
            !isReadingDay && todayLogged == 0 -> GoalPaceStatus.REST_DAY
            todayLogged >= adjustedTodayTarget && adjustedTodayTarget > 0 -> {
                if (todayLogged > adjustedTodayTarget || priorDelta > 0) GoalPaceStatus.AHEAD else GoalPaceStatus.COMPLETED
            }
            adjustedTodayTarget == 0 && priorDelta >= 0 -> GoalPaceStatus.AHEAD
            priorDelta < 0 -> GoalPaceStatus.CATCH_UP
            else -> GoalPaceStatus.ON_TRACK
        }

        val sessionSuffix = if (sessions > 1 && adjustedTodayTarget > 0) " ($sessions×$perSession pg)" else ""
        val primary = when {
            !isReadingDay -> if (todayLogged > 0) "Bonus $todayLogged pg read on rest day" else "Rest day • ${formatIntervalBadge(goal)}"
            todayLogged >= adjustedTodayTarget && adjustedTodayTarget > 0 -> "$todayLogged / $adjustedTodayTarget pg done$sessionSuffix"
            else -> "$todayLogged / $adjustedTodayTarget pg today$sessionSuffix"
        }

        val secondary = buildString {
            when {
                priorDelta < 0 && adjustedTodayTarget > baseTarget -> {
                    append("Auto-adjusted +${adjustedTodayTarget - baseTarget} pg catch-up")
                }
                priorDelta > 0 && adjustedTodayTarget < baseTarget -> {
                    append("Ahead by +$priorDelta pg • reduced from $baseTarget pg")
                }
                todayLogged > adjustedTodayTarget && adjustedTodayTarget > 0 -> {
                    append("Over-read by +${todayLogged - adjustedTodayTarget} pg today")
                }
                else -> append(formatIntervalBadge(goal))
            }
            if (streak > 0) append(" • ${streak}d streak")
        }

        val compactPill = when {
            !isReadingDay -> "Rest day • +$todayLogged pg"
            adjustedTodayTarget == 0 -> "Goal ahead ✓"
            todayLogged >= adjustedTodayTarget -> "Daily $todayLogged/$adjustedTodayTarget pg ✓"
            else -> "Today $todayLogged/$adjustedTodayTarget pg"
        }

        return GoalStatusSnapshot(
            goalWithMilestones = item,
            linkedBook = linkedBook,
            unit = GoalTargetUnit.PAGES,
            todayTarget = adjustedTodayTarget,
            todayCompleted = todayLogged,
            sessionsPerDay = sessions,
            perSessionTarget = perSession,
            overallCurrent = todayLogged,
            overallTarget = adjustedTodayTarget.coerceAtLeast(baseTarget),
            overallProgress = todayProgress,
            todayProgress = todayProgress,
            activeMilestone = null,
            completedMilestonesCount = 0,
            totalMilestonesCount = 0,
            effectiveDueDateEpochDay = null,
            daysRemaining = null,
            scheduledSessionsRemaining = remainingDaysInWeekIncludingToday,
            paceDelta = paceDelta,
            nextSessionProjectedTarget = baseTarget,
            streakDays = streak,
            isReadingDayToday = isReadingDay,
            status = status,
            primarySummaryText = primary,
            secondaryDetailText = secondary,
            compactReaderPillText = compactPill
        )
    }

    private fun evaluateAnnualBooksGoal(
        item: ReadingGoalWithMilestones,
        allBooks: List<BookEntity>,
        todayEpochDay: Long
    ): GoalStatusSnapshot {
        val goal = item.goal
        val currentYear = EpochDayUtil.yearOf(todayEpochDay)
        val yearStart = EpochDayUtil.epochDayOf(currentYear, 1, 1)
        val yearEnd = EpochDayUtil.epochDayOf(currentYear, 12, 31)
        val totalDaysInYear = (yearEnd - yearStart + 1L).toInt().coerceAtLeast(365)
        val daysElapsed = (todayEpochDay - yearStart + 1L).toInt().coerceIn(1, totalDaysInYear)
        val daysLeft = (yearEnd - todayEpochDay).toInt().coerceAtLeast(0)

        val finishedInApp = allBooks.count { book ->
            book.progressPercent >= 0.95f &&
                (book.lastReadAt == 0L || EpochDayUtil.yearOf(EpochDayUtil.todayEpochDay(book.lastReadAt)) == currentYear)
        }
        val completedBooks = (finishedInApp + goal.manualBooksOffset).coerceAtLeast(0)
        val targetBooks = goal.targetValue.coerceAtLeast(1)
        val progress = (completedBooks.toFloat() / targetBooks.toFloat()).coerceIn(0f, 1f)

        val expectedByNow = (targetBooks.toFloat() * (daysElapsed.toFloat() / totalDaysInYear.toFloat())).roundToInt()
        val delta = completedBooks - expectedByNow
        val remainingBooks = (targetBooks - completedBooks).coerceAtLeast(0)
        val daysPerBook = if (remainingBooks > 0 && daysLeft > 0) (daysLeft / remainingBooks).coerceAtLeast(1) else 0

        val status = when {
            completedBooks >= targetBooks -> GoalPaceStatus.COMPLETED
            delta > 0 -> GoalPaceStatus.AHEAD
            delta < 0 -> GoalPaceStatus.CATCH_UP
            else -> GoalPaceStatus.ON_TRACK
        }

        val primary = "$completedBooks / $targetBooks books in $currentYear"
        val secondary = when {
            completedBooks >= targetBooks -> "Annual reading challenge completed!"
            delta > 0 -> "Ahead by +$delta book${if (delta == 1) "" else "s"} • ~1 book every ${daysPerBook}d"
            delta < 0 -> "${-delta} book${if (delta == -1) "" else "s"} behind pace • 1 every ${daysPerBook}d"
            else -> "Right on annual pace • 1 book every ${daysPerBook}d"
        }

        return GoalStatusSnapshot(
            goalWithMilestones = item,
            linkedBook = null,
            unit = GoalTargetUnit.BOOKS,
            todayTarget = 1,
            todayCompleted = if (completedBooks >= targetBooks) 1 else 0,
            sessionsPerDay = 1,
            perSessionTarget = 1,
            overallCurrent = completedBooks,
            overallTarget = targetBooks,
            overallProgress = progress,
            todayProgress = progress,
            activeMilestone = null,
            completedMilestonesCount = completedBooks,
            totalMilestonesCount = targetBooks,
            effectiveDueDateEpochDay = yearEnd,
            daysRemaining = daysLeft,
            scheduledSessionsRemaining = daysLeft,
            paceDelta = delta,
            nextSessionProjectedTarget = remainingBooks,
            streakDays = 0,
            isReadingDayToday = true,
            status = status,
            primarySummaryText = primary,
            secondaryDetailText = secondary,
            compactReaderPillText = "$currentYear: $completedBooks/$targetBooks books"
        )
    }

    private fun evaluateAcademicGoal(
        item: ReadingGoalWithMilestones,
        linkedBook: BookEntity?,
        logs: List<ReadingProgressLogEntity>,
        todayEpochDay: Long,
        epubMode: EpubPageMeasurementMode,
        wordsPerPage: Int
    ): GoalStatusSnapshot {
        val goal = item.goal
        val sortedMilestones = item.sortedMilestones
        val bookMetrics = linkedBook?.let { resolveBookMetrics(it, epubMode, wordsPerPage) }
        val bookLogs = logs.filter { it.bookId == goal.bookId }
        val todayBookLog = bookLogs.firstOrNull { it.dateEpochDay == todayEpochDay }

        // Determine active target checkpoint (multi-meeting automatically advances when user reads past earlier meetings)
        val activeMilestone: GoalMilestoneEntity?
        val unit: GoalTargetUnit
        val activeTargetValue: Int
        val nominalDueDate: Long
        val windowStartDay: Long
        val windowBaselineValue: Int
        val completedMilestonesCount: Int

        if (goal.typeEnum == ReadingGoalType.BOOK_MEETING_SCHEDULE && sortedMilestones.isNotEmpty()) {
            var completedCount = 0
            var foundActive: GoalMilestoneEntity? = null
            var prevTarget = goal.startBaselineValue
            var prevDueDay = goal.startDateEpochDay

            for (m in sortedMilestones) {
                val posForMilestone = currentPositionForUnit(bookMetrics, m.unitEnum)
                if (posForMilestone >= m.targetValue) {
                    completedCount++
                    prevTarget = m.targetValue
                    prevDueDay = m.dueDateEpochDay
                } else if (foundActive == null) {
                    foundActive = m
                    break
                }
            }

            completedMilestonesCount = completedCount
            activeMilestone = foundActive
            val ref = foundActive ?: sortedMilestones.last()
            unit = ref.unitEnum
            activeTargetValue = ref.targetValue.coerceAtLeast(1)
            nominalDueDate = ref.dueDateEpochDay
            windowStartDay = max(goal.startDateEpochDay, if (completedCount > 0) prevDueDay + 1L else goal.startDateEpochDay)
            windowBaselineValue = prevTarget.coerceAtLeast(0)
        } else {
            completedMilestonesCount = 0
            activeMilestone = null
            unit = if (goal.typeEnum == ReadingGoalType.FINISH_BOOK_BY_DATE && goal.unitEnum == GoalTargetUnit.BOOKS) {
                GoalTargetUnit.PAGES
            } else {
                goal.unitEnum
            }
            activeTargetValue = when (goal.typeEnum) {
                ReadingGoalType.FINISH_BOOK_BY_DATE -> {
                    if (unit == GoalTargetUnit.CHAPTERS) {
                        bookMetrics?.totalChapters ?: goal.targetValue.coerceAtLeast(1)
                    } else {
                        bookMetrics?.totalPages ?: goal.targetValue.coerceAtLeast(1)
                    }
                }
                else -> goal.targetValue.coerceAtLeast(1)
            }
            nominalDueDate = goal.dueDateEpochDay ?: (todayEpochDay + 14L)
            windowStartDay = goal.startDateEpochDay
            windowBaselineValue = goal.startBaselineValue.coerceAtLeast(0)
        }

        val currentPos = currentPositionForUnit(bookMetrics, unit)
        val rawTodayPages = (todayBookLog?.pagesReadDelta ?: 0).coerceAtLeast(0)
        val rawTodayChapters = (todayBookLog?.chaptersCompletedDelta ?: 0).coerceAtLeast(0)
        // Only credit reading performed AFTER the goal was created on its creation day
        val todayLoggedPages = if (todayEpochDay == goal.startDateEpochDay) {
            (rawTodayPages - goal.baselinePagesToday).coerceAtLeast(0)
        } else {
            rawTodayPages
        }
        val todayLoggedChapters = if (todayEpochDay == goal.startDateEpochDay) {
            (rawTodayChapters - goal.baselineChaptersToday).coerceAtLeast(0)
        } else {
            rawTodayChapters
        }
        val todayLogged = when (unit) {
            GoalTargetUnit.CHAPTERS -> todayLoggedChapters
            else -> todayLoggedPages
        }

        val allCompleted = if (goal.typeEnum == ReadingGoalType.BOOK_MEETING_SCHEDULE && sortedMilestones.isNotEmpty()) {
            activeMilestone == null
        } else {
            currentPos >= activeTargetValue
        }

        val overallTargetSpan = (activeTargetValue - windowBaselineValue).coerceAtLeast(1)
        val overallProgress = if (allCompleted) {
            1f
        } else {
            ((currentPos - windowBaselineValue).toFloat() / overallTargetSpan.toFloat()).coerceIn(0f, 1f)
        }

        val isReadingDay = isScheduledReadingDay(goal, todayEpochDay)
        val totalWindowSessions = countScheduledReadingDays(goal, windowStartDay, nominalDueDate).coerceAtLeast(1)
        val originalBasePace = ceil(overallTargetSpan.toDouble() / totalWindowSessions.toDouble()).toInt().coerceAtLeast(1)
        val elapsedSessionsIncludingToday = countScheduledReadingDays(goal, windowStartDay, minOf(todayEpochDay, nominalDueDate))
        val expectedByEndOfToday = (windowBaselineValue + originalBasePace * elapsedSessionsIncludingToday).coerceAtMost(activeTargetValue)

        val positionAtStartOfToday = (currentPos - todayLogged).coerceAtLeast(0)
        val remainingAtStartOfToday = (activeTargetValue - positionAtStartOfToday).coerceAtLeast(0)
        val remainingNow = (activeTargetValue - currentPos).coerceAtLeast(0)

        val remainingSessionsFromToday = countScheduledReadingDays(goal, todayEpochDay, nominalDueDate)
        val remainingSessionsAfterToday = countScheduledReadingDays(goal, todayEpochDay + 1L, nominalDueDate)

        // Apply automatic missed/over-reading adjustment policy
        val effectiveDueDate: Long
        val todayTarget: Int
        val nextSessionTarget: Int

        when {
            allCompleted -> {
                effectiveDueDate = nominalDueDate
                todayTarget = 0
                nextSessionTarget = 0
            }
            goal.policyEnum == PaceRebalancePolicy.SHIFT_DEADLINE_FORWARD -> {
                todayTarget = if (isReadingDay) minOf(originalBasePace, remainingAtStartOfToday) else 0
                effectiveDueDate = projectDueDateForRemaining(
                    goal = goal,
                    fromEpochDay = if (todayLogged >= todayTarget && isReadingDay) todayEpochDay + 1L else todayEpochDay,
                    remainingUnits = remainingNow,
                    unitsPerReadingDay = originalBasePace
                )
                nextSessionTarget = if (remainingNow > 0) minOf(originalBasePace, remainingNow) else 0
            }
            goal.policyEnum == PaceRebalancePolicy.ROLL_TO_NEXT_SESSION -> {
                effectiveDueDate = nominalDueDate
                todayTarget = if (!isReadingDay && todayEpochDay < nominalDueDate) {
                    0
                } else {
                    (expectedByEndOfToday - positionAtStartOfToday).coerceAtLeast(0).coerceAtMost(remainingAtStartOfToday)
                }
                nextSessionTarget = if (remainingNow <= 0) 0 else {
                    ceil(remainingNow.toDouble() / remainingSessionsAfterToday.coerceAtLeast(1).toDouble()).toInt()
                }
            }
            else -> { // REBALANCE_REMAINING (Confirmed default)
                effectiveDueDate = nominalDueDate
                todayTarget = when {
                    !isReadingDay && todayEpochDay < nominalDueDate && remainingSessionsAfterToday > 0 -> 0
                    else -> {
                        val divisor = remainingSessionsFromToday.coerceAtLeast(1)
                        ceil(remainingAtStartOfToday.toDouble() / divisor.toDouble()).toInt()
                    }
                }
                nextSessionTarget = if (remainingNow <= 0) 0 else {
                    ceil(remainingNow.toDouble() / remainingSessionsAfterToday.coerceAtLeast(1).toDouble()).toInt()
                }
            }
        }

        val sessionsToday = sessionsPerReadingDay(goal)
        val perSession = if (todayTarget > 0) {
            ceil(todayTarget.toDouble() / sessionsToday.toDouble()).toInt().coerceAtLeast(1)
        } else 0

        val daysRemaining = (effectiveDueDate - todayEpochDay).toInt()
        val paceDelta = currentPos - expectedByEndOfToday
        val todayProgress = when {
            allCompleted -> 1f
            todayTarget <= 0 -> if (todayLogged > 0) 1f else 0f
            else -> (todayLogged.toFloat() / todayTarget.toFloat()).coerceIn(0f, 1f)
        }

        val status = when {
            allCompleted -> GoalPaceStatus.COMPLETED
            daysRemaining < 0 -> GoalPaceStatus.OVERDUE
            !isReadingDay && todayTarget == 0 && todayLogged == 0 -> GoalPaceStatus.REST_DAY
            todayTarget > 0 && todayLogged >= todayTarget -> {
                if (paceDelta > 0 || todayLogged > todayTarget) GoalPaceStatus.AHEAD else GoalPaceStatus.ON_TRACK
            }
            paceDelta > 0 -> GoalPaceStatus.AHEAD
            todayTarget > originalBasePace || paceDelta < 0 -> GoalPaceStatus.CATCH_UP
            else -> GoalPaceStatus.ON_TRACK
        }

        // Companion page count metrics whenever an academic goal is tracked in chapters
        val companionPageCurrent: Int?
        val companionPageTarget: Int?
        val companionPageTodayCompleted: Int?
        val companionPageTodayTarget: Int?
        val companionPageNextTarget: Int?
        val companionPageLabel: String?

        if (unit == GoalTargetUnit.CHAPTERS && bookMetrics != null) {
            val curPg = bookMetrics.currentPage
            val targetPg = estimatePageForChapter(
                book = linkedBook,
                chapter1Based = activeTargetValue,
                totalPages = bookMetrics.totalPages,
                totalChapters = bookMetrics.totalChapters
            )
            val remPagesNow = (targetPg - curPg).coerceAtLeast(0)
            val pgAtStartOfToday = (curPg - todayLoggedPages).coerceAtLeast(0)
            val remPagesAtStartOfToday = (targetPg - pgAtStartOfToday).coerceAtLeast(0)
            val pgTodayGoal = when {
                allCompleted || todayTarget <= 0 || remPagesAtStartOfToday <= 0 -> 0
                else -> ceil(
                    remPagesAtStartOfToday.toDouble() / remainingSessionsFromToday.coerceAtLeast(1).toDouble()
                ).toInt().coerceAtLeast(1)
            }
            val pgNextGoal = if (remPagesNow <= 0) 0 else {
                ceil(
                    remPagesNow.toDouble() / remainingSessionsAfterToday.coerceAtLeast(1).toDouble()
                ).toInt().coerceAtLeast(1)
            }
            companionPageCurrent = curPg
            companionPageTarget = targetPg
            companionPageTodayCompleted = todayLoggedPages
            companionPageTodayTarget = pgTodayGoal
            companionPageNextTarget = pgNextGoal
            companionPageLabel = buildString {
                append("Pages: p. $curPg / $targetPg")
                if (pgTodayGoal > 0) {
                    append(" • ~$todayLoggedPages/$pgTodayGoal pg today")
                } else if (todayLoggedPages > 0) {
                    append(" • +$todayLoggedPages pg today")
                }
                append(" (${bookMetrics.sourceLabel})")
            }
        } else {
            companionPageCurrent = null
            companionPageTarget = null
            companionPageTodayCompleted = null
            companionPageTodayTarget = null
            companionPageNextTarget = null
            companionPageLabel = null
        }

        val u = unit.shortPlural
        val dueStr = EpochDayUtil.formatShortDate(effectiveDueDate)
        val checkpointPrefix = activeMilestone?.label?.take(22)?.let { "$it • " } ?: ""
        val sessionSplit = if (sessionsToday > 1 && todayTarget > 0) " ($sessionsToday×$perSession $u)" else ""
        val pgTodayTag = if (companionPageTodayTarget != null && companionPageTodayTarget > 0) {
            " (~${companionPageTodayCompleted ?: 0}/$companionPageTodayTarget pg)"
        } else ""
        val pgOverallTag = if (companionPageCurrent != null && companionPageTarget != null) {
            " (p. $companionPageCurrent/$companionPageTarget)"
        } else ""
        val pgNextTag = if (companionPageNextTarget != null && companionPageNextTarget > 0) {
            " (~$companionPageNextTarget pg)"
        } else ""

        val primary = when {
            allCompleted -> "Completed target ($currentPos/$activeTargetValue $u$pgOverallTag)"
            !isReadingDay && todayTarget == 0 -> "${checkpointPrefix}Rest day • Next: $nextSessionTarget $u$pgNextTag (Due $dueStr)"
            todayLogged >= todayTarget && todayTarget > 0 -> "${checkpointPrefix}Today done ($todayLogged/$todayTarget $u$pgTodayTag) • Due $dueStr"
            else -> "${checkpointPrefix}$todayLogged/$todayTarget $u$pgTodayTag today$sessionSplit"
        }

        val secondary = buildString {
            when {
                allCompleted -> append(
                    if (companionPageTarget != null) "All checkpoints reached • p. ${companionPageCurrent ?: companionPageTarget}/$companionPageTarget"
                    else "All checkpoints reached"
                )
                daysRemaining < 0 -> append("${-daysRemaining}d overdue • $remainingNow $u$pgOverallTag remaining")
                goal.policyEnum == PaceRebalancePolicy.SHIFT_DEADLINE_FORWARD && effectiveDueDate != nominalDueDate -> {
                    val shift = (effectiveDueDate - nominalDueDate).toInt()
                    val dir = if (shift > 0) "+${shift}d shifted" else "${-shift}d earlier"
                    append("Due $dueStr ($dir) • $currentPos/$activeTargetValue $u$pgOverallTag")
                }
                todayTarget > originalBasePace -> {
                    append("Catch-up +${todayTarget - originalBasePace} $u/day • $currentPos/$activeTargetValue $u$pgOverallTag by $dueStr")
                }
                paceDelta > 0 && nextSessionTarget < originalBasePace && remainingNow > 0 -> {
                    append("Ahead by +$paceDelta $u$pgOverallTag • Next day lowered to $nextSessionTarget $u$pgNextTag")
                }
                else -> {
                    append("$currentPos/$activeTargetValue $u$pgOverallTag • Due $dueStr (${daysRemaining}d left)")
                }
            }
        }

        val remainingToday = (todayTarget - todayLogged).coerceAtLeast(0)
        val remainingPagesToday = if (companionPageTodayTarget != null && companionPageTodayTarget > 0) {
            (companionPageTodayTarget - (companionPageTodayCompleted ?: 0)).coerceAtLeast(0)
        } else null
        val pgPillTag = if (remainingPagesToday != null && remainingPagesToday > 0) " (~$remainingPagesToday pg)" else ""

        val compactPill = when {
            allCompleted -> "Goal done ✓"
            activeMilestone != null && remainingToday == 0 -> "${activeMilestone.label.take(12)} today ✓"
            activeMilestone != null -> "${activeMilestone.label.take(12)}: $remainingToday $u$pgPillTag left"
            remainingToday == 0 && todayTarget > 0 -> "Today's pace done ✓"
            todayTarget == 0 -> "$remainingNow $u$pgOverallTag to $dueStr"
            else -> "$remainingToday $u$pgPillTag left • $dueStr"
        }

        val logsByDay = bookLogs
            .filter { it.dateEpochDay >= goal.startDateEpochDay }
            .groupBy { it.dateEpochDay }
            .mapValues { (day, list) ->
                val rawPages = list.sumOf { it.pagesReadDelta }
                val rawChaps = list.sumOf { it.chaptersCompletedDelta }
                if (day == goal.startDateEpochDay) {
                    (rawPages - goal.baselinePagesToday).coerceAtLeast(0) +
                        (rawChaps - goal.baselineChaptersToday).coerceAtLeast(0)
                } else {
                    (rawPages + rawChaps).coerceAtLeast(0)
                }
            }

        return GoalStatusSnapshot(
            goalWithMilestones = item,
            linkedBook = linkedBook,
            unit = unit,
            todayTarget = todayTarget,
            todayCompleted = todayLogged,
            sessionsPerDay = sessionsToday,
            perSessionTarget = perSession,
            overallCurrent = currentPos,
            overallTarget = activeTargetValue,
            overallProgress = overallProgress,
            todayProgress = todayProgress,
            activeMilestone = activeMilestone,
            completedMilestonesCount = completedMilestonesCount,
            totalMilestonesCount = sortedMilestones.size,
            effectiveDueDateEpochDay = effectiveDueDate,
            daysRemaining = daysRemaining,
            scheduledSessionsRemaining = remainingSessionsFromToday.coerceAtLeast(0),
            paceDelta = paceDelta,
            nextSessionProjectedTarget = nextSessionTarget,
            streakDays = calculateStreak(goal, logsByDay, todayEpochDay),
            isReadingDayToday = isReadingDay,
            status = status,
            primarySummaryText = primary,
            secondaryDetailText = secondary,
            compactReaderPillText = compactPill,
            companionPageCurrent = companionPageCurrent,
            companionPageTarget = companionPageTarget,
            companionPageTodayCompleted = companionPageTodayCompleted,
            companionPageTodayTarget = companionPageTodayTarget,
            companionPageLabel = companionPageLabel
        )
    }

    private fun currentPositionForUnit(metrics: BookPageMetrics?, unit: GoalTargetUnit): Int {
        if (metrics == null) return 0
        return when (unit) {
            GoalTargetUnit.CHAPTERS -> metrics.currentChapter1Based
            else -> metrics.currentPage
        }
    }

    private fun calculateStreak(
        goal: ReadingGoalEntity,
        logsByDay: Map<Long, Int>,
        todayEpochDay: Long
    ): Int {
        var streak = 0
        var day = todayEpochDay
        val minDay = max(goal.startDateEpochDay, todayEpochDay - 365L)
        // If today hasn't been logged yet, start streak count from yesterday so streaks don't vanish at 8 AM
        if ((logsByDay[day] ?: 0) <= 0) {
            day -= 1L
        }
        while (day >= minDay) {
            if (!isScheduledReadingDay(goal, day)) {
                day -= 1L
                continue
            }
            if ((logsByDay[day] ?: 0) > 0) {
                streak++
                day -= 1L
            } else {
                break
            }
        }
        return streak
    }

    fun formatIntervalBadge(goal: ReadingGoalEntity): String {
        return when (goal.intervalEnum) {
            ReadingIntervalType.TIMES_PER_DAY -> {
                if (goal.intervalCount <= 1) "1× daily" else "${goal.intervalCount}× per day"
            }
            ReadingIntervalType.TIMES_EVERY_N_DAYS -> {
                "${goal.intervalCount}× every ${goal.intervalSpanDays}d"
            }
            ReadingIntervalType.TIMES_PER_WEEK -> {
                val mask = goal.activeWeekdaysMask and 0b1111111
                if (mask != 0 && mask != 0b1111111) {
                    val days = (0..6).filter { ((mask shr it) and 1) == 1 }
                        .map { EpochDayUtil.weekdayShortLabel(it).take(2) }
                    "${days.size}×/wk (${days.joinToString("/")})"
                } else {
                    "${goal.intervalCount}× per week"
                }
            }
        }
    }
}
