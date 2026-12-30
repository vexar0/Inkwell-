package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BookTocChapterOption
import com.example.data.EpochDayUtil
import com.example.data.GoalStatusSnapshot
import com.example.data.MilestoneDraft
import com.example.data.local.BookEntity
import com.example.data.local.GoalTargetUnit
import com.example.data.local.PaceRebalancePolicy
import com.example.data.local.ReadingGoalType
import com.example.data.local.ReadingIntervalType
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.viewmodel.BookTocState
import com.example.ui.viewmodel.PaperbackSyncState

private data class EditableMilestoneRow(
    val label: String,
    val targetUnit: GoalTargetUnit,
    val targetValueText: String,
    val dueDateEpochDay: Long
)

private sealed interface TocPickerRequest {
    data object SingleTarget : TocPickerRequest
    data class MilestoneRow(val index: Int) : TocPickerRequest
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalEditorSheet(
    books: List<BookEntity>,
    existing: GoalStatusSnapshot? = null,
    preselectedBook: BookEntity? = null,
    preselectedType: ReadingGoalType? = null,
    tocState: BookTocState = BookTocState(),
    onLoadBookToc: (BookEntity) -> Unit = {},
    onOpenPaperbackSync: (BookEntity) -> Unit,
    onSave: (
        existingGoalId: Long,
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
        milestones: List<MilestoneDraft>,
        manualBooksOffset: Int
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val inkColors = LocalInkwellColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val today = remember { EpochDayUtil.todayEpochDay() }

    val initialGoal = existing?.goal
    // Global goal creation hides all book-specific & chapter options; book-specific creation comes from book menu or editing an existing book goal
    val isBookScopedMode = preselectedBook != null || initialGoal?.typeEnum?.requiresBook == true

    var goalType by remember {
        val defaultType = if (isBookScopedMode) {
            initialGoal?.typeEnum?.takeIf { it.requiresBook }
                ?: preselectedType?.takeIf { it.requiresBook }
                ?: ReadingGoalType.BOOK_MEETING_SCHEDULE
        } else {
            initialGoal?.typeEnum?.takeIf { !it.requiresBook }
                ?: preselectedType?.takeIf { !it.requiresBook }
                ?: ReadingGoalType.DAILY_PAGES_ANY
        }
        mutableStateOf(defaultType)
    }
    var selectedBookId by remember {
        mutableStateOf<Long?>(
            if (isBookScopedMode) initialGoal?.bookId ?: preselectedBook?.id else null
        )
    }
    val selectedBook = remember(books, selectedBookId, preselectedBook, existing) {
        books.firstOrNull { it.id == selectedBookId } ?: preselectedBook ?: existing?.linkedBook
    }
    val isPdfBook = selectedBook?.format?.equals("pdf", ignoreCase = true) == true

    var titleText by remember { mutableStateOf(initialGoal?.title ?: "") }
    var targetUnit by remember {
        val initialUnit = initialGoal?.unitEnum ?: when (goalType) {
            ReadingGoalType.ANNUAL_BOOKS -> GoalTargetUnit.BOOKS
            ReadingGoalType.BOOK_TARGET_BY_DATE -> if (isPdfBook) GoalTargetUnit.PAGES else GoalTargetUnit.CHAPTERS
            else -> GoalTargetUnit.PAGES
        }
        mutableStateOf(if (isPdfBook && initialUnit == GoalTargetUnit.CHAPTERS) GoalTargetUnit.PAGES else initialUnit)
    }
    var targetValueText by remember {
        mutableStateOf(
            (initialGoal?.targetValue ?: when (goalType) {
                ReadingGoalType.ANNUAL_BOOKS -> 12
                ReadingGoalType.DAILY_PAGES_ANY, ReadingGoalType.DAILY_PAGES_BOOK -> 25
                ReadingGoalType.BOOK_TARGET_BY_DATE -> if (targetUnit == GoalTargetUnit.CHAPTERS) 1 else 100
                else -> 120
            }).toString()
        )
    }
    var dueDateEpochDay by remember {
        mutableLongStateOf(initialGoal?.dueDateEpochDay ?: (today + 14L))
    }

    var intervalType by remember { mutableStateOf(initialGoal?.intervalEnum ?: ReadingIntervalType.TIMES_PER_DAY) }
    var intervalCount by remember { mutableIntStateOf(initialGoal?.intervalCount ?: 1) }
    var intervalSpanDays by remember { mutableIntStateOf(initialGoal?.intervalSpanDays ?: 2) }
    var weekdaysMask by remember { mutableIntStateOf(initialGoal?.activeWeekdaysMask ?: 0b1111111) }
    var rebalancePolicy by remember {
        mutableStateOf(initialGoal?.policyEnum ?: PaceRebalancePolicy.REBALANCE_REMAINING)
    }

    val milestones = remember {
        mutableStateListOf<EditableMilestoneRow>().apply {
            val existingMs = existing?.goalWithMilestones?.sortedMilestones.orEmpty()
            if (existingMs.isNotEmpty()) {
                existingMs.forEach { m ->
                    add(
                        EditableMilestoneRow(
                            label = m.label,
                            targetUnit = if (isPdfBook && m.unitEnum == GoalTargetUnit.CHAPTERS) GoalTargetUnit.PAGES else m.unitEnum,
                            targetValueText = m.targetValue.toString(),
                            dueDateEpochDay = m.dueDateEpochDay
                        )
                    )
                }
            } else {
                val defaultUnit = if (isPdfBook) GoalTargetUnit.PAGES else GoalTargetUnit.CHAPTERS
                add(EditableMilestoneRow("Meeting 1", defaultUnit, if (isPdfBook) "50" else "1", today + 7L))
                add(EditableMilestoneRow("Meeting 2", defaultUnit, if (isPdfBook) "100" else "2", today + 14L))
            }
        }
    }

    var validationError by remember { mutableStateOf<String?>(null) }
    var activeTocPicker by remember { mutableStateOf<TocPickerRequest?>(null) }
    var didAutoSeedTocDefaults by remember { mutableStateOf(existing != null) }

    // Load actual Table of Contents whenever editing/creating a non-PDF book goal
    LaunchedEffect(selectedBook?.id, isBookScopedMode, isPdfBook) {
        if (isBookScopedMode && selectedBook != null && !isPdfBook) {
            onLoadBookToc(selectedBook)
        }
    }

    val tocChapters = remember(tocState, selectedBook?.id) {
        if (selectedBook != null && tocState.bookId == selectedBook.id) tocState.chapters else emptyList()
    }
    val isTocLoading = isBookScopedMode && selectedBook != null && !isPdfBook &&
        tocState.bookId == selectedBook.id && tocState.isLoading

    // Once real TOC chapters load for a new book goal, seed sensible in-bounds defaults
    LaunchedEffect(tocChapters.size) {
        if (!didAutoSeedTocDefaults && tocChapters.isNotEmpty()) {
            didAutoSeedTocDefaults = true
            val total = tocChapters.size
            val firstTarget = (total / 3).coerceIn(1, total)
            val secondTarget = ((total * 2) / 3).coerceIn(minOf(total, firstTarget + 1), total)
            if (milestones.size >= 1 && milestones[0].targetUnit == GoalTargetUnit.CHAPTERS) {
                milestones[0] = milestones[0].copy(targetValueText = firstTarget.toString())
            }
            if (milestones.size >= 2 && milestones[1].targetUnit == GoalTargetUnit.CHAPTERS) {
                milestones[1] = milestones[1].copy(targetValueText = secondTarget.toString())
            }
            if (goalType == ReadingGoalType.BOOK_TARGET_BY_DATE && targetUnit == GoalTargetUnit.CHAPTERS) {
                targetValueText = firstTarget.toString()
            }
        }
    }

    fun openDatePicker(initialEpochDay: Long, onPicked: (Long) -> Unit) {
        val (y, m, d) = EpochDayUtil.toCalendarParts(initialEpochDay)
        DatePickerDialog(
            context,
            { _, year, monthZeroBased, dayOfMonth ->
                onPicked(EpochDayUtil.epochDayOf(year, monthZeroBased + 1, dayOfMonth))
            },
            y,
            m - 1,
            d
        ).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .testTag("goal_editor_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = when {
                    existing != null -> "Edit Reading Goal"
                    isBookScopedMode -> "Book Reading Goal"
                    else -> "New Reading Goal"
                },
                style = MaterialTheme.typography.headlineSmall
            )

            // 1. Goal Category & Type Selector (strictly scoped: Global vs. Book-Specific)
            if (!isBookScopedMode) {
                Text("GENERAL READING GOALS", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ReadingGoalType.DAILY_PAGES_ANY,
                        ReadingGoalType.ANNUAL_BOOKS
                    ).forEach { type ->
                        FilterChip(
                            selected = goalType == type,
                            onClick = {
                                goalType = type
                                targetUnit = if (type == ReadingGoalType.ANNUAL_BOOKS) GoalTargetUnit.BOOKS else GoalTargetUnit.PAGES
                                if (initialGoal == null) {
                                    targetValueText = if (type == ReadingGoalType.ANNUAL_BOOKS) "12" else "25"
                                }
                            },
                            label = { Text(type.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("goal_type_${type.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = "For chapter targets or per-book academic schedules, open the ⋮ menu on a specific book in your Library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // Locked book summary banner + Paperback sync shortcut
                selectedBook?.let { book ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, inkColors.borderStrong, RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "SELECTED BOOK",
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColors.accentRibbon,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(book.author)
                                if (book.printPageCount != null) {
                                    append(" • Synced ${book.printPageCount} pp.")
                                } else if (tocChapters.isNotEmpty()) {
                                    append(" • ${tocChapters.size} TOC chapters")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!isPdfBook) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, inkColors.borderSubtle, RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(4.dp))
                                .clickable { onOpenPaperbackSync(book) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (book.printPageCount != null) {
                                        "Synced Paperback: ${book.printPageCount} pp."
                                    } else {
                                        "EPUB Paperback Edition Sync"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = book.printEditionLabel
                                        ?: "Match your class paperback's page numbers via Open Library or custom count",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Default.Sync, contentDescription = "Sync paperback", tint = inkColors.accentRibbon)
                        }
                    }
                }

                Text("BOOK & ACADEMIC GOAL TYPE", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ReadingGoalType.BOOK_MEETING_SCHEDULE,
                        ReadingGoalType.BOOK_TARGET_BY_DATE,
                        ReadingGoalType.FINISH_BOOK_BY_DATE,
                        ReadingGoalType.DAILY_PAGES_BOOK
                    ).forEach { type ->
                        FilterChip(
                            selected = goalType == type,
                            onClick = {
                                goalType = type
                                if (type == ReadingGoalType.DAILY_PAGES_BOOK) {
                                    targetUnit = GoalTargetUnit.PAGES
                                    if (initialGoal == null) targetValueText = "25"
                                } else if (targetUnit == GoalTargetUnit.BOOKS) {
                                    targetUnit = if (isPdfBook) GoalTargetUnit.PAGES else GoalTargetUnit.CHAPTERS
                                }
                            },
                            label = { Text(type.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("goal_type_${type.name.lowercase()}")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = titleText,
                onValueChange = { titleText = it },
                label = { Text("Goal Title (optional)") },
                placeholder = { Text("e.g., PHIL 201 Seminar, Daily Reading") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("goal_title_input")
            )

            // 3. Target & Date Configuration
            when (goalType) {
                ReadingGoalType.BOOK_MEETING_SCHEDULE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("MEETING CHECKPOINTS", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
                        TextButton(
                            onClick = {
                                val nextNum = milestones.size + 1
                                val lastDue = milestones.lastOrNull()?.dueDateEpochDay ?: today
                                val lastVal = milestones.lastOrNull()?.targetValueText?.toIntOrNull() ?: 0
                                val lastUnit = if (isPdfBook) GoalTargetUnit.PAGES else {
                                    milestones.lastOrNull()?.targetUnit ?: GoalTargetUnit.CHAPTERS
                                }
                                val nextVal = if (lastUnit == GoalTargetUnit.CHAPTERS) {
                                    val maxCh = tocChapters.size.takeIf { it > 0 } ?: Int.MAX_VALUE
                                    (lastVal + 2).coerceAtMost(maxCh).coerceAtLeast(1)
                                } else {
                                    lastVal + 40
                                }
                                milestones.add(
                                    EditableMilestoneRow(
                                        label = "Meeting $nextNum",
                                        targetUnit = lastUnit,
                                        targetValueText = nextVal.toString(),
                                        dueDateEpochDay = lastDue + 7L
                                    )
                                )
                            },
                            modifier = Modifier.testTag("goal_add_milestone_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Meeting")
                        }
                    }

                    milestones.forEachIndexed { idx, row ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, inkColors.borderSubtle, RoundedCornerShape(4.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                OutlinedTextField(
                                    value = row.label,
                                    onValueChange = { milestones[idx] = row.copy(label = it) },
                                    label = { Text("Meeting ${idx + 1} Label") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (milestones.size > 1) {
                                    IconButton(onClick = { milestones.removeAt(idx) }) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Remove meeting",
                                            tint = inkColors.accentRibbon
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = row.targetUnit == GoalTargetUnit.PAGES,
                                    onClick = { milestones[idx] = row.copy(targetUnit = GoalTargetUnit.PAGES) },
                                    label = { Text("Page") }
                                )
                                if (!isPdfBook) {
                                    FilterChip(
                                        selected = row.targetUnit == GoalTargetUnit.CHAPTERS,
                                        onClick = {
                                            val clamped = (row.targetValueText.toIntOrNull() ?: 1)
                                                .coerceIn(1, tocChapters.size.coerceAtLeast(1))
                                            milestones[idx] = row.copy(
                                                targetUnit = GoalTargetUnit.CHAPTERS,
                                                targetValueText = clamped.toString()
                                            )
                                        },
                                        label = { Text("Chapter (TOC)") }
                                    )
                                }
                            }

                            if (row.targetUnit == GoalTargetUnit.CHAPTERS && !isPdfBook) {
                                TocChapterPickerField(
                                    selectedChapterNum = row.targetValueText.toIntOrNull() ?: 1,
                                    tocChapters = tocChapters,
                                    isLoading = isTocLoading,
                                    onOpenPicker = { activeTocPicker = TocPickerRequest.MilestoneRow(idx) },
                                    onManualChapterChange = { digits ->
                                        milestones[idx] = row.copy(targetValueText = digits)
                                    },
                                    modifier = Modifier.testTag("milestone_toc_picker_$idx")
                                )
                            } else {
                                OutlinedTextField(
                                    value = row.targetValueText,
                                    onValueChange = { milestones[idx] = row.copy(targetValueText = it.filter(Char::isDigit)) },
                                    label = { Text("Finish to Page #") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    openDatePicker(row.dueDateEpochDay) { picked ->
                                        milestones[idx] = row.copy(dueDateEpochDay = picked)
                                    }
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Due ${EpochDayUtil.formatFullDate(row.dueDateEpochDay)}")
                            }
                        }
                    }
                }

                ReadingGoalType.BOOK_TARGET_BY_DATE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = targetUnit == GoalTargetUnit.PAGES,
                            onClick = {
                                targetUnit = GoalTargetUnit.PAGES
                                if (initialGoal == null && (targetValueText.toIntOrNull() ?: 0) <= 20) {
                                    targetValueText = "100"
                                }
                            },
                            label = { Text("Finish to Page #") }
                        )
                        if (!isPdfBook) {
                            FilterChip(
                                selected = targetUnit == GoalTargetUnit.CHAPTERS,
                                onClick = {
                                    targetUnit = GoalTargetUnit.CHAPTERS
                                    val clamped = (targetValueText.toIntOrNull() ?: 1)
                                        .coerceIn(1, tocChapters.size.coerceAtLeast(1))
                                    targetValueText = clamped.toString()
                                },
                                label = { Text("Finish to Chapter (TOC)") }
                            )
                        }
                    }
                    if (targetUnit == GoalTargetUnit.CHAPTERS && !isPdfBook) {
                        TocChapterPickerField(
                            selectedChapterNum = targetValueText.toIntOrNull() ?: 1,
                            tocChapters = tocChapters,
                            isLoading = isTocLoading,
                            onOpenPicker = { activeTocPicker = TocPickerRequest.SingleTarget },
                            onManualChapterChange = { digits -> targetValueText = digits },
                            modifier = Modifier.testTag("goal_toc_chapter_picker")
                        )
                    } else {
                        OutlinedTextField(
                            value = targetValueText,
                            onValueChange = { targetValueText = it.filter(Char::isDigit) },
                            label = { Text("Target Page Number") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("goal_target_value_input")
                        )
                    }
                    DueDateRow(
                        dueDateEpochDay = dueDateEpochDay,
                        onPickDate = { openDatePicker(dueDateEpochDay) { dueDateEpochDay = it } },
                        onQuickShift = { days -> dueDateEpochDay = today + days }
                    )
                }

                ReadingGoalType.FINISH_BOOK_BY_DATE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = targetUnit == GoalTargetUnit.PAGES,
                            onClick = { targetUnit = GoalTargetUnit.PAGES },
                            label = { Text("Pace in Pages") }
                        )
                        if (!isPdfBook) {
                            FilterChip(
                                selected = targetUnit == GoalTargetUnit.CHAPTERS,
                                onClick = { targetUnit = GoalTargetUnit.CHAPTERS },
                                label = { Text("Pace in Chapters + Pages") }
                            )
                        }
                    }
                    DueDateRow(
                        dueDateEpochDay = dueDateEpochDay,
                        onPickDate = { openDatePicker(dueDateEpochDay) { dueDateEpochDay = it } },
                        onQuickShift = { days -> dueDateEpochDay = today + days }
                    )
                }

                ReadingGoalType.ANNUAL_BOOKS -> {
                    OutlinedTextField(
                        value = targetValueText,
                        onValueChange = { targetValueText = it.filter(Char::isDigit) },
                        label = { Text("Books to Finish This Year") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("goal_target_value_input")
                    )
                }

                ReadingGoalType.DAILY_PAGES_ANY,
                ReadingGoalType.DAILY_PAGES_BOOK -> {
                    OutlinedTextField(
                        value = targetValueText,
                        onValueChange = { targetValueText = it.filter(Char::isDigit) },
                        label = { Text("Pages per Reading Day") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("goal_target_value_input")
                    )
                }
            }

            // 4. Reading Interval & Auto-Adjustment Controls (for all non-annual goals)
            if (goalType != ReadingGoalType.ANNUAL_BOOKS) {
                HorizontalDivider(color = inkColors.borderSubtle)
                Text("READING INTERVAL", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReadingIntervalType.entries.forEach { iv ->
                        FilterChip(
                            selected = intervalType == iv,
                            onClick = { intervalType = iv },
                            label = { Text(iv.label) }
                        )
                    }
                }

                when (intervalType) {
                    ReadingIntervalType.TIMES_PER_DAY -> {
                        StepperRow(
                            label = "Sessions per day",
                            valueText = "${intervalCount}× / day",
                            onMinus = { intervalCount = (intervalCount - 1).coerceAtLeast(1) },
                            onPlus = { intervalCount = (intervalCount + 1).coerceAtMost(4) }
                        )
                    }
                    ReadingIntervalType.TIMES_EVERY_N_DAYS -> {
                        StepperRow(
                            label = "Sessions each reading day",
                            valueText = "${intervalCount}×",
                            onMinus = { intervalCount = (intervalCount - 1).coerceAtLeast(1) },
                            onPlus = { intervalCount = (intervalCount + 1).coerceAtMost(4) }
                        )
                        StepperRow(
                            label = "Every N days",
                            valueText = "Every $intervalSpanDays days",
                            onMinus = { intervalSpanDays = (intervalSpanDays - 1).coerceAtLeast(2) },
                            onPlus = { intervalSpanDays = (intervalSpanDays + 1).coerceAtMost(14) }
                        )
                    }
                    ReadingIntervalType.TIMES_PER_WEEK -> {
                        StepperRow(
                            label = "Target days per week",
                            valueText = "${intervalCount}× / week",
                            onMinus = { intervalCount = (intervalCount - 1).coerceAtLeast(1) },
                            onPlus = { intervalCount = (intervalCount + 1).coerceAtMost(7) }
                        )
                        Text(
                            text = "Optional: tap specific weekdays (leave all on for automatic spread)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            (0..6).forEach { dow ->
                                val bit = 1 shl dow
                                val active = (weekdaysMask and bit) != 0
                                FilterChip(
                                    selected = active,
                                    onClick = {
                                        val nextMask = weekdaysMask xor bit
                                        if (nextMask != 0) {
                                            weekdaysMask = nextMask
                                            intervalCount = Integer.bitCount(nextMask)
                                        }
                                    },
                                    label = { Text(EpochDayUtil.weekdayShortLabel(dow)) }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = inkColors.borderSubtle)
                Text("MISSED OR OVER-READING AUTO-ADJUSTMENT", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
                PaceRebalancePolicy.entries.forEach { policy ->
                    val selected = rebalancePolicy == policy
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) inkColors.borderStrong else inkColors.borderSubtle,
                                shape = RoundedCornerShape(4.dp)
                            )
                            .background(
                                if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                                RoundedCornerShape(4.dp)
                            )
                            .clickable { rebalancePolicy = policy }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = policy.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                            Text(
                                text = policy.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            validationError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = inkColors.accentRibbon,
                    fontWeight = FontWeight.Medium
                )
            }

            Button(
                onClick = {
                    if (goalType.requiresBook && selectedBookId == null) {
                        validationError = "Select a book from your library for this goal."
                        return@Button
                    }
                    if (goalType == ReadingGoalType.BOOK_MEETING_SCHEDULE) {
                        val parsed = milestones.mapNotNull { row ->
                            val v = row.targetValueText.toIntOrNull()
                            if (v == null || v <= 0) null
                            else MilestoneDraft(row.label, row.targetUnit, v, row.dueDateEpochDay)
                        }
                        if (parsed.isEmpty()) {
                            validationError = "Add at least one meeting checkpoint with a valid target page or chapter."
                            return@Button
                        }
                        onSave(
                            initialGoal?.id ?: 0L,
                            titleText,
                            goalType,
                            selectedBookId,
                            parsed.first().targetUnit,
                            parsed.last().targetValue,
                            parsed.maxOf { it.dueDateEpochDay },
                            intervalType,
                            intervalCount,
                            intervalSpanDays,
                            weekdaysMask,
                            rebalancePolicy,
                            parsed,
                            initialGoal?.manualBooksOffset ?: 0
                        )
                        onDismiss()
                    } else {
                        val targetVal = if (goalType == ReadingGoalType.FINISH_BOOK_BY_DATE) {
                            100
                        } else {
                            targetValueText.toIntOrNull() ?: 0
                        }
                        if (targetVal <= 0) {
                            validationError = "Enter a valid positive number for your target."
                            return@Button
                        }
                        val resolvedDue = when (goalType) {
                            ReadingGoalType.BOOK_TARGET_BY_DATE,
                            ReadingGoalType.FINISH_BOOK_BY_DATE -> dueDateEpochDay
                            else -> null
                        }
                        onSave(
                            initialGoal?.id ?: 0L,
                            titleText,
                            goalType,
                            if (goalType.requiresBook) selectedBookId else null,
                            targetUnit,
                            targetVal,
                            resolvedDue,
                            intervalType,
                            intervalCount,
                            intervalSpanDays,
                            weekdaysMask,
                            rebalancePolicy,
                            emptyList(),
                            initialGoal?.manualBooksOffset ?: 0
                        )
                        onDismiss()
                    }
                },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("goal_save_btn")
            ) {
                Text(if (existing != null) "Save Changes" else "Create Reading Goal")
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    // Real Book Table of Contents Chapter Selection Dialog
    activeTocPicker?.let { request ->
        val currentSelection = when (request) {
            TocPickerRequest.SingleTarget -> targetValueText.toIntOrNull() ?: 1
            is TocPickerRequest.MilestoneRow -> milestones.getOrNull(request.index)?.targetValueText?.toIntOrNull() ?: 1
        }
        TocChapterPickerDialog(
            bookTitle = selectedBook?.title ?: "Book Table of Contents",
            chapters = tocChapters,
            selectedChapterNum = currentSelection,
            onSelectChapter = { chosen ->
                when (request) {
                    TocPickerRequest.SingleTarget -> {
                        targetValueText = chosen.chapterNumber1Based.toString()
                    }
                    is TocPickerRequest.MilestoneRow -> {
                        val currentRow = milestones.getOrNull(request.index)
                        if (currentRow != null) {
                            milestones[request.index] = currentRow.copy(
                                targetValueText = chosen.chapterNumber1Based.toString()
                            )
                        }
                    }
                }
                activeTocPicker = null
            },
            onDismiss = { activeTocPicker = null }
        )
    }
}

@Composable
private fun TocChapterPickerField(
    selectedChapterNum: Int,
    tocChapters: List<BookTocChapterOption>,
    isLoading: Boolean,
    onOpenPicker: () -> Unit,
    onManualChapterChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val inkColors = LocalInkwellColors.current
    if (isLoading) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .border(1.dp, inkColors.borderSubtle, RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
                text = "Reading book Table of Contents...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    if (tocChapters.isEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                value = selectedChapterNum.toString(),
                onValueChange = { onManualChapterChange(it.filter(Char::isDigit)) },
                label = { Text("Target Chapter Number") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = modifier.fillMaxWidth()
            )
            Text(
                text = "Table of Contents unavailable for this file — enter chapter number manually.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val matched = tocChapters.firstOrNull { it.chapterNumber1Based == selectedChapterNum }
        ?: tocChapters.first()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .border(1.dp, inkColors.borderStrong, RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
            .clickable(onClick = onOpenPicker)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "FINISH TO CHAPTER (FROM TABLE OF CONTENTS)",
                style = MaterialTheme.typography.labelSmall,
                color = inkColors.accentRibbon,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Ch ${matched.chapterNumber1Based}: ${matched.title}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Ends at ~p. ${matched.cumulativeEndPage} (${matched.estimatedPages} pp. in chapter) • Tap to choose",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
            contentDescription = "Select chapter from Table of Contents",
            tint = inkColors.accentRibbon
        )
    }
}

@Composable
private fun TocChapterPickerDialog(
    bookTitle: String,
    chapters: List<BookTocChapterOption>,
    selectedChapterNum: Int,
    onSelectChapter: (BookTocChapterOption) -> Unit,
    onDismiss: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "TABLE OF CONTENTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColors.accentRibbon,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = bookTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .testTag("toc_chapter_picker_list"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(chapters, key = { it.chapterNumber1Based }) { ch ->
                    val isSelected = ch.chapterNumber1Based == selectedChapterNum
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) inkColors.borderStrong else inkColors.borderSubtle,
                                shape = RoundedCornerShape(4.dp)
                            )
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                                RoundedCornerShape(4.dp)
                            )
                            .clickable { onSelectChapter(ch) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("toc_chapter_option_${ch.chapterNumber1Based}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Ch ${ch.chapterNumber1Based}: ${ch.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "~${ch.estimatedPages} pp. • Ends at p. ${ch.cumulativeEndPage}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected chapter",
                                tint = inkColors.accentRibbon,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun DueDateRow(
    dueDateEpochDay: Long,
    onPickDate: () -> Unit,
    onQuickShift: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            onClick = onPickDate,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("goal_due_date_btn")
        ) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Target Date: ${EpochDayUtil.formatFullDate(dueDateEpochDay)}")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7L to "+1 wk", 14L to "+2 wks", 30L to "+30d").forEach { (days, label) ->
                FilterChip(
                    selected = false,
                    onClick = { onQuickShift(days) },
                    label = { Text(label) }
                )
            }
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onMinus,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.height(48.dp)
            ) { Text("−") }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
            OutlinedButton(
                onClick = onPlus,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.height(48.dp)
            ) { Text("+") }
        }
    }
}

/**
 * Paperback Edition Sync Sheet backed by Open Library Works & Editions API + manual print page override.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaperbackEditionSyncSheet(
    book: BookEntity,
    syncState: PaperbackSyncState,
    onSearchOpenLibrary: () -> Unit,
    onApplyEdition: (pageCount: Int?, label: String?, isbn: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var manualPagesText by remember(book.id, book.printPageCount) {
        mutableStateOf(book.printPageCount?.toString() ?: "")
    }
    var manualLabelText by remember(book.id, book.printEditionLabel) {
        mutableStateOf(book.printEditionLabel ?: "Custom Paperback Edition")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("paperback_sync_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Sync Paperback Page Count", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "${book.title} • ${book.author}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (book.printPageCount != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, inkColors.borderStrong, RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CURRENTLY SYNCED • ${book.printPageCount} PAGES",
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColors.accentRibbon,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = book.printEditionLabel ?: "Custom Print Edition",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    TextButton(onClick = {
                        onApplyEdition(null, null, null)
                        onDismiss()
                    }) {
                        Text("Clear")
                    }
                }
            }

            Button(
                onClick = onSearchOpenLibrary,
                enabled = !syncState.isLoading,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("paperback_search_openlibrary_btn")
            ) {
                if (syncState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Find Paperback Editions on Open Library")
                }
            }

            syncState.errorMessage?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = inkColors.accentRibbon)
            }

            if (syncState.options.isNotEmpty()) {
                Text(
                    text = "MATCHING PRINT EDITIONS (TAP TO SYNC)",
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColors.accentRibbon
                )
                syncState.options.forEach { opt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, inkColors.borderSubtle, RoundedCornerShape(4.dp))
                            .clickable {
                                onApplyEdition(opt.pageCount, opt.label, opt.isbn)
                                onDismiss()
                            }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            opt.isbn?.let { isbn ->
                                Text(
                                    text = "ISBN $isbn",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${opt.pageCount} pp.",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = inkColors.accentRibbon
                        )
                    }
                }
            }

            HorizontalDivider(color = inkColors.borderSubtle)
            Text("OR ENTER CUSTOM PRINT PAGE COUNT", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
            OutlinedTextField(
                value = manualPagesText,
                onValueChange = { manualPagesText = it.filter(Char::isDigit) },
                label = { Text("Total Paperback Pages") },
                placeholder = { Text("e.g., 384") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("paperback_manual_pages_input")
            )
            OutlinedTextField(
                value = manualLabelText,
                onValueChange = { manualLabelText = it },
                label = { Text("Edition Label (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    val count = manualPagesText.toIntOrNull()
                    if (count != null && count > 0) {
                        onApplyEdition(count, manualLabelText.ifBlank { "Custom Print ($count pp.)" }, null)
                        onDismiss()
                    }
                },
                enabled = (manualPagesText.toIntOrNull() ?: 0) > 0,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, inkColors.borderStrong),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("paperback_save_manual_btn")
            ) {
                Text("Save Custom Print Page Count")
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
