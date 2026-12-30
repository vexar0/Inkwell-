package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.EpochDayUtil
import com.example.data.GoalPaceStatus
import com.example.data.GoalStatusSnapshot
import com.example.data.ReadingGoalEngine
import com.example.data.local.BookEntity
import com.example.data.local.GoalPreferences
import com.example.data.local.GoalTargetUnit
import com.example.data.local.ReadingGoalType
import com.example.ui.components.EInkCard
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.viewmodel.GoalsUiState
import kotlin.math.roundToInt

private enum class GoalsFilterTab(val label: String) {
    ALL("All"),
    TODAY("Today's Pace"),
    ACADEMIC("Academic"),
    ANNUAL("Annual")
}

/**
 * Compact E-Ink summary card placed at the top of the Library screen.
 * Opens the full Reading Goals Manager on tap.
 */
@Composable
fun LibraryReadingGoalsSummaryCard(
    goalsState: GoalsUiState,
    onOpenGoalsManager: () -> Unit,
    onQuickCreateGoal: (ReadingGoalType) -> Unit,
    onOpenBook: (Long) -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val snapshots = goalsState.snapshots

    if (snapshots.isEmpty()) {
        EInkCard(
            strongBorder = false,
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenGoalsManager)
                .testTag("library_goals_empty_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Flag,
                            contentDescription = null,
                            tint = inkColors.accentRibbon,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "READING GOALS & SYLLABI",
                            style = MaterialTheme.typography.labelSmall,
                            color = inkColors.accentRibbon,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Open →",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "Track daily pages or annual books here. For per-book chapter goals & academic schedules, tap ⋮ on any book below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onQuickCreateGoal(ReadingGoalType.DAILY_PAGES_ANY) },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("quick_goal_daily_btn")
                    ) {
                        Text("+ Daily Pages", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { onQuickCreateGoal(ReadingGoalType.ANNUAL_BOOKS) },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("quick_goal_annual_btn")
                    ) {
                        Text("+ Annual Books", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        return
    }

    val primary = goalsState.primaryHomeSnapshot ?: snapshots.first()
    val nextAcademic = goalsState.nextAcademicSnapshot
    val streak = goalsState.bestStreakDays

    EInkCard(
        strongBorder = true,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenGoalsManager)
            .testTag("library_goals_summary_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (primary.goal.typeEnum.isAcademic) Icons.Default.School else Icons.Default.Flag,
                        contentDescription = null,
                        tint = inkColors.accentRibbon,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "READING GOALS • ${snapshots.size} ACTIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = inkColors.accentRibbon,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (streak > 0) {
                        Icon(
                            imageVector = Icons.Default.LocalFireDepartment,
                            contentDescription = "Reading streak",
                            tint = inkColors.accentRibbon,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = "${streak}d",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    GoalStatusChip(status = primary.status)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = primary.goal.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = primary.primarySummaryText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${(primary.todayProgress * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = inkColors.accentRibbon
                )
            }

            LinearProgressIndicator(
                progress = { primary.todayProgress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = inkColors.accentRibbon,
                trackColor = inkColors.borderSubtle
            )

            Text(
                text = primary.secondaryDetailText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Secondary compact strip for next academic deadline if different from primary
            if (nextAcademic != null && nextAcademic.goal.id != primary.goal.id) {
                HorizontalDivider(color = inkColors.borderSubtle)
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
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = inkColors.accentRibbon,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${nextAcademic.linkedBook?.title ?: nextAcademic.goal.title}: ${nextAcademic.primarySummaryText}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    nextAcademic.linkedBook?.let { book ->
                        TextButton(
                            onClick = { onOpenBook(book.id) },
                            modifier = Modifier.testTag("summary_open_academic_book_btn")
                        ) {
                            Text("Read", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full Reading Goals Manager overlay with filter tabs, syllabus schedules, paperback sync,
 * and quick creation/editing.
 */
@Composable
fun GoalsManagerScreen(
    state: GoalsUiState,
    profileName: String,
    onCreateGoal: (preselectedBook: BookEntity?, preselectedType: ReadingGoalType?) -> Unit,
    onEditGoal: (GoalStatusSnapshot) -> Unit,
    onDeleteGoal: (Long) -> Unit,
    onAdjustAnnualBooks: (Long, Int) -> Unit,
    onLogManualPages: (Long, Int) -> Unit,
    onOpenPaperbackSync: (BookEntity) -> Unit,
    onOpenBook: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onClearMessage: () -> Unit,
    onClose: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    var selectedTab by remember { mutableStateOf(GoalsFilterTab.ALL) }

    BackHandler(onBack = onClose)

    val visibleSnapshots = remember(state.snapshots, selectedTab) {
        when (selectedTab) {
            GoalsFilterTab.ALL -> state.snapshots
            GoalsFilterTab.TODAY -> state.snapshots.filter { it.todayTarget > 0 || !it.goal.typeEnum.isAcademic }
            GoalsFilterTab.ACADEMIC -> state.academicSnapshots
            GoalsFilterTab.ANNUAL -> state.annualSnapshots
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("goals_manager_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("goals_manager_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Library"
                    )
                }
                Column {
                    Text(
                        text = "${profileName.uppercase()} • PACE & SYLLABI",
                        style = MaterialTheme.typography.labelSmall,
                        color = inkColors.accentRibbon
                    )
                    Text(
                        text = "Reading Goals",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }
            Button(
                onClick = { onCreateGoal(null, null) },
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("goals_add_new_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("New Goal")
            }
        }

        // Status banner
        state.statusMessage?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .border(1.dp, inkColors.borderStrong, RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onClearMessage) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(18.dp))
                }
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GoalsFilterTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                FilterChip(
                    selected = selected,
                    onClick = { selectedTab = tab },
                    label = { Text(tab.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("goals_tab_${tab.name.lowercase()}")
                )
            }
        }

        HorizontalDivider(color = inkColors.borderSubtle)

        if (visibleSnapshots.isEmpty()) {
            LazyColumn(
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    EInkCard(strongBorder = true, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("No reading goals in this view yet", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Create a daily habit or annual books challenge here. To create chapter targets or per-book academic schedules, open the ⋮ menu on a book in your Library.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { onCreateGoal(null, ReadingGoalType.DAILY_PAGES_ANY) },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("Add Daily Pages Goal")
                            }
                            OutlinedButton(
                                onClick = { onCreateGoal(null, ReadingGoalType.ANNUAL_BOOKS) },
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, inkColors.borderStrong),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text("Add Annual Books Challenge")
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Page Measurement & Reminder shortcut strip
                item(key = "measurement_strip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, inkColors.borderSubtle, RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                            .clickable(onClick = onOpenSettings)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "EPUB PAGING: ${state.goalPreferences.epubPageMode.label.uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColors.accentRibbon
                            )
                            Text(
                                text = if (state.goalPreferences.notificationsEnabled) {
                                    "Reminders on • Reader display customizable per goal type"
                                } else {
                                    "Tap to customize EPUB paging, reader display & notifications"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text("Settings →", style = MaterialTheme.typography.labelMedium)
                    }
                }

                items(visibleSnapshots, key = { it.goal.id }) { snapshot ->
                    GoalDetailCard(
                        snapshot = snapshot,
                        goalPrefs = state.goalPreferences,
                        onEdit = { onEditGoal(snapshot) },
                        onDelete = { onDeleteGoal(snapshot.goal.id) },
                        onAdjustAnnualBooks = { delta -> onAdjustAnnualBooks(snapshot.goal.id, delta) },
                        onLogManualPages = { bookId, pages -> onLogManualPages(bookId, pages) },
                        onOpenPaperbackSync = onOpenPaperbackSync,
                        onOpenBook = onOpenBook
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalDetailCard(
    snapshot: GoalStatusSnapshot,
    goalPrefs: GoalPreferences,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAdjustAnnualBooks: (Int) -> Unit,
    onLogManualPages: (Long, Int) -> Unit,
    onOpenPaperbackSync: (BookEntity) -> Unit,
    onOpenBook: (Long) -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val goal = snapshot.goal
    val linkedBook = snapshot.linkedBook

    EInkCard(
        strongBorder = snapshot.status == GoalPaceStatus.CATCH_UP || snapshot.status == GoalPaceStatus.OVERDUE,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("goal_card_${goal.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top badge row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when {
                            goal.typeEnum.isAcademic -> Icons.Default.School
                            goal.typeEnum == ReadingGoalType.ANNUAL_BOOKS -> Icons.Default.AutoStories
                            else -> Icons.Default.Flag
                        },
                        contentDescription = null,
                        tint = inkColors.accentRibbon,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${goal.typeEnum.shortLabel.uppercase()} • ${ReadingGoalEngine.formatIntervalBadge(goal).uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = inkColors.accentRibbon,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                GoalStatusChip(status = snapshot.status)
            }

            // Title & linked book
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = goal.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (linkedBook != null) {
                        Text(
                            text = linkedBook.title + if (linkedBook.printPageCount != null) {
                                " • Synced ${linkedBook.printPageCount} pp."
                            } else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("goal_edit_${goal.id}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit goal", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("goal_delete_${goal.id}")
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete goal",
                            tint = inkColors.accentRibbon,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Main progress bar & pace metrics
            Text(
                text = snapshot.primarySummaryText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            LinearProgressIndicator(
                progress = {
                    (if (goal.typeEnum.isAcademic || goal.typeEnum == ReadingGoalType.ANNUAL_BOOKS) {
                        snapshot.overallProgress
                    } else {
                        snapshot.todayProgress
                    }).coerceIn(0f, 1f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = inkColors.accentRibbon,
                trackColor = inkColors.borderSubtle
            )

            Text(
                text = snapshot.secondaryDetailText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            snapshot.companionPageLabel?.let { pageBreakdown ->
                Text(
                    text = pageBreakdown,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = inkColors.accentRibbon
                )
            }

            // Multi-meeting academic syllabus breakdown
            if (goal.typeEnum == ReadingGoalType.BOOK_MEETING_SCHEDULE && snapshot.goalWithMilestones.sortedMilestones.isNotEmpty()) {
                val bookMetrics = linkedBook?.let {
                    ReadingGoalEngine.resolveBookMetrics(
                        book = it,
                        epubMode = goalPrefs.epubPageMode,
                        wordsPerPage = goalPrefs.wordsPerPage
                    )
                }
                HorizontalDivider(color = inkColors.borderSubtle)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "MEETING SCHEDULE (${snapshot.completedMilestonesCount}/${snapshot.totalMilestonesCount} REACHED)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    snapshot.goalWithMilestones.sortedMilestones.forEach { m ->
                        val isActive = snapshot.activeMilestone?.id == m.id
                        val isDone = snapshot.overallCurrent >= m.targetValue && snapshot.activeMilestone?.id != m.id &&
                            (snapshot.activeMilestone == null || m.dueDateEpochDay <= snapshot.activeMilestone.dueDateEpochDay)
                        val pageHint = if (m.unitEnum == GoalTargetUnit.CHAPTERS && bookMetrics != null) {
                            val mappedPage = ReadingGoalEngine.estimatePageForChapter(
                                book = linkedBook,
                                chapter1Based = m.targetValue,
                                totalPages = bookMetrics.totalPages,
                                totalChapters = bookMetrics.totalChapters
                            )
                            " (~p. $mappedPage)"
                        } else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isActive) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = if (isActive || isDone) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${m.label} • To ${m.unitEnum.shortSingular} ${m.targetValue}$pageHint",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = EpochDayUtil.formatShortDate(m.dueDateEpochDay),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Action row
            HorizontalDivider(color = inkColors.borderSubtle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (linkedBook != null) {
                    Button(
                        onClick = { onOpenBook(linkedBook.id) },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Read Book")
                    }
                    if (!linkedBook.format.equals("pdf", ignoreCase = true)) {
                        OutlinedButton(
                            onClick = { onOpenPaperbackSync(linkedBook) },
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, inkColors.borderStrong),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("goal_sync_paperback_${goal.id}")
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (linkedBook.printPageCount != null) "${linkedBook.printPageCount} pp." else "Sync Paperback"
                            )
                        }
                    }
                }

                if (goal.typeEnum == ReadingGoalType.ANNUAL_BOOKS) {
                    OutlinedButton(
                        onClick = { onAdjustAnnualBooks(1) },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("+1 Print Book")
                    }
                    if (goal.manualBooksOffset > 0) {
                        OutlinedButton(
                            onClick = { onAdjustAnnualBooks(-1) },
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, inkColors.borderSubtle),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("-1")
                        }
                    }
                } else if (linkedBook != null || goal.typeEnum == ReadingGoalType.DAILY_PAGES_ANY) {
                    OutlinedButton(
                        onClick = { onLogManualPages(linkedBook?.id ?: 0L, 5) },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderSubtle),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+5 pg")
                    }
                }
            }
        }
    }
}

@Composable
fun GoalStatusChip(status: GoalPaceStatus) {
    val inkColors = LocalInkwellColors.current
    val isHighlighted = status == GoalPaceStatus.CATCH_UP || status == GoalPaceStatus.OVERDUE
    val isFilled = status == GoalPaceStatus.COMPLETED || status == GoalPaceStatus.AHEAD
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = when {
            isFilled -> MaterialTheme.colorScheme.primary
            isHighlighted -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isHighlighted -> inkColors.accentRibbon
                isFilled -> MaterialTheme.colorScheme.primary
                else -> inkColors.borderSubtle
            }
        )
    ) {
        Text(
            text = status.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = when {
                isFilled -> MaterialTheme.colorScheme.onPrimary
                isHighlighted -> inkColors.accentRibbon
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}
