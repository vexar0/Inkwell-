package com.example.data

import android.content.Context
import com.example.data.local.BookEntity
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.GoalTargetUnit
import com.example.data.local.PaceRebalancePolicy
import com.example.data.local.PreferencesRepository
import com.example.data.local.ReadingGoalDao
import com.example.data.local.ReadingGoalEntity
import com.example.data.local.ReadingGoalType
import com.example.data.local.ReadingGoalWithMilestones
import com.example.data.local.ReadingIntervalType
import com.example.data.local.ReadingProgressLogEntity
import com.example.data.remote.OpenLibraryRepository
import com.example.data.remote.PaperbackEditionOption
import com.example.notifications.GoalNotificationHelper
import com.example.reader.EpubEngine
import com.example.widget.InkwellGoalsWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

data class MilestoneDraft(
    val label: String,
    val targetUnit: GoalTargetUnit,
    val targetValue: Int,
    val dueDateEpochDay: Long
)

data class BookTocChapterOption(
    val chapterNumber1Based: Int,
    val title: String,
    val estimatedPages: Int,
    val cumulativeEndPage: Int
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReadingGoalRepository(
    private val context: Context,
    private val goalDao: ReadingGoalDao,
    private val libraryRepository: LibraryRepository,
    private val openLibraryRepository: OpenLibraryRepository,
    private val preferencesRepository: PreferencesRepository
) {

    fun observeSnapshotsForActiveProfile(): Flow<List<GoalStatusSnapshot>> {
        val activeProfileFlow = preferencesRepository.activeProfileIdFlow.distinctUntilChanged()
        val goalPrefsFlow = preferencesRepository.preferencesFlow.map { it.goals }.distinctUntilChanged()

        return activeProfileFlow.flatMapLatest { profileId ->
            val today = EpochDayUtil.todayEpochDay()
            combine(
                goalDao.observeActiveGoalsWithMilestones(profileId),
                libraryRepository.observeBooksForProfile(profileId),
                goalDao.observeRecentLogs(profileId, today - 90L),
                goalPrefsFlow
            ) { goals, books, logs, goalPrefs ->
                val currentToday = EpochDayUtil.todayEpochDay()
                goals.map { item ->
                    ReadingGoalEngine.evaluateGoal(
                        item = item,
                        allBooks = books,
                        logs = logs,
                        todayEpochDay = currentToday,
                        epubMode = goalPrefs.epubPageMode,
                        wordsPerPage = goalPrefs.wordsPerPage
                    )
                }.sortedWith(
                    compareBy<GoalStatusSnapshot> { it.status == GoalPaceStatus.COMPLETED }
                        .thenByDescending { it.goal.typeEnum.isAcademic && (it.daysRemaining ?: 999) <= 7 }
                        .thenBy { it.effectiveDueDateEpochDay ?: Long.MAX_VALUE }
                        .thenByDescending { it.goal.createdAt }
                )
            }
        }
    }

    suspend fun getSnapshotsForProfile(profileId: Long): List<GoalStatusSnapshot> {
        val today = EpochDayUtil.todayEpochDay()
        val prefs = preferencesRepository.preferencesFlow.first()
        val goals = goalDao.getActiveGoalsWithMilestones(profileId)
        val books = libraryRepository.observeBooksForProfile(profileId).first()
        val logs = goalDao.getRecentLogs(profileId, today - 90L)
        return goals.map { item ->
            ReadingGoalEngine.evaluateGoal(
                item = item,
                allBooks = books,
                logs = logs,
                todayEpochDay = today,
                epubMode = prefs.goals.epubPageMode,
                wordsPerPage = prefs.goals.wordsPerPage
            )
        }
    }

    suspend fun saveGoal(
        existingGoalId: Long = 0L,
        title: String,
        goalType: ReadingGoalType,
        bookId: Long?,
        targetUnit: GoalTargetUnit,
        targetValue: Int,
        dueDateEpochDay: Long?,
        intervalType: ReadingIntervalType,
        intervalCount: Int,
        intervalSpanDays: Int,
        activeWeekdaysMask: Int,
        rebalancePolicy: PaceRebalancePolicy,
        milestones: List<MilestoneDraft> = emptyList(),
        manualBooksOffset: Int = 0
    ): Long {
        val prefs = preferencesRepository.preferencesFlow.first()
        val profileId = prefs.activeProfileId
        val today = EpochDayUtil.todayEpochDay()

        val existing = if (existingGoalId > 0L) goalDao.getGoalWithMilestones(existingGoalId) else null
        val linkedBook = bookId?.let { libraryRepository.getBook(it) }
        val baseline = existing?.goal?.startBaselineValue ?: run {
            if (linkedBook != null && goalType.isAcademic) {
                val metrics = ReadingGoalEngine.resolveBookMetrics(
                    book = linkedBook,
                    epubMode = prefs.goals.epubPageMode,
                    wordsPerPage = prefs.goals.wordsPerPage
                )
                val effectiveUnit = milestones.firstOrNull()?.targetUnit ?: targetUnit
                if (effectiveUnit == GoalTargetUnit.CHAPTERS) metrics.currentChapter1Based else metrics.currentPage
            } else {
                0
            }
        }

        // Capture reading already logged earlier today so daily progress only counts reading AFTER goal creation
        val (baselinePagesToday, baselineChaptersToday) = if (existing != null) {
            existing.goal.baselinePagesToday to existing.goal.baselineChaptersToday
        } else {
            val todaysLogs = goalDao.getRecentLogs(profileId, today)
                .filter { it.dateEpochDay == today }
            val scopedLogs = if (goalType.requiresBook && bookId != null) {
                todaysLogs.filter { it.bookId == bookId }
            } else {
                todaysLogs
            }
            scopedLogs.sumOf { it.pagesReadDelta }.coerceAtLeast(0) to
                scopedLogs.sumOf { it.chaptersCompletedDelta }.coerceAtLeast(0)
        }

        val resolvedTitle = title.trim().ifBlank {
            when (goalType) {
                ReadingGoalType.DAILY_PAGES_ANY -> "Read $targetValue pages daily"
                ReadingGoalType.DAILY_PAGES_BOOK -> "${linkedBook?.title ?: "Book"} daily pace"
                ReadingGoalType.ANNUAL_BOOKS -> "${EpochDayUtil.yearOf(today)} Reading Challenge"
                ReadingGoalType.BOOK_TARGET_BY_DATE -> linkedBook?.title ?: "Assigned Reading"
                ReadingGoalType.BOOK_MEETING_SCHEDULE -> "${linkedBook?.title ?: "Course"} Syllabus"
                ReadingGoalType.FINISH_BOOK_BY_DATE -> "Finish ${linkedBook?.title ?: "Book"}"
            }
        }

        val entity = ReadingGoalEntity(
            id = existingGoalId,
            profileId = profileId,
            bookId = if (goalType.requiresBook) bookId else null,
            title = resolvedTitle,
            goalType = goalType.name,
            targetUnit = targetUnit.name,
            targetValue = targetValue.coerceAtLeast(1),
            startBaselineValue = baseline,
            baselinePagesToday = baselinePagesToday,
            baselineChaptersToday = baselineChaptersToday,
            startDateEpochDay = existing?.goal?.startDateEpochDay ?: today,
            dueDateEpochDay = dueDateEpochDay,
            intervalType = intervalType.name,
            intervalCount = intervalCount.coerceIn(1, 7),
            intervalSpanDays = intervalSpanDays.coerceIn(1, 30),
            activeWeekdaysMask = activeWeekdaysMask and 0b1111111,
            rebalancePolicy = rebalancePolicy.name,
            manualBooksOffset = manualBooksOffset.coerceAtLeast(0),
            isArchived = false,
            createdAt = existing?.goal?.createdAt ?: System.currentTimeMillis(),
            completedAt = existing?.goal?.completedAt
        )

        val milestoneEntities = if (goalType == ReadingGoalType.BOOK_MEETING_SCHEDULE) {
            milestones.sortedBy { it.dueDateEpochDay }.mapIndexed { idx, draft ->
                GoalMilestoneEntity(
                    goalId = existingGoalId,
                    orderIndex = idx,
                    label = draft.label.trim().ifBlank { "Meeting ${idx + 1}" },
                    targetUnit = draft.targetUnit.name,
                    targetValue = draft.targetValue.coerceAtLeast(1),
                    dueDateEpochDay = draft.dueDateEpochDay
                )
            }
        } else {
            emptyList()
        }

        val savedId = goalDao.upsertGoalWithMilestones(entity, milestoneEntities)
        runCatching { InkwellGoalsWidgetUpdater.refreshAll(context) }
        return savedId
    }

    suspend fun deleteGoal(goalId: Long) {
        goalDao.deleteGoalById(goalId)
        runCatching { InkwellGoalsWidgetUpdater.refreshAll(context) }
    }

    suspend fun adjustAnnualManualOffset(goalId: Long, delta: Int) {
        val current = goalDao.getGoalWithMilestones(goalId)?.goal ?: return
        val next = (current.manualBooksOffset + delta).coerceAtLeast(0)
        goalDao.updateManualBooksOffset(goalId, next)
        runCatching { InkwellGoalsWidgetUpdater.refreshAll(context) }
    }

    /**
     * Records live page/chapter advancement from ReaderScreen, updates daily logs,
     * detects newly completed goals/milestones, triggers milestone alerts if configured,
     * and pushes an instant refresh to the Boox Palma 2 Pro Glance widget.
     *
     * Returns an optional short celebration banner text for the in-reader HUD.
     */
    suspend fun recordProgressFromReader(
        beforeBook: BookEntity,
        afterBook: BookEntity,
        screenPageDelta: Int = 0
    ): String? {
        val prefs = preferencesRepository.preferencesFlow.first()
        val goalPrefs = prefs.goals
        val profileId = afterBook.profileId
        val today = EpochDayUtil.todayEpochDay()

        val beforeMetrics = ReadingGoalEngine.resolveBookMetrics(beforeBook, goalPrefs.epubPageMode, goalPrefs.wordsPerPage)
        val afterMetrics = ReadingGoalEngine.resolveBookMetrics(afterBook, goalPrefs.epubPageMode, goalPrefs.wordsPerPage)

        val computedPageDelta = if (goalPrefs.epubPageMode == com.example.data.local.EpubPageMeasurementMode.SCREEN_PAGES &&
            !afterBook.format.equals("pdf", true)
        ) {
            screenPageDelta.coerceAtLeast(0)
        } else {
            (afterMetrics.currentPage - beforeMetrics.currentPage).coerceAtLeast(0)
        }
        val chapterDelta = (afterMetrics.currentChapter1Based - beforeMetrics.currentChapter1Based).coerceAtLeast(0)

        if (computedPageDelta == 0 && chapterDelta == 0 && afterBook.progressPercent <= beforeBook.progressPercent) {
            return null
        }

        // Evaluate goals BEFORE updating the log so we can detect newly crossed completions
        val goals = goalDao.getActiveGoalsWithMilestones(profileId)
        val allBooksBefore = libraryRepository.observeBooksForProfile(profileId).first()
        val logsBefore = goalDao.getRecentLogs(profileId, today - 90L)
        val completedBefore = goals.associate { item ->
            val snap = ReadingGoalEngine.evaluateGoal(
                item = item,
                allBooks = allBooksBefore.map { if (it.id == beforeBook.id) beforeBook else it },
                logs = logsBefore,
                todayEpochDay = today,
                epubMode = goalPrefs.epubPageMode,
                wordsPerPage = goalPrefs.wordsPerPage
            )
            item.goal.id to (snap.isCompletedToday to snap.completedMilestonesCount)
        }

        val existingLog = goalDao.getLogForBookAndDay(profileId, afterBook.id, today)
        val updatedLog = if (existingLog != null) {
            existingLog.copy(
                pagesReadDelta = (existingLog.pagesReadDelta + computedPageDelta).coerceAtLeast(0),
                chaptersCompletedDelta = (existingLog.chaptersCompletedDelta + chapterDelta).coerceAtLeast(0),
                endPageNumber = afterMetrics.currentPage,
                endChapterIndex = afterBook.currentChapterIndex,
                endProgressPercent = afterBook.progressPercent,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            ReadingProgressLogEntity(
                profileId = profileId,
                bookId = afterBook.id,
                dateEpochDay = today,
                pagesReadDelta = computedPageDelta,
                chaptersCompletedDelta = chapterDelta,
                endPageNumber = afterMetrics.currentPage,
                endChapterIndex = afterBook.currentChapterIndex,
                endProgressPercent = afterBook.progressPercent,
                updatedAt = System.currentTimeMillis()
            )
        }
        goalDao.upsertLog(updatedLog)

        // Re-evaluate after updating log to detect milestone / daily completion celebrations
        val logsAfter = goalDao.getRecentLogs(profileId, today - 90L)
        var celebrationHud: String? = null
        for (item in goals) {
            val prev = completedBefore[item.goal.id] ?: (false to 0)
            val snapAfter = ReadingGoalEngine.evaluateGoal(
                item = item,
                allBooks = allBooksBefore.map { if (it.id == afterBook.id) afterBook else it },
                logs = logsAfter,
                todayEpochDay = today,
                epubMode = goalPrefs.epubPageMode,
                wordsPerPage = goalPrefs.wordsPerPage
            )
            val newlyReachedMilestone = snapAfter.completedMilestonesCount > prev.second
            val newlyCompletedToday = snapAfter.isCompletedToday && !prev.first

            if (newlyReachedMilestone) {
                val msg = "Checkpoint reached: ${item.goal.title}"
                celebrationHud = msg
                if (goalPrefs.notificationsEnabled && goalPrefs.milestoneAlertsEnabled) {
                    GoalNotificationHelper.postMilestoneNotification(
                        context = context,
                        title = "Syllabus Milestone Complete",
                        body = "$msg (${snapAfter.completedMilestonesCount}/${snapAfter.totalMilestonesCount})",
                        bookId = afterBook.id
                    )
                }
            } else if (newlyCompletedToday) {
                val msg = "Goal hit: ${item.goal.title}"
                if (celebrationHud == null) celebrationHud = msg
                if (goalPrefs.notificationsEnabled && goalPrefs.milestoneAlertsEnabled) {
                    GoalNotificationHelper.postMilestoneNotification(
                        context = context,
                        title = "Reading Goal Reached",
                        body = "${item.goal.title} — ${snapAfter.primarySummaryText}",
                        bookId = afterBook.id
                    )
                }
            }
        }

        runCatching { InkwellGoalsWidgetUpdater.refreshAll(context) }
        return celebrationHud
    }

    /**
     * Allows manual logging of pages (e.g., if the reader also read a physical copy of an assigned book).
     */
    suspend fun logManualPages(bookId: Long, deltaPages: Int) {
        if (deltaPages <= 0) return
        val profileId = preferencesRepository.activeProfileIdFlow.first()
        val today = EpochDayUtil.todayEpochDay()
        val existing = goalDao.getLogForBookAndDay(profileId, bookId, today)
        val updated = existing?.copy(
            pagesReadDelta = existing.pagesReadDelta + deltaPages,
            updatedAt = System.currentTimeMillis()
        ) ?: ReadingProgressLogEntity(
            profileId = profileId,
            bookId = bookId,
            dateEpochDay = today,
            pagesReadDelta = deltaPages,
            updatedAt = System.currentTimeMillis()
        )
        goalDao.upsertLog(updated)
        runCatching { InkwellGoalsWidgetUpdater.refreshAll(context) }
    }

    suspend fun searchPaperbackEditions(book: BookEntity): List<PaperbackEditionOption> {
        return openLibraryRepository.searchPaperbackEditions(
            title = book.title,
            author = book.author,
            isbn = book.printEditionIsbn
        )
    }

    suspend fun applyPaperbackEdition(
        bookId: Long,
        pageCount: Int?,
        editionLabel: String?,
        isbn: String?
    ) {
        libraryRepository.updatePrintEdition(
            bookId = bookId,
            printPageCount = pageCount,
            printEditionLabel = editionLabel,
            printEditionIsbn = isbn
        )
        runCatching { InkwellGoalsWidgetUpdater.refreshAll(context) }
    }

    suspend fun loadBookTocChapters(book: BookEntity): List<BookTocChapterOption> = withContext(Dispatchers.IO) {
        if (book.format.equals("pdf", ignoreCase = true)) return@withContext emptyList()
        val file = File(book.filePath)
        if (!file.exists()) return@withContext emptyList()

        val parsed = runCatching { EpubEngine.loadBook(context, file) }.getOrNull() ?: return@withContext emptyList()
        if (parsed.chapters.isEmpty()) return@withContext emptyList()

        val wordCounts = parsed.chapters.map { chapter ->
            chapter.blocks.sumOf { block ->
                block.text.split(Regex("\\s+")).count { it.isNotBlank() }
            }.coerceAtLeast(1)
        }
        val totalWords = wordCounts.sum().coerceAtLeast(1)
        val csv = wordCounts.joinToString(",")

        // Persist chapter word counts so chapter-based goals always map cleanly to accurate page counts
        runCatching {
            libraryRepository.updateChapterMetrics(
                bookId = book.id,
                wordCount = totalWords,
                chapterWordCounts = wordCounts
            )
        }

        val prefs = preferencesRepository.preferencesFlow.first()
        val enrichedBook = book.copy(
            estimatedWordCount = totalWords,
            chapterWordCountsCsv = csv,
            totalPages = parsed.chapters.size
        )
        val metrics = ReadingGoalEngine.resolveBookMetrics(
            book = enrichedBook,
            epubMode = prefs.goals.epubPageMode,
            wordsPerPage = prefs.goals.wordsPerPage
        )

        val tocTitleByChapterIdx = parsed.toc.associate { it.chapterIndex to it.title }
        parsed.chapters.mapIndexed { idx, chapter ->
            val chapterNum = idx + 1
            val endPage = ReadingGoalEngine.estimatePageForChapter(
                book = enrichedBook,
                chapter1Based = chapterNum,
                totalPages = metrics.totalPages,
                totalChapters = parsed.chapters.size
            )
            val prevPage = if (chapterNum <= 1) 0 else {
                ReadingGoalEngine.estimatePageForChapter(
                    book = enrichedBook,
                    chapter1Based = chapterNum - 1,
                    totalPages = metrics.totalPages,
                    totalChapters = parsed.chapters.size
                )
            }
            val title = tocTitleByChapterIdx[chapter.index]
                ?.takeIf { it.isNotBlank() }
                ?: chapter.title.takeIf { it.isNotBlank() }
                ?: "Chapter $chapterNum"
            BookTocChapterOption(
                chapterNumber1Based = chapterNum,
                title = title,
                estimatedPages = (endPage - prevPage).coerceAtLeast(1),
                cumulativeEndPage = endPage
            )
        }
    }

    suspend fun deleteAllGoalDataForProfile(profileId: Long) {
        goalDao.deleteGoalsForProfile(profileId)
        goalDao.deleteLogsForProfile(profileId)
        runCatching { InkwellGoalsWidgetUpdater.refreshAll(context) }
    }
}
