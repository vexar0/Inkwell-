package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BookTocChapterOption
import com.example.data.GoalPaceStatus
import com.example.data.GoalStatusSnapshot
import com.example.data.LibraryRepository
import com.example.data.MilestoneDraft
import com.example.data.ReadingGoalRepository
import com.example.data.local.BookEntity
import com.example.data.local.GoalPreferences
import com.example.data.local.GoalTargetUnit
import com.example.data.local.PaceRebalancePolicy
import com.example.data.local.PreferencesRepository
import com.example.data.local.ReadingGoalType
import com.example.data.local.ReadingIntervalType
import com.example.data.remote.PaperbackEditionOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PaperbackSyncState(
    val bookId: Long? = null,
    val isLoading: Boolean = false,
    val options: List<PaperbackEditionOption> = emptyList(),
    val errorMessage: String? = null
)

data class BookTocState(
    val bookId: Long? = null,
    val isLoading: Boolean = false,
    val chapters: List<BookTocChapterOption> = emptyList(),
    val errorMessage: String? = null
)

data class GoalsUiState(
    val snapshots: List<GoalStatusSnapshot> = emptyList(),
    val books: List<BookEntity> = emptyList(),
    val goalPreferences: GoalPreferences = GoalPreferences(),
    val paperbackSync: PaperbackSyncState = PaperbackSyncState(),
    val bookToc: BookTocState = BookTocState(),
    val statusMessage: String? = null
) {
    val activeDailySnapshots: List<GoalStatusSnapshot>
        get() = snapshots.filter {
            it.goal.typeEnum == ReadingGoalType.DAILY_PAGES_ANY ||
                it.goal.typeEnum == ReadingGoalType.DAILY_PAGES_BOOK
        }

    val academicSnapshots: List<GoalStatusSnapshot>
        get() = snapshots.filter { it.goal.typeEnum.isAcademic }

    val annualSnapshots: List<GoalStatusSnapshot>
        get() = snapshots.filter { it.goal.typeEnum == ReadingGoalType.ANNUAL_BOOKS }

    val primaryHomeSnapshot: GoalStatusSnapshot?
        get() = snapshots.firstOrNull { it.status != GoalPaceStatus.COMPLETED && it.todayTarget > 0 }
            ?: snapshots.firstOrNull()

    val nextAcademicSnapshot: GoalStatusSnapshot?
        get() = academicSnapshots
            .filter { it.status != GoalPaceStatus.COMPLETED }
            .minByOrNull { it.effectiveDueDateEpochDay ?: Long.MAX_VALUE }

    val bestStreakDays: Int
        get() = snapshots.maxOfOrNull { it.streakDays } ?: 0

    fun snapshotsForBook(bookId: Long): List<GoalStatusSnapshot> {
        val directBookGoals = snapshots.filter { it.goal.bookId == bookId }
        val globalGoals = snapshots.filter {
            it.goal.typeEnum == ReadingGoalType.DAILY_PAGES_ANY ||
                it.goal.typeEnum == ReadingGoalType.ANNUAL_BOOKS
        }
        return directBookGoals + globalGoals
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class GoalsViewModel(
    private val goalRepository: ReadingGoalRepository,
    private val libraryRepository: LibraryRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val paperbackSyncFlow = MutableStateFlow(PaperbackSyncState())
    private val bookTocFlow = MutableStateFlow(BookTocState())
    private val statusMessageFlow = MutableStateFlow<String?>(null)

    private val booksFlow = preferencesRepository.activeProfileIdFlow
        .distinctUntilChanged()
        .flatMapLatest { profileId -> libraryRepository.observeBooksForProfile(profileId) }

    private val goalPrefsFlow = preferencesRepository.preferencesFlow
        .map { it.goals }
        .distinctUntilChanged()

    private val coreDataFlow = combine(
        goalRepository.observeSnapshotsForActiveProfile(),
        booksFlow,
        goalPrefsFlow
    ) { snapshots, books, goalPrefs ->
        Triple(snapshots, books, goalPrefs)
    }

    val uiState: StateFlow<GoalsUiState> = combine(
        coreDataFlow,
        paperbackSyncFlow,
        bookTocFlow,
        statusMessageFlow
    ) { (snapshots, books, goalPrefs), syncState, tocState, msg ->
        GoalsUiState(
            snapshots = snapshots,
            books = books,
            goalPreferences = goalPrefs,
            paperbackSync = syncState,
            bookToc = tocState,
            statusMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GoalsUiState())

    fun saveGoal(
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
    ) {
        viewModelScope.launch {
            goalRepository.saveGoal(
                existingGoalId = existingGoalId,
                title = title,
                goalType = goalType,
                bookId = bookId,
                targetUnit = targetUnit,
                targetValue = targetValue,
                dueDateEpochDay = dueDateEpochDay,
                intervalType = intervalType,
                intervalCount = intervalCount,
                intervalSpanDays = intervalSpanDays,
                activeWeekdaysMask = activeWeekdaysMask,
                rebalancePolicy = rebalancePolicy,
                milestones = milestones,
                manualBooksOffset = manualBooksOffset
            )
            statusMessageFlow.value = if (existingGoalId > 0L) "Updated reading goal" else "Saved reading goal"
        }
    }

    fun deleteGoal(goalId: Long) {
        viewModelScope.launch {
            goalRepository.deleteGoal(goalId)
            statusMessageFlow.value = "Removed reading goal"
        }
    }

    fun adjustAnnualManualOffset(goalId: Long, delta: Int) {
        viewModelScope.launch {
            goalRepository.adjustAnnualManualOffset(goalId, delta)
        }
    }

    fun logManualPages(bookId: Long, deltaPages: Int) {
        viewModelScope.launch {
            goalRepository.logManualPages(bookId, deltaPages)
            statusMessageFlow.value = "Logged +$deltaPages pages for today"
        }
    }

    fun searchPaperbackEditions(book: BookEntity) {
        viewModelScope.launch {
            paperbackSyncFlow.value = PaperbackSyncState(bookId = book.id, isLoading = true)
            val options = goalRepository.searchPaperbackEditions(book)
            paperbackSyncFlow.value = PaperbackSyncState(
                bookId = book.id,
                isLoading = false,
                options = options,
                errorMessage = if (options.isEmpty()) {
                    "No paperback editions found on Open Library. You can enter the print page count manually below."
                } else null
            )
        }
    }

    fun applyPaperbackEdition(
        bookId: Long,
        pageCount: Int?,
        editionLabel: String?,
        isbn: String?
    ) {
        viewModelScope.launch {
            goalRepository.applyPaperbackEdition(bookId, pageCount, editionLabel, isbn)
            statusMessageFlow.value = if (pageCount != null) {
                "Synced paperback page count ($pageCount pp.)"
            } else {
                "Cleared custom paperback page count"
            }
            paperbackSyncFlow.update { it.copy(bookId = null, options = emptyList(), errorMessage = null) }
        }
    }

    fun clearPaperbackSearch() {
        paperbackSyncFlow.value = PaperbackSyncState()
    }

    fun loadBookToc(book: BookEntity) {
        if (book.format.equals("pdf", ignoreCase = true)) {
            bookTocFlow.value = BookTocState(bookId = book.id, isLoading = false, chapters = emptyList())
            return
        }
        val current = bookTocFlow.value
        if (current.bookId == book.id && current.chapters.isNotEmpty() && !current.isLoading) {
            return
        }
        viewModelScope.launch {
            bookTocFlow.value = BookTocState(bookId = book.id, isLoading = true)
            val chapters = goalRepository.loadBookTocChapters(book)
            bookTocFlow.value = BookTocState(
                bookId = book.id,
                isLoading = false,
                chapters = chapters,
                errorMessage = if (chapters.isEmpty()) {
                    "Could not read a Table of Contents for this file."
                } else null
            )
        }
    }

    fun clearBookToc() {
        bookTocFlow.value = BookTocState()
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }
}
