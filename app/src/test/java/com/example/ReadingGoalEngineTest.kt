package com.example

import com.example.data.EpochDayUtil
import com.example.data.GoalPaceStatus
import com.example.data.ReadingGoalEngine
import com.example.data.local.BookEntity
import com.example.data.local.EpubPageMeasurementMode
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.GoalTargetUnit
import com.example.data.local.PaceRebalancePolicy
import com.example.data.local.ReadingGoalEntity
import com.example.data.local.ReadingGoalType
import com.example.data.local.ReadingGoalWithMilestones
import com.example.data.local.ReadingIntervalType
import com.example.data.local.ReadingProgressLogEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingGoalEngineTest {

    private fun sampleEpub(
        id: Long = 10L,
        progress: Float = 0f,
        chapterIndex: Int = 0,
        totalChapters: Int = 20,
        printPages: Int? = 300,
        estimatedWords: Int = 82_500 // 300 pages @ 275 w/pg
    ) = BookEntity(
        id = id,
        profileId = 1L,
        title = "The Ethics of Inquiry",
        author = "A. Scholar",
        format = "epub",
        filePath = "/tmp/book_$id.epub",
        currentChapterIndex = chapterIndex,
        currentPageIndex = 0,
        totalPages = totalChapters,
        progressPercent = progress,
        printPageCount = printPages,
        printEditionLabel = if (printPages != null) "Trade Paperback ($printPages pp.)" else null,
        estimatedWordCount = estimatedWords
    )

    @Test
    fun resolveBookMetrics_respectsPaperbackSyncAndStandardizedWords() {
        val book = sampleEpub(progress = 0.5f, printPages = 400, estimatedWords = 55_000)

        val paperback = ReadingGoalEngine.resolveBookMetrics(
            book = book,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )
        assertEquals(400, paperback.totalPages)
        assertEquals(200, paperback.currentPage)

        val standardized = ReadingGoalEngine.resolveBookMetrics(
            book = book,
            epubMode = EpubPageMeasurementMode.STANDARDIZED_WORDS,
            wordsPerPage = 250
        )
        assertEquals(220, standardized.totalPages)
        assertEquals(110, standardized.currentPage)

        val fallback = ReadingGoalEngine.resolveBookMetrics(
            book = book.copy(printPageCount = null, printEditionLabel = null),
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )
        assertEquals(200, fallback.totalPages)
        assertEquals(100, fallback.currentPage)
    }

    @Test
    fun dailyPagesAnyBook_supportsMultipleSessionsPerDayAndStreak() {
        val today = EpochDayUtil.epochDayOf(2026, 3, 15)
        val goal = ReadingGoalEntity(
            id = 1L,
            profileId = 1L,
            title = "Daily Reading",
            goalType = ReadingGoalType.DAILY_PAGES_ANY.name,
            targetUnit = GoalTargetUnit.PAGES.name,
            targetValue = 30,
            startDateEpochDay = today - 2,
            intervalType = ReadingIntervalType.TIMES_PER_DAY.name,
            intervalCount = 2,
            intervalSpanDays = 1
        )
        val logs = listOf(
            ReadingProgressLogEntity(profileId = 1L, bookId = 10L, dateEpochDay = today - 2, pagesReadDelta = 30),
            ReadingProgressLogEntity(profileId = 1L, bookId = 11L, dateEpochDay = today - 1, pagesReadDelta = 30),
            ReadingProgressLogEntity(profileId = 1L, bookId = 10L, dateEpochDay = today, pagesReadDelta = 15)
        )

        val snap = ReadingGoalEngine.evaluateGoal(
            item = ReadingGoalWithMilestones(goal, emptyList()),
            allBooks = listOf(sampleEpub()),
            logs = logs,
            todayEpochDay = today,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )

        assertEquals(30, snap.todayTarget)
        assertEquals(15, snap.todayCompleted)
        assertEquals(2, snap.sessionsPerDay)
        assertEquals(15, snap.perSessionTarget)
        assertEquals(3, snap.streakDays)
        assertEquals(GoalPaceStatus.ON_TRACK, snap.status)

        // Now verify automatic catch-up when a prior scheduled day in the week was missed
        val missedDayGoal = goal.copy(startDateEpochDay = today - 4)
        val catchUpSnap = ReadingGoalEngine.evaluateGoal(
            item = ReadingGoalWithMilestones(missedDayGoal, emptyList()),
            allBooks = listOf(sampleEpub()),
            logs = logs,
            todayEpochDay = today,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )
        assertTrue(catchUpSnap.todayTarget > 30)
        assertEquals(GoalPaceStatus.CATCH_UP, catchUpSnap.status)
    }

    @Test
    fun academicFinishBook_rebalancesUpwardWhenDaysMissedAndDownwardWhenOverReading() {
        val start = EpochDayUtil.epochDayOf(2026, 4, 1)
        val due = start + 9 // 10 reading days total for 200 pages => baseline 20 pg/day
        val bookBase = sampleEpub(id = 20L, progress = 0f, printPages = 200)
        val goal = ReadingGoalEntity(
            id = 2L,
            profileId = 1L,
            bookId = 20L,
            title = "Finish Seminar Book",
            goalType = ReadingGoalType.FINISH_BOOK_BY_DATE.name,
            targetUnit = GoalTargetUnit.PAGES.name,
            targetValue = 200,
            startDateEpochDay = start,
            dueDateEpochDay = due,
            intervalType = ReadingIntervalType.TIMES_PER_DAY.name,
            intervalCount = 1,
            intervalSpanDays = 1,
            rebalancePolicy = PaceRebalancePolicy.REBALANCE_REMAINING.name
        )

        // Day 6 (5 days missed, progress still 0%): 5 remaining days (days 5..9 inclusive) => 200 / 5 = 40 pg/day!
        val missedSnap = ReadingGoalEngine.evaluateGoal(
            item = ReadingGoalWithMilestones(goal, emptyList()),
            allBooks = listOf(bookBase),
            logs = emptyList(),
            todayEpochDay = start + 5,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )
        assertEquals(40, missedSnap.todayTarget)
        assertEquals(GoalPaceStatus.CATCH_UP, missedSnap.status)
        assertTrue(missedSnap.paceDelta < 0)

        // Over-reading scenario: on Day 4, user already reached 75% (150/200 pp), 6 remaining days => ceil(50/6) = 9 pg/day!
        val aheadBook = bookBase.copy(progressPercent = 0.75f)
        val aheadSnap = ReadingGoalEngine.evaluateGoal(
            item = ReadingGoalWithMilestones(goal, emptyList()),
            allBooks = listOf(aheadBook),
            logs = emptyList(),
            todayEpochDay = start + 4,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )
        assertEquals(9, aheadSnap.todayTarget)
        assertEquals(GoalPaceStatus.AHEAD, aheadSnap.status)
        assertTrue(aheadSnap.paceDelta > 0)
    }

    @Test
    fun academicMeetingSchedule_advancesAutomaticallyWhenMeetingOneSurpassed() {
        val start = EpochDayUtil.epochDayOf(2026, 5, 1)
        val book = sampleEpub(id = 30L, progress = 0.40f, chapterIndex = 7, totalChapters = 20, printPages = 300) // page 120
        val goal = ReadingGoalEntity(
            id = 3L,
            profileId = 1L,
            bookId = 30L,
            title = "Philosophy Seminar",
            goalType = ReadingGoalType.BOOK_MEETING_SCHEDULE.name,
            targetUnit = GoalTargetUnit.PAGES.name,
            targetValue = 300,
            startDateEpochDay = start,
            dueDateEpochDay = start + 20,
            intervalType = ReadingIntervalType.TIMES_PER_DAY.name,
            intervalCount = 1,
            rebalancePolicy = PaceRebalancePolicy.REBALANCE_REMAINING.name
        )
        val milestones = listOf(
            GoalMilestoneEntity(id = 101L, goalId = 3L, orderIndex = 0, label = "1st Meeting", targetUnit = GoalTargetUnit.PAGES.name, targetValue = 100, dueDateEpochDay = start + 5),
            GoalMilestoneEntity(id = 102L, goalId = 3L, orderIndex = 1, label = "2nd Meeting", targetUnit = GoalTargetUnit.PAGES.name, targetValue = 200, dueDateEpochDay = start + 12),
            GoalMilestoneEntity(id = 103L, goalId = 3L, orderIndex = 2, label = "Final Meeting", targetUnit = GoalTargetUnit.PAGES.name, targetValue = 300, dueDateEpochDay = start + 20)
        )

        val snap = ReadingGoalEngine.evaluateGoal(
            item = ReadingGoalWithMilestones(goal, milestones),
            allBooks = listOf(book),
            logs = emptyList(),
            todayEpochDay = start + 4,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )

        // Because user is at page 120 (> 100), 1st Meeting is automatically complete and active milestone is 2nd Meeting!
        assertEquals(1, snap.completedMilestonesCount)
        assertEquals(3, snap.totalMilestonesCount)
        assertEquals("2nd Meeting", snap.activeMilestone?.label)
        assertEquals(start + 12, snap.effectiveDueDateEpochDay)
        // Remaining to 200 is 80 pages across 9 days (start+4 .. start+12 inclusive) => ceil(80/9) = 9 pg/day
        assertEquals(9, snap.todayTarget)
    }

    @Test
    fun intervals_everyNDaysAndCustomWeekdaysRespectRestDays() {
        val monday = EpochDayUtil.epochDayOf(2026, 3, 2) // 2026-03-02 is Monday (index 0)
        assertEquals(0, EpochDayUtil.dayOfWeekMon0(monday))

        // Every 2 days starting Monday: Monday = reading day, Tuesday = rest day, Wednesday = reading day
        val every2Goal = ReadingGoalEntity(
            id = 4L,
            profileId = 1L,
            title = "Alternate Day Reading",
            goalType = ReadingGoalType.DAILY_PAGES_ANY.name,
            targetUnit = GoalTargetUnit.PAGES.name,
            targetValue = 25,
            startDateEpochDay = monday,
            intervalType = ReadingIntervalType.TIMES_EVERY_N_DAYS.name,
            intervalCount = 1,
            intervalSpanDays = 2
        )
        assertTrue(ReadingGoalEngine.isScheduledReadingDay(every2Goal, monday))
        assertFalse(ReadingGoalEngine.isScheduledReadingDay(every2Goal, monday + 1))
        assertTrue(ReadingGoalEngine.isScheduledReadingDay(every2Goal, monday + 2))

        // 3x/week on Mon (bit 0), Wed (bit 2), Fri (bit 4) => mask = 0b0010101 = 21
        val mwfGoal = every2Goal.copy(
            intervalType = ReadingIntervalType.TIMES_PER_WEEK.name,
            intervalCount = 3,
            activeWeekdaysMask = (1 shl 0) or (1 shl 2) or (1 shl 4)
        )
        assertTrue(ReadingGoalEngine.isScheduledReadingDay(mwfGoal, monday))       // Mon
        assertFalse(ReadingGoalEngine.isScheduledReadingDay(mwfGoal, monday + 1))  // Tue
        assertTrue(ReadingGoalEngine.isScheduledReadingDay(mwfGoal, monday + 2))   // Wed
        assertFalse(ReadingGoalEngine.isScheduledReadingDay(mwfGoal, monday + 3))  // Thu
        assertTrue(ReadingGoalEngine.isScheduledReadingDay(mwfGoal, monday + 4))   // Fri
    }

    @Test
    fun annualBooksGoal_countsCompletedBooksThisYearPlusManualOffset() {
        val today = EpochDayUtil.epochDayOf(2026, 6, 10)
        val nowMs = System.currentTimeMillis()
        val finishedBook = sampleEpub(id = 40L, progress = 0.99f).copy(lastReadAt = nowMs)
        val inProgressBook = sampleEpub(id = 41L, progress = 0.45f).copy(lastReadAt = nowMs)
        val goal = ReadingGoalEntity(
            id = 5L,
            profileId = 1L,
            title = "2026 Reading Challenge",
            goalType = ReadingGoalType.ANNUAL_BOOKS.name,
            targetUnit = GoalTargetUnit.BOOKS.name,
            targetValue = 12,
            startDateEpochDay = EpochDayUtil.epochDayOf(2026, 1, 1),
            manualBooksOffset = 2
        )

        val snap = ReadingGoalEngine.evaluateGoal(
            item = ReadingGoalWithMilestones(goal, emptyList()),
            allBooks = listOf(finishedBook, inProgressBook),
            logs = emptyList(),
            todayEpochDay = today,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )

        // 1 finished in-app book + 2 manual books = 3 / 12
        assertEquals(3, snap.overallCurrent)
        assertEquals(12, snap.overallTarget)
    }

    @Test
    fun dailyGoal_onlyCreditsReadingDoneAfterGoalCreation() {
        val today = EpochDayUtil.epochDayOf(2026, 7, 10)
        // User already read 20 pages earlier today BEFORE creating a 25-page daily goal
        val goal = ReadingGoalEntity(
            id = 6L,
            profileId = 1L,
            title = "Read 25 pages daily",
            goalType = ReadingGoalType.DAILY_PAGES_ANY.name,
            targetUnit = GoalTargetUnit.PAGES.name,
            targetValue = 25,
            baselinePagesToday = 20,
            startDateEpochDay = today,
            intervalType = ReadingIntervalType.TIMES_PER_DAY.name,
            intervalCount = 1
        )

        // Immediately after creation (log still at 20 from earlier today) -> 0 pages credited!
        val beforeReadingMore = ReadingGoalEngine.evaluateGoal(
            item = ReadingGoalWithMilestones(goal, emptyList()),
            allBooks = listOf(sampleEpub()),
            logs = listOf(
                ReadingProgressLogEntity(profileId = 1L, bookId = 10L, dateEpochDay = today - 1, pagesReadDelta = 30),
                ReadingProgressLogEntity(profileId = 1L, bookId = 10L, dateEpochDay = today, pagesReadDelta = 20)
            ),
            todayEpochDay = today,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )
        assertEquals(0, beforeReadingMore.todayCompleted)
        assertEquals(25, beforeReadingMore.todayTarget)
        assertEquals(0, beforeReadingMore.streakDays)

        // After reading 12 more pages post-creation (daily log now 32) -> 12 pages credited!
        val afterReadingMore = ReadingGoalEngine.evaluateGoal(
            item = ReadingGoalWithMilestones(goal, emptyList()),
            allBooks = listOf(sampleEpub()),
            logs = listOf(
                ReadingProgressLogEntity(profileId = 1L, bookId = 10L, dateEpochDay = today, pagesReadDelta = 32)
            ),
            todayEpochDay = today,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )
        assertEquals(12, afterReadingMore.todayCompleted)
        assertEquals(1, afterReadingMore.streakDays)

        // Next day: baseline no longer subtracted on today + 1
        val nextDay = ReadingGoalEngine.evaluateGoal(
            item = ReadingGoalWithMilestones(goal, emptyList()),
            allBooks = listOf(sampleEpub()),
            logs = listOf(
                ReadingProgressLogEntity(profileId = 1L, bookId = 10L, dateEpochDay = today, pagesReadDelta = 45),
                ReadingProgressLogEntity(profileId = 1L, bookId = 10L, dateEpochDay = today + 1, pagesReadDelta = 18)
            ),
            todayEpochDay = today + 1,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )
        assertEquals(18, nextDay.todayCompleted)
        assertEquals(2, nextDay.streakDays)
    }

    @Test
    fun chapterAcademicGoal_showsCompanionPageCountsAndRespectsCreationBaseline() {
        val start = EpochDayUtil.epochDayOf(2026, 8, 1)
        // 4 chapters with unequal word weights: 10%, 20%, 30%, 40% of a 200-page paperback
        // Cumulative end pages: Ch1 -> 20, Ch2 -> 60, Ch3 -> 120, Ch4 -> 200
        val weightedBook = sampleEpub(
            id = 50L,
            progress = 0.10f, // at page 20, end of Ch 1
            chapterIndex = 0,
            totalChapters = 4,
            printPages = 200
        ).copy(
            lastReadAt = System.currentTimeMillis(),
            chapterWordCountsCsv = "1000,2000,3000,4000"
        )

        assertEquals(20, ReadingGoalEngine.estimatePageForChapter(weightedBook, 1, 200, 4))
        assertEquals(60, ReadingGoalEngine.estimatePageForChapter(weightedBook, 2, 200, 4))
        assertEquals(120, ReadingGoalEngine.estimatePageForChapter(weightedBook, 3, 200, 4))
        assertEquals(200, ReadingGoalEngine.estimatePageForChapter(weightedBook, 4, 200, 4))

        // Goal created after already reading 20 pages / 1 chapter earlier today; finish to Ch 3 (p. 120) in 4 days
        val goal = ReadingGoalEntity(
            id = 7L,
            profileId = 1L,
            bookId = 50L,
            title = "Seminar Chapters 1-3",
            goalType = ReadingGoalType.BOOK_TARGET_BY_DATE.name,
            targetUnit = GoalTargetUnit.CHAPTERS.name,
            targetValue = 3,
            startBaselineValue = 1,
            baselinePagesToday = 20,
            baselineChaptersToday = 1,
            startDateEpochDay = start,
            dueDateEpochDay = start + 3, // 4 scheduled reading days (start .. start+3)
            intervalType = ReadingIntervalType.TIMES_PER_DAY.name,
            intervalCount = 1,
            rebalancePolicy = PaceRebalancePolicy.REBALANCE_REMAINING.name
        )

        val snap = ReadingGoalEngine.evaluateGoal(
            item = ReadingGoalWithMilestones(goal, emptyList()),
            allBooks = listOf(weightedBook),
            logs = listOf(
                ReadingProgressLogEntity(
                    profileId = 1L,
                    bookId = 50L,
                    dateEpochDay = start,
                    pagesReadDelta = 20,
                    chaptersCompletedDelta = 1
                )
            ),
            todayEpochDay = start,
            epubMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
            wordsPerPage = 275
        )

        // Creation-day baseline excluded -> 0 chapters and 0 pages credited yet today
        assertEquals(0, snap.todayCompleted)
        assertEquals(0, snap.companionPageTodayCompleted)
        // Companion page counts: currently p. 20, target Ch 3 = p. 120, remaining 100 pages / 4 days = 25 pg/day
        assertEquals(20, snap.companionPageCurrent)
        assertEquals(120, snap.companionPageTarget)
        assertEquals(25, snap.companionPageTodayTarget)
        assertTrue(snap.primarySummaryText.contains("25 pg"))
        assertTrue(snap.secondaryDetailText.contains("p. 20/120"))
        assertTrue(snap.compactReaderPillText.contains("25 pg"))
        assertTrue(snap.companionPageLabel?.contains("p. 20 / 120") == true)
    }
}
