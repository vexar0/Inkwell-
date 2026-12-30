package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.example.data.local.BookFormat
import com.example.data.local.GoalPreferences
import com.example.data.local.GoalTargetUnit
import com.example.data.local.ReaderCanvasTheme
import com.example.data.local.ReaderGoalDisplayStyle
import com.example.ui.theme.LocalInkwellColors
import kotlin.math.roundToInt

data class ResolvedReaderGoalUi(
    val footerSnapshot: GoalStatusSnapshot?,
    val edgeBarSnapshot: GoalStatusSnapshot?,
    val overlaySnapshots: List<GoalStatusSnapshot>
)

fun resolveReaderGoalUi(
    snapshots: List<GoalStatusSnapshot>,
    goalPrefs: GoalPreferences
): ResolvedReaderGoalUi {
    val visible = snapshots.filter {
        goalPrefs.styleForGoalType(it.goal.typeEnum) != ReaderGoalDisplayStyle.HIDDEN
    }
    val footer = visible.firstOrNull {
        goalPrefs.styleForGoalType(it.goal.typeEnum) == ReaderGoalDisplayStyle.FOOTER_METRIC
    }
    val edgeBar = visible.firstOrNull {
        goalPrefs.styleForGoalType(it.goal.typeEnum) == ReaderGoalDisplayStyle.EDGE_PROGRESS_BAR
    }
    return ResolvedReaderGoalUi(
        footerSnapshot = footer,
        edgeBarSnapshot = edgeBar,
        overlaySnapshots = visible
    )
}

/**
 * Crisp 3dp top-edge progress hairline for users who prefer an ambient goal bar while reading.
 */
@Composable
fun InReaderTopGoalHairline(
    snapshot: GoalStatusSnapshot,
    readerTheme: ReaderCanvasTheme,
    modifier: Modifier = Modifier
) {
    val fraction = if (snapshot.todayTarget > 0) snapshot.todayProgress else snapshot.overallProgress
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(readerTheme.border.copy(alpha = 0.55f))
            .testTag("reader_goal_edge_bar")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(3.dp)
                .background(readerTheme.accent)
        )
    }
}

/**
 * Compact E-Ink footer metric pill with 48dp accessible tap target that opens the full goal breakdown sheet.
 */
@Composable
fun InReaderFooterGoalPill(
    snapshot: GoalStatusSnapshot,
    readerTheme: ReaderCanvasTheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val highlight = snapshot.status == GoalPaceStatus.CATCH_UP ||
        snapshot.status == GoalPaceStatus.OVERDUE ||
        snapshot.isCompletedToday
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .border(
                width = 1.dp,
                color = if (highlight) readerTheme.accent else readerTheme.border,
                shape = RoundedCornerShape(3.dp)
            )
            .padding(horizontal = 7.dp, vertical = 2.dp)
            .testTag("reader_goal_footer_pill"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = snapshot.compactReaderPillText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) readerTheme.accent else readerTheme.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Goal summary strip rendered inside the Reader Bottom Bar when the toolbar overlay is open.
 */
@Composable
fun InReaderOverlayGoalStrip(
    snapshots: List<GoalStatusSnapshot>,
    onOpenBreakdown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = snapshots.firstOrNull() ?: return
    val inkColors = LocalInkwellColors.current
    val progress = if (primary.todayTarget > 0) primary.todayProgress else primary.overallProgress

    Surface(
        onClick = onOpenBreakdown,
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, inkColors.borderSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("reader_overlay_goal_strip")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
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
                        imageVector = Icons.Default.Flag,
                        contentDescription = null,
                        tint = inkColors.accentRibbon,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = primary.goal.title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${primary.status.label} • Details →",
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColors.accentRibbon,
                    fontWeight = FontWeight.SemiBold
                )
            }
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = inkColors.accentRibbon,
                trackColor = inkColors.borderSubtle
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = primary.primarySummaryText,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (snapshots.size > 1) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "+${snapshots.size - 1} more",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Tap-to-expand Goal Breakdown Sheet launched from the in-reader footer metric or toolbar overlay.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InReaderGoalBreakdownSheet(
    book: BookEntity,
    snapshots: List<GoalStatusSnapshot>,
    goalPrefs: GoalPreferences,
    onOpenPaperbackSync: () -> Unit,
    onOpenGoalSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val metrics = ReadingGoalEngine.resolveBookMetrics(
        book = book,
        epubMode = goalPrefs.epubPageMode,
        wordsPerPage = goalPrefs.wordsPerPage
    )
    val isPdf = book.format.equals(BookFormat.PDF.extension, ignoreCase = true)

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
                .testTag("reader_goal_breakdown_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Reading Goal Progress",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "${book.title} • Page ${metrics.currentPage}/${metrics.totalPages} (${metrics.sourceLabel})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            snapshots.forEach { snap ->
                val pct = (snap.overallProgress * 100f).roundToInt().coerceIn(0, 100)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, inkColors.borderStrong, RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = snap.goal.typeEnum.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColors.accentRibbon,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = snap.goal.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            border = BorderStroke(1.dp, inkColors.borderStrong),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = snap.status.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (snap.status == GoalPaceStatus.CATCH_UP || snap.status == GoalPaceStatus.OVERDUE) {
                                    inkColors.accentRibbon
                                } else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = {
                            (if (snap.todayTarget > 0) snap.todayProgress else snap.overallProgress).coerceIn(0f, 1f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = inkColors.accentRibbon,
                        trackColor = inkColors.borderSubtle
                    )

                    Text(
                        text = snap.primarySummaryText,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = snap.secondaryDetailText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    snap.companionPageLabel?.let { pageBreakdown ->
                        Text(
                            text = pageBreakdown,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = inkColors.accentRibbon
                        )
                    }
                    Text(
                        text = "Overall: $pct% (${snap.overallCurrent}/${snap.overallTarget} ${snap.unit.shortPlural})" +
                            if (snap.sessionsPerDay > 1 && snap.todayTarget > 0) {
                                " • ${snap.sessionsPerDay} sessions (~${snap.perSessionTarget} each)"
                            } else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Syllabus meeting checklist when present
                    if (snap.goalWithMilestones.milestones.isNotEmpty()) {
                        HorizontalDivider(color = inkColors.borderSubtle)
                        snap.goalWithMilestones.milestones
                            .sortedBy { it.orderIndex }
                            .forEach { m ->
                                val reached = snap.overallCurrent >= m.targetValue
                                val isCurrent = snap.activeMilestone?.id == m.id
                                val pageHint = if (m.unitEnum == GoalTargetUnit.CHAPTERS) {
                                    val mappedPage = ReadingGoalEngine.estimatePageForChapter(
                                        book = book,
                                        chapter1Based = m.targetValue,
                                        totalPages = metrics.totalPages,
                                        totalChapters = metrics.totalChapters
                                    )
                                    " (~p. $mappedPage)"
                                } else ""
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (reached) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (reached || isCurrent) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "${m.label} → ${m.unitEnum.shortSingular} ${m.targetValue}$pageHint",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = EpochDayUtil.formatShortDate(m.dueDateEpochDay),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isCurrent) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isPdf) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenPaperbackSync()
                        },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("reader_breakdown_sync_paperback_btn")
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paperback Sync", maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenGoalSettings()
                    },
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, inkColors.borderStrong),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reader_breakdown_goal_settings_btn")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Display Style", maxLines = 1)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
