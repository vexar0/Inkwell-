package com.example.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.data.EpochDayUtil
import com.example.data.GoalPaceStatus
import com.example.data.ReadingGoalEngine
import com.example.data.local.InkwellDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.ReadingGoalType
import com.example.notifications.GoalNotificationHelper
import com.example.ui.theme.EInkThemeMode
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private val WIDGET_PAYLOAD_KEY = stringPreferencesKey("inkwell_widget_payload_json")

data class WidgetGoalItem(
    val id: Long,
    val title: String,
    val subtitle: String,
    val statusLabel: String,
    val progress: Float,
    val compactMetric: String,
    val isAcademic: Boolean,
    val isUrgent: Boolean,
    val bookId: Long? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("subtitle", subtitle)
        put("statusLabel", statusLabel)
        put("progress", progress.toDouble())
        put("compactMetric", compactMetric)
        put("isAcademic", isAcademic)
        put("isUrgent", isUrgent)
        if (bookId != null) put("bookId", bookId)
    }

    companion object {
        fun fromJson(obj: JSONObject): WidgetGoalItem = WidgetGoalItem(
            id = obj.optLong("id", 0L),
            title = obj.optString("title", ""),
            subtitle = obj.optString("subtitle", ""),
            statusLabel = obj.optString("statusLabel", ""),
            progress = obj.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f),
            compactMetric = obj.optString("compactMetric", ""),
            isAcademic = obj.optBoolean("isAcademic", false),
            isUrgent = obj.optBoolean("isUrgent", false),
            bookId = if (obj.has("bookId") && !obj.isNull("bookId")) obj.optLong("bookId") else null
        )
    }
}

data class WidgetGoalsPayload(
    val profileName: String = "Inkwell",
    val dateLabel: String = "",
    val isDark: Boolean = false,
    val streakDays: Int = 0,
    val annualSummary: String = "",
    val primaryItem: WidgetGoalItem? = null,
    val nextAcademic: WidgetGoalItem? = null,
    val items: List<WidgetGoalItem> = emptyList()
) {
    fun toJsonString(): String = JSONObject().apply {
        put("profileName", profileName)
        put("dateLabel", dateLabel)
        put("isDark", isDark)
        put("streakDays", streakDays)
        put("annualSummary", annualSummary)
        primaryItem?.let { put("primaryItem", it.toJson()) }
        nextAcademic?.let { put("nextAcademic", it.toJson()) }
        put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })
    }.toString()

    companion object {
        fun fromJsonString(raw: String): WidgetGoalsPayload {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("items") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(WidgetGoalItem.fromJson(it)) }
                }
            }
            return WidgetGoalsPayload(
                profileName = obj.optString("profileName", "Inkwell"),
                dateLabel = obj.optString("dateLabel", ""),
                isDark = obj.optBoolean("isDark", false),
                streakDays = obj.optInt("streakDays", 0),
                annualSummary = obj.optString("annualSummary", ""),
                primaryItem = obj.optJSONObject("primaryItem")?.let(WidgetGoalItem::fromJson),
                nextAcademic = obj.optJSONObject("nextAcademic")?.let(WidgetGoalItem::fromJson),
                items = list
            )
        }
    }
}

private data class WidgetPalette(
    val bg: Color,
    val surface: Color,
    val ink: Color,
    val muted: Color,
    val border: Color,
    val accent: Color,
    val track: Color
) {
    companion object {
        fun forMode(isDark: Boolean): WidgetPalette = if (isDark) {
            WidgetPalette(
                bg = Color(0xFF0A0A0A),
                surface = Color(0xFF171717),
                ink = Color(0xFFF2F2F2),
                muted = Color(0xFFB0B0B0),
                border = Color(0xFF3A3A3A),
                accent = Color(0xFFEF5350),
                track = Color(0xFF2D2D2D)
            )
        } else {
            WidgetPalette(
                bg = Color(0xFFFFFFFF),
                surface = Color(0xFFF5F5F5),
                ink = Color(0xFF0D0D0D),
                muted = Color(0xFF4A4A4A),
                border = Color(0xFF1A1A1A),
                accent = Color(0xFFB71C1C),
                track = Color(0xFFDADADA)
            )
        }
    }
}

/**
 * Adaptive Boox Palma 2 Pro Jetpack Glance widget scaling across:
 * - Compact Bar (4x1): Primary pace bar + today's target + direct tap
 * - Medium Card (4x2): Daily pace + streak + upcoming academic meeting with direct Read button
 * - Full Dashboard (4x3+): Profile header + refresh + up to 3 active goals/syllabi + annual summary
 */
class InkwellGoalsWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override val sizeMode = SizeMode.Responsive(
        setOf(COMPACT_SIZE, MEDIUM_SIZE, EXPANDED_SIZE)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initialPayload = runCatching { InkwellGoalsWidgetUpdater.buildPayload(context) }
            .getOrDefault(WidgetGoalsPayload())

        provideContent {
            val prefs = currentState<Preferences>()
            val payload = prefs[WIDGET_PAYLOAD_KEY]?.let { raw ->
                runCatching { WidgetGoalsPayload.fromJsonString(raw) }.getOrNull()
            } ?: initialPayload

            val size = LocalSize.current
            val palette = WidgetPalette.forMode(payload.isDark)

            when {
                size.height < 110.dp -> CompactGoalsBar(payload = payload, palette = palette)
                size.height < 185.dp -> MediumGoalsCard(payload = payload, palette = palette)
                else -> ExpandedGoalsDashboard(payload = payload, palette = palette)
            }
        }
    }

    companion object {
        private val COMPACT_SIZE = DpSize(180.dp, 56.dp)
        private val MEDIUM_SIZE = DpSize(220.dp, 120.dp)
        private val EXPANDED_SIZE = DpSize(220.dp, 196.dp)
    }
}

class InkwellGoalsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = InkwellGoalsWidget()
}

/**
 * Zero-argument Glance ActionCallback kept by ProGuard to refresh widget state on tap.
 */
class RefreshGoalsWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        InkwellGoalsWidgetUpdater.refreshAll(context)
    }
}

object InkwellGoalsWidgetUpdater {

    suspend fun buildPayload(context: Context): WidgetGoalsPayload {
        val appContext = context.applicationContext
        val db = InkwellDatabase.getInstance(appContext)
        val prefsRepo = PreferencesRepository(appContext)
        val prefs = prefsRepo.preferencesFlow.first()
        val profileId = prefs.activeProfileId
        val profile = db.profileDao().getProfileById(profileId)
        val today = EpochDayUtil.todayEpochDay()

        val goals = db.readingGoalDao().getActiveGoalsWithMilestones(profileId)
        val books = db.libraryDao().getBooksForProfile(profileId)
        val logs = db.readingGoalDao().getRecentLogs(profileId, today - 60L)

        val snapshots = goals.map { item ->
            ReadingGoalEngine.evaluateGoal(
                item = item,
                allBooks = books,
                logs = logs,
                todayEpochDay = today,
                epubMode = prefs.goals.epubPageMode,
                wordsPerPage = prefs.goals.wordsPerPage
            )
        }

        val mapped = snapshots.map { snap ->
            val progress = if (snap.todayTarget > 0) snap.todayProgress else snap.overallProgress
            WidgetGoalItem(
                id = snap.goal.id,
                title = snap.goal.title,
                subtitle = snap.primarySummaryText,
                statusLabel = snap.status.label,
                progress = progress.coerceIn(0f, 1f),
                compactMetric = snap.compactReaderPillText,
                isAcademic = snap.goal.typeEnum.isAcademic,
                isUrgent = snap.status == GoalPaceStatus.CATCH_UP || snap.status == GoalPaceStatus.OVERDUE,
                bookId = snap.linkedBook?.id
            )
        }

        val primary = snapshots.firstOrNull { it.status != GoalPaceStatus.COMPLETED && it.todayTarget > 0 }
            ?: snapshots.firstOrNull()
        val nextAcademicSnap = snapshots
            .filter { it.goal.typeEnum.isAcademic && it.status != GoalPaceStatus.COMPLETED }
            .minByOrNull { it.effectiveDueDateEpochDay ?: Long.MAX_VALUE }
        val annualSnap = snapshots.firstOrNull { it.goal.typeEnum == ReadingGoalType.ANNUAL_BOOKS }

        return WidgetGoalsPayload(
            profileName = profile?.name ?: "Inkwell",
            dateLabel = EpochDayUtil.formatShortDate(today),
            isDark = prefs.display.themeMode == EInkThemeMode.NIGHT_INK,
            streakDays = snapshots.maxOfOrNull { it.streakDays } ?: 0,
            annualSummary = annualSnap?.let { "${it.overallCurrent}/${it.overallTarget} books this year" }.orEmpty(),
            primaryItem = primary?.let { p -> mapped.firstOrNull { it.id == p.goal.id } },
            nextAcademic = nextAcademicSnap?.let { a -> mapped.firstOrNull { it.id == a.goal.id } },
            items = mapped.take(3)
        )
    }

    suspend fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)
        val ids = manager.getGlanceIds(InkwellGoalsWidget::class.java)
        if (ids.isEmpty()) return

        val payload = buildPayload(appContext)
        val encoded = payload.toJsonString()
        val widget = InkwellGoalsWidget()

        ids.forEach { glanceId ->
            updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[WIDGET_PAYLOAD_KEY] = encoded
                }
            }
            widget.update(appContext, glanceId)
        }
    }
}

private fun openGoalsIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(GoalNotificationHelper.EXTRA_OPEN_GOALS, true)
    }

private fun openBookIntent(context: Context, bookId: Long): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(GoalNotificationHelper.EXTRA_OPEN_BOOK_ID, bookId)
    }

@Composable
private fun EInkWidgetFrame(
    palette: WidgetPalette,
    onClick: () -> Intent,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(palette.border))
            .cornerRadius(6.dp)
            .padding(1.5.dp)
            .clickable(actionStartActivity(onClick()))
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(palette.bg))
                .cornerRadius(5.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            content()
        }
    }
}

/**
 * 4x1 Compact Bar: Ideal for Boox Palma 2 Pro single-row home screen dock.
 */
@Composable
private fun CompactGoalsBar(
    payload: WidgetGoalsPayload,
    palette: WidgetPalette
) {
    val context = LocalContext.current
    val primary = payload.primaryItem
    val tapIntent = if (primary?.bookId != null) {
        { openBookIntent(context, primary.bookId) }
    } else {
        { openGoalsIntent(context) }
    }

    EInkWidgetFrame(palette = palette, onClick = tapIntent) {
        if (primary == null) {
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "INKWELL GOALS",
                        style = TextStyle(
                            color = ColorProvider(palette.accent),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = "Tap to set a daily or syllabus reading goal",
                        style = TextStyle(color = ColorProvider(palette.ink), fontSize = 12.sp),
                        maxLines = 1
                    )
                }
            }
        } else {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = primary.title,
                        style = TextStyle(
                            color = ColorProvider(palette.ink),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Spacer(GlanceModifier.width(8.dp))
                    Text(
                        text = primary.compactMetric,
                        style = TextStyle(
                            color = ColorProvider(if (primary.isUrgent) palette.accent else palette.ink),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
                Spacer(GlanceModifier.height(6.dp))
                LinearProgressIndicator(
                    progress = primary.progress,
                    modifier = GlanceModifier.fillMaxWidth().height(5.dp),
                    color = ColorProvider(palette.accent),
                    backgroundColor = ColorProvider(palette.track)
                )
            }
        }
    }
}

/**
 * 4x2 Medium Card: Today's pace bar, streak badge, next academic checkpoint, and Read action.
 */
@Composable
private fun MediumGoalsCard(
    payload: WidgetGoalsPayload,
    palette: WidgetPalette
) {
    val context = LocalContext.current
    val primary = payload.primaryItem
    val academic = payload.nextAcademic

    EInkWidgetFrame(palette = palette, onClick = { openGoalsIntent(context) }) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "INKWELL • ${payload.profileName.uppercase()}",
                    style = TextStyle(
                        color = ColorProvider(palette.accent),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                if (payload.streakDays > 0) {
                    Text(
                        text = "${payload.streakDays}d streak",
                        style = TextStyle(
                            color = ColorProvider(palette.ink),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.width(8.dp))
                }
                Text(
                    text = "↻",
                    style = TextStyle(
                        color = ColorProvider(palette.ink),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .padding(horizontal = 4.dp)
                        .clickable(actionRunCallback<RefreshGoalsWidgetAction>())
                )
            }

            Spacer(GlanceModifier.height(6.dp))

            if (primary == null) {
                Text(
                    text = "No Active Reading Goals",
                    style = TextStyle(
                        color = ColorProvider(palette.ink),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(GlanceModifier.height(2.dp))
                Text(
                    text = "Tap to track daily pages, yearly books, or academic deadlines.",
                    style = TextStyle(color = ColorProvider(palette.muted), fontSize = 12.sp),
                    maxLines = 2
                )
            } else {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = primary.title,
                        style = TextStyle(
                            color = ColorProvider(palette.ink),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        text = primary.statusLabel.uppercase(),
                        style = TextStyle(
                            color = ColorProvider(if (primary.isUrgent) palette.accent else palette.muted),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
                Spacer(GlanceModifier.height(3.dp))
                Text(
                    text = primary.subtitle,
                    style = TextStyle(color = ColorProvider(palette.muted), fontSize = 12.sp),
                    maxLines = 1
                )
                Spacer(GlanceModifier.height(6.dp))
                LinearProgressIndicator(
                    progress = primary.progress,
                    modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                    color = ColorProvider(palette.accent),
                    backgroundColor = ColorProvider(palette.track)
                )

                if (academic != null) {
                    Spacer(GlanceModifier.height(8.dp))
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .background(ColorProvider(palette.surface))
                            .cornerRadius(4.dp)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${academic.title}: ${academic.compactMetric}",
                            style = TextStyle(color = ColorProvider(palette.ink), fontSize = 11.sp),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        if (academic.bookId != null) {
                            Spacer(GlanceModifier.width(8.dp))
                            Text(
                                text = "READ →",
                                style = TextStyle(
                                    color = ColorProvider(palette.accent),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = GlanceModifier.clickable(
                                    actionStartActivity(openBookIntent(context, academic.bookId))
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 4x3+ Full Dashboard: Profile header, streak, up to 3 active goals/syllabi with progress bars,
 * and annual books challenge footer.
 */
@Composable
private fun ExpandedGoalsDashboard(
    payload: WidgetGoalsPayload,
    palette: WidgetPalette
) {
    val context = LocalContext.current

    EInkWidgetFrame(palette = palette, onClick = { openGoalsIntent(context) }) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            // Header
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "INKWELL • ${payload.profileName.uppercase()} • ${payload.dateLabel.uppercase()}",
                        style = TextStyle(
                            color = ColorProvider(palette.accent),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = "Reading Goals",
                        style = TextStyle(
                            color = ColorProvider(palette.ink),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
                if (payload.streakDays > 0) {
                    Text(
                        text = "${payload.streakDays}d",
                        style = TextStyle(
                            color = ColorProvider(palette.accent),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.width(8.dp))
                }
                Text(
                    text = "↻",
                    style = TextStyle(
                        color = ColorProvider(palette.ink),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .clickable(actionRunCallback<RefreshGoalsWidgetAction>())
                )
            }

            Spacer(GlanceModifier.height(8.dp))

            if (payload.items.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .background(ColorProvider(palette.surface))
                        .cornerRadius(4.dp)
                        .padding(12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Column {
                        Text(
                            text = "Set your first reading goal",
                            style = TextStyle(
                                color = ColorProvider(palette.ink),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            text = "Daily pages, yearly books, or multi-meeting academic reading schedules.",
                            style = TextStyle(color = ColorProvider(palette.muted), fontSize = 12.sp)
                        )
                    }
                }
            } else {
                Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                    payload.items.forEachIndexed { idx, item ->
                        val rowClick = if (item.bookId != null) {
                            actionStartActivity(openBookIntent(context, item.bookId))
                        } else {
                            actionStartActivity(openGoalsIntent(context))
                        }
                        Column(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .background(ColorProvider(palette.surface))
                                .cornerRadius(4.dp)
                                .padding(horizontal = 9.dp, vertical = 7.dp)
                                .clickable(rowClick)
                        ) {
                            Row(
                                modifier = GlanceModifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.title,
                                    style = TextStyle(
                                        color = ColorProvider(palette.ink),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1,
                                    modifier = GlanceModifier.defaultWeight()
                                )
                                Spacer(GlanceModifier.width(6.dp))
                                Text(
                                    text = "${(item.progress * 100f).roundToInt()}%",
                                    style = TextStyle(
                                        color = ColorProvider(if (item.isUrgent) palette.accent else palette.ink),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                            }
                            Spacer(GlanceModifier.height(2.dp))
                            Text(
                                text = "${item.subtitle} • ${item.statusLabel}",
                                style = TextStyle(color = ColorProvider(palette.muted), fontSize = 11.sp),
                                maxLines = 1
                            )
                            Spacer(GlanceModifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = item.progress,
                                modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                                color = ColorProvider(palette.accent),
                                backgroundColor = ColorProvider(palette.track)
                            )
                        }
                        if (idx < payload.items.lastIndex) {
                            Spacer(GlanceModifier.height(6.dp))
                        }
                    }
                }
            }

            if (payload.annualSummary.isNotBlank()) {
                Spacer(GlanceModifier.height(6.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ANNUAL: ${payload.annualSummary}",
                        style = TextStyle(
                            color = ColorProvider(palette.muted),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Text(
                        text = "MANAGE →",
                        style = TextStyle(
                            color = ColorProvider(palette.accent),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}
