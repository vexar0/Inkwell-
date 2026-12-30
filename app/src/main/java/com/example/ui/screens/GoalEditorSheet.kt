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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Sync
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
import com.example.data.EpochDayUtil
import com.example.data.GoalStatusSnapshot
import com.example.data.MilestoneDraft
import com.example.data.local.BookEntity
import com.example.data.local.GoalTargetUnit
import com.example.data.local.PaceRebalancePolicy
import com.example.data.local.ReadingGoalType
import com.example.data.local.ReadingIntervalType
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.viewmodel.PaperbackSyncState

private data class EditableMilestoneRow(
    val label: String,
    val targetUnit: GoalTargetUnit,
    val targetValueText: String,
    val dueDateEpochDay: Long
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalEditorSheet(
    books: List<BookEntity>,
    existing: GoalStatusSnapshot? = null,
    preselectedBook: BookEntity? = null,
    preselectedType: ReadingGoalType? = null,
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
    var goalType by remember {
        mutableStateOf(
            initialGoal?.typeEnum
                ?: preselectedType
                ?: if (preselectedBook != null) ReadingGoalType.BOOK_MEETING_SCHEDULE else ReadingGoalType.DAILY_PAGES_ANY
        )
    }
    var selectedBookId by remember {
        mutableStateOf<Long?>(initialGoal?.bookId ?: preselectedBook?.id ?: books.firstOrNull()?.id)
    }
    var titleText by remember { mutableStateOf(initialGoal?.title ?: "") }
    var targetUnit by remember {
        mutableStateOf(
            initialGoal?.unitEnum ?: when (goalType) {
                ReadingGoalType.ANNUAL_BOOKS -> GoalTargetUnit.BOOKS
                else -> GoalTargetUnit.PAGES
            }
        )
    }
    var targetValueText by remember {
        mutableStateOf(
            (initialGoal?.targetValue ?: when (goalType) {
                ReadingGoalType.ANNUAL_BOOKS -> 12
                ReadingGoalType.DAILY_PAGES_ANY, ReadingGoalType.DAILY_PAGES_BOOK -> 25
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
                            targetUnit = m.unitEnum,
                            targetValueText = m.targetValue.toString(),
                            dueDateEpochDay = m.dueDateEpochDay
                        )
                    )
                }
            } else {
                add(EditableMilestoneRow("Meeting 1", GoalTargetUnit.CHAPTERS, "3", today + 7L))
                add(EditableMilestoneRow("Meeting 2", GoalTargetUnit.CHAPTERS, "6", today + 14L))
            }
        }
    }

    var validationError by remember { mutableStateOf<String?>(null) }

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

    val selectedBook = books.firstOrNull { it.id == selectedBookId }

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
                text = if (existing != null) "Edit Reading Goal" else "New Reading Goal",
                style = MaterialTheme.typography.headlineSmall
            )

            // 1. Goal Category & Type Selector
            Text("GENERAL HABITS", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    ReadingGoalType.DAILY_PAGES_ANY,
                    ReadingGoalType.DAILY_PAGES_BOOK,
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

            Text("ACADEMIC & ASSIGNED READING", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    ReadingGoalType.BOOK_TARGET_BY_DATE,
                    ReadingGoalType.BOOK_MEETING_SCHEDULE,
                    ReadingGoalType.FINISH_BOOK_BY_DATE
                ).forEach { type ->
                    FilterChip(
                        selected = goalType == type,
                        onClick = {
                            goalType = type
                            if (targetUnit == GoalTargetUnit.BOOKS) targetUnit = GoalTargetUnit.PAGES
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

            // 2. Book Picker (for book-specific / academic goals)
            if (goalType.requiresBook) {
                Text("SELECT BOOK", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
                if (books.isEmpty()) {
                    Text(
                        text = "Import or download a book into your Library first to attach a per-book schedule.",
                        style = MaterialTheme.typography.bodySmall,
                        color = inkColors.accentRibbon
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        books.forEach { b ->
                            FilterChip(
                                selected = selectedBookId == b.id,
                                onClick = { selectedBookId = b.id },
                                label = {
                                    Text(
                                        text = b.title.take(26),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }

                    // Paperback edition sync shortcut for EPUB books
                    if (selectedBook != null && !selectedBook.format.equals("pdf", true)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, inkColors.borderSubtle, RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                                .clickable { onOpenPaperbackSync(selectedBook) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectedBook.printPageCount != null) {
                                        "Synced Paperback: ${selectedBook.printPageCount} pp."
                                    } else {
                                        "EPUB Paperback Edition Sync"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = selectedBook.printEditionLabel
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
                                val lastUnit = milestones.lastOrNull()?.targetUnit ?: GoalTargetUnit.CHAPTERS
                                val bump = if (lastUnit == GoalTargetUnit.CHAPTERS) 3 else 40
                                milestones.add(
                                    EditableMilestoneRow(
                                        label = "Meeting $nextNum",
                                        targetUnit = lastUnit,
                                        targetValueText = (lastVal + bump).toString(),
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
                                FilterChip(
                                    selected = row.targetUnit == GoalTargetUnit.CHAPTERS,
                                    onClick = { milestones[idx] = row.copy(targetUnit = GoalTargetUnit.CHAPTERS) },
                                    label = { Text("Chapter") }
                                )
                                OutlinedTextField(
                                    value = row.targetValueText,
                                    onValueChange = { milestones[idx] = row.copy(targetValueText = it.filter(Char::isDigit)) },
                                    label = { Text("Finish to #") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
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
                            onClick = { targetUnit = GoalTargetUnit.PAGES },
                            label = { Text("Finish to Page #") }
                        )
                        FilterChip(
                            selected = targetUnit == GoalTargetUnit.CHAPTERS,
                            onClick = { targetUnit = GoalTargetUnit.CHAPTERS },
                            label = { Text("Finish to Chapter #") }
                        )
                    }
                    OutlinedTextField(
                        value = targetValueText,
                        onValueChange = { targetValueText = it.filter(Char::isDigit) },
                        label = {
                            Text(if (targetUnit == GoalTargetUnit.CHAPTERS) "Target Chapter Number" else "Target Page Number")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("goal_target_value_input")
                    )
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
                        FilterChip(
                            selected = targetUnit == GoalTargetUnit.CHAPTERS,
                            onClick = { targetUnit = GoalTargetUnit.CHAPTERS },
                            label = { Text("Pace in Chapters") }
                        )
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
