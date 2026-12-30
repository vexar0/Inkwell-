package com.example.data.local

import android.content.Context
import android.view.KeyEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AtkinsonFontFamily
import com.example.ui.theme.EBGaramondFontFamily
import com.example.ui.theme.EInkThemeMode
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiterataFontFamily
import com.example.ui.theme.LoraFontFamily
import com.example.ui.theme.MerriweatherFontFamily
import com.example.ui.theme.NewsreaderFontFamily
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "inkwell_prefs")

enum class ReaderFontChoice(val displayName: String, val subtitle: String, val category: String) {
    LITERATA("Literata", "Kindle-style book serif", "Serif"),
    EB_GARAMOND("EB Garamond", "Classic literary print", "Serif"),
    LORA("Lora", "Calligraphic modern serif", "Serif"),
    NEWSREADER("Newsreader", "Editorial long-form", "Serif"),
    MERRIWEATHER("Merriweather", "Sturdy high-contrast serif", "Serif"),
    ATKINSON("Atkinson", "Ultra-crisp legibility", "Sans"),
    INTER("Inter", "Clean geometric sans", "Sans"),
    JETBRAINS_MONO("JetBrains Mono", "Technical monospace", "Mono");

    fun toFontFamily(): FontFamily = when (this) {
        LITERATA -> LiterataFontFamily
        EB_GARAMOND -> EBGaramondFontFamily
        LORA -> LoraFontFamily
        NEWSREADER -> NewsreaderFontFamily
        MERRIWEATHER -> MerriweatherFontFamily
        ATKINSON -> AtkinsonFontFamily
        INTER -> InterFontFamily
        JETBRAINS_MONO -> JetBrainsMonoFontFamily
    }
}

enum class ReaderCanvasTheme(
    val label: String,
    val background: Color,
    val surface: Color,
    val text: Color,
    val secondaryText: Color,
    val border: Color,
    val accent: Color,
    val isDark: Boolean
) {
    PURE_PAPER(
        label = "Paper",
        background = Color(0xFFFFFFFF),
        surface = Color(0xFFF6F6F6),
        text = Color(0xFF0A0A0A),
        secondaryText = Color(0xFF4A4A4A),
        border = Color(0xFFD6D6D6),
        accent = Color(0xFFB71C1C),
        isDark = false
    ),
    WARM_SEPIA(
        label = "Sepia",
        background = Color(0xFFF5EEDB),
        surface = Color(0xFFEBE1C6),
        text = Color(0xFF2B2118),
        secondaryText = Color(0xFF62503D),
        border = Color(0xFFD0C2A3),
        accent = Color(0xFF9C2B1E),
        isDark = false
    ),
    SOFT_MINT(
        label = "Sage",
        background = Color(0xFFE6EFE8),
        surface = Color(0xFFD7E5DA),
        text = Color(0xFF14241A),
        secondaryText = Color(0xFF405A4A),
        border = Color(0xFFB5CABA),
        accent = Color(0xFF1B5E20),
        isDark = false
    ),
    SLATE_PAPER(
        label = "Slate",
        background = Color(0xFFE9ECEF),
        surface = Color(0xFFDDE2E6),
        text = Color(0xFF121619),
        secondaryText = Color(0xFF495057),
        border = Color(0xFFC1C8CE),
        accent = Color(0xFF2B4C7E),
        isDark = false
    ),
    NIGHT_INK(
        label = "Night",
        background = Color(0xFF0B0B0B),
        surface = Color(0xFF181818),
        text = Color(0xFFEAEAEA),
        secondaryText = Color(0xFFA6A6A6),
        border = Color(0xFF333333),
        accent = Color(0xFFEF5350),
        isDark = true
    );

    fun toAppThemeMode(): EInkThemeMode = when (this) {
        PURE_PAPER, SOFT_MINT, SLATE_PAPER -> EInkThemeMode.PURE_EINK
        WARM_SEPIA -> EInkThemeMode.WARM_PAPER
        NIGHT_INK -> EInkThemeMode.NIGHT_INK
    }
}

enum class FooterDisplayMode(val label: String) {
    PAGE_AND_PERCENT("Page & %"),
    TIME_IN_CHAPTER("Time in Ch."),
    TIME_IN_BOOK("Time in Book"),
    CHAPTER_TITLE("Chapter Only"),
    HIDDEN("Hidden");

    fun next(): FooterDisplayMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class ReadingLayoutMode(val label: String) {
    PAGINATED("Paginated (Kindle)"),
    SCROLL("Continuous Scroll")
}

enum class TapZonePreset(val label: String, val description: String) {
    KINDLE("Kindle Classic", "Left: Prev • Center: Menu • Right: Next"),
    RIGHT_HANDED("One-Hand Right (Palma)", "Right & Bottom-Left: Next • Top-Left: Prev"),
    LEFT_HANDED("One-Hand Left", "Left & Bottom-Right: Next • Top-Right: Prev"),
    BUTTONS_ONLY("Physical Buttons Only", "Center tap opens menu; edges disabled")
}

enum class ButtonAction(val label: String, val shortLabel: String) {
    NEXT_PAGE("Next Page", "Next Pg"),
    PREV_PAGE("Previous Page", "Prev Pg"),
    NEXT_CHAPTER("Next Chapter", "Next Ch"),
    PREV_CHAPTER("Previous Chapter", "Prev Ch"),
    EINK_REFRESH("Full E-Ink Refresh", "Refresh"),
    TOGGLE_BOOKMARK("Toggle Bookmark", "Bookmark"),
    CYCLE_THEME("Cycle Reading Theme", "Theme"),
    INCREASE_FONT("Increase Font Size", "Font +"),
    DECREASE_FONT("Decrease Font Size", "Font -"),
    TOGGLE_TOOLBAR("Toggle Reader Menu", "Menu"),
    NONE("Disabled", "None")
}

data class ReaderDisplaySettings(
    val themeMode: EInkThemeMode = EInkThemeMode.PURE_EINK,
    val readerTheme: ReaderCanvasTheme = ReaderCanvasTheme.PURE_PAPER,
    val fontChoice: ReaderFontChoice = ReaderFontChoice.LITERATA,
    val fontSizeSp: Float = 19f,
    val fontWeightLevel: Int = 1, // 0=Light, 1=Regular, 2=Medium, 3=SemiBold, 4=Bold
    val letterSpacingSp: Float = 0f, // -0.5f .. 2.0f
    val lineHeightMultiplier: Float = 1.55f,
    val horizontalMarginDp: Int = 20,
    val verticalMarginDp: Int = 18,
    val paragraphSpacingDp: Int = 12,
    val firstLineIndent: Boolean = false,
    val justifyText: Boolean = true,
    val warmthOverlayAlpha: Float = 0f, // 0f .. 0.35f amber warmth filter
    val swipeToTurnPages: Boolean = true,
    val layoutMode: ReadingLayoutMode = ReadingLayoutMode.PAGINATED,
    val footerMode: FooterDisplayMode = FooterDisplayMode.PAGE_AND_PERCENT,
    val showClockInFooter: Boolean = true,
    val eInkZeroAnimation: Boolean = true,
    val autoFullRefreshEveryPages: Int = 8,
    val pdfAutoCropMargins: Boolean = true,
    val pdfContrastBoost: Float = 1.15f,
    val pdfInvertInDark: Boolean = true,
    val keepScreenOn: Boolean = true,
    val showStatusFooter: Boolean = true
) {
    fun toFontWeight(): FontWeight = when (fontWeightLevel.coerceIn(0, 4)) {
        0 -> FontWeight.Light
        1 -> FontWeight.Normal
        2 -> FontWeight.Medium
        3 -> FontWeight.SemiBold
        else -> FontWeight.Bold
    }

    fun weightLabel(): String = when (fontWeightLevel.coerceIn(0, 4)) {
        0 -> "Light"
        1 -> "Regular"
        2 -> "Medium"
        3 -> "SemiBold"
        else -> "Bold"
    }
}

data class PalmaButtonSettings(
    val volumeButtonsEnabled: Boolean = true,
    val invertVolumeButtons: Boolean = false,
    val volumeUpAction: ButtonAction = ButtonAction.PREV_PAGE,
    val volumeDownAction: ButtonAction = ButtonAction.NEXT_PAGE,
    val volumeUpLongAction: ButtonAction = ButtonAction.PREV_CHAPTER,
    val volumeDownLongAction: ButtonAction = ButtonAction.NEXT_CHAPTER,
    val smartButtonEnabled: Boolean = true,
    val smartButtonKeyCode: Int = KeyEvent.KEYCODE_F1,
    val smartButtonShortAction: ButtonAction = ButtonAction.EINK_REFRESH,
    val smartButtonDoubleAction: ButtonAction = ButtonAction.TOGGLE_BOOKMARK,
    val smartButtonLongAction: ButtonAction = ButtonAction.TOGGLE_TOOLBAR,
    val bluetoothTurnerEnabled: Boolean = true,
    val tapZonePreset: TapZonePreset = TapZonePreset.KINDLE
)

/**
 * EAPI credentials (domainUrl, remixUserId, remixUserKey, accountName, accountEmail,
 * downloadsToday, downloadsLimit) are SHARED across all user profiles.
 * Discovery preferences (openLibraryEnrichmentEnabled, recentSearches) are stored PER-PROFILE.
 */
data class ZLibrarySettings(
    val domainUrl: String = "https://z-library.sk",
    val remixUserId: String = "",
    val remixUserKey: String = "",
    val accountName: String = "",
    val accountEmail: String = "",
    val downloadsToday: Int = 0,
    val downloadsLimit: Int = 10,
    val openLibraryEnrichmentEnabled: Boolean = true,
    val recentSearches: List<String> = emptyList()
) {
    val isSignedIn: Boolean
        get() = domainUrl.isNotBlank() && remixUserId.isNotBlank() && remixUserKey.isNotBlank()

    val downloadsLeft: Int
        get() = (downloadsLimit - downloadsToday).coerceAtLeast(0)
}

data class UpdatePreferences(
    val autoCheckOnLaunch: Boolean = true,
    val skippedVersionTag: String = ""
)

enum class EpubPageMeasurementMode(val label: String, val subtitle: String) {
    PAPERBACK_SYNC(
        "Paperback Edition Sync",
        "Match physical paperback page counts via Open Library or custom override (falls back to words/page)"
    ),
    STANDARDIZED_WORDS(
        "Standardized Words/Page",
        "Stable word-based page count unaffected by font size or margin changes"
    ),
    SCREEN_PAGES(
        "Screen Pages (Layout)",
        "Count actual screen turns based on your current reader typography"
    );

    companion object {
        fun fromName(raw: String?): EpubPageMeasurementMode =
            runCatching { valueOf(raw.orEmpty()) }.getOrDefault(PAPERBACK_SYNC)
    }
}

enum class ReaderGoalDisplayStyle(val label: String, val shortLabel: String) {
    FOOTER_METRIC("Footer Metric + Tap Details", "Footer"),
    EDGE_PROGRESS_BAR("Top Edge Hairline", "Edge Bar"),
    OVERLAY_ONLY("Reader Menu Overlay Only", "Menu Only"),
    HIDDEN("Hidden While Reading", "Hidden");

    companion object {
        fun fromName(raw: String?): ReaderGoalDisplayStyle =
            runCatching { valueOf(raw.orEmpty()) }.getOrDefault(FOOTER_METRIC)
    }
}

data class GoalPreferences(
    val epubPageMode: EpubPageMeasurementMode = EpubPageMeasurementMode.PAPERBACK_SYNC,
    val wordsPerPage: Int = 275,
    val generalDailyReaderStyle: ReaderGoalDisplayStyle = ReaderGoalDisplayStyle.FOOTER_METRIC,
    val academicScheduleReaderStyle: ReaderGoalDisplayStyle = ReaderGoalDisplayStyle.FOOTER_METRIC,
    val annualGoalReaderStyle: ReaderGoalDisplayStyle = ReaderGoalDisplayStyle.OVERLAY_ONLY,
    val notificationsEnabled: Boolean = false,
    val primaryReminderMinute: Int = 20 * 60, // 8:00 PM
    val secondaryReminderMinute: Int = -1, // -1 = disabled; >= 0 = minute of day
    val scheduledDaysOnly: Boolean = true,
    val missedReadingNudgeEnabled: Boolean = true,
    val deadlineLeadDays: Int = 2, // 0 = off, 1..5 days before academic meeting
    val milestoneAlertsEnabled: Boolean = true,
    val lastReminderEpochDay: Long = 0L
) {
    fun styleForGoalType(type: ReadingGoalType): ReaderGoalDisplayStyle = when (type) {
        ReadingGoalType.DAILY_PAGES_ANY,
        ReadingGoalType.DAILY_PAGES_BOOK -> generalDailyReaderStyle
        ReadingGoalType.BOOK_TARGET_BY_DATE,
        ReadingGoalType.BOOK_MEETING_SCHEDULE,
        ReadingGoalType.FINISH_BOOK_BY_DATE -> academicScheduleReaderStyle
        ReadingGoalType.ANNUAL_BOOKS -> annualGoalReaderStyle
    }
}

data class AppPreferences(
    val activeProfileId: Long = InkwellDatabase.DEFAULT_PROFILE_ID,
    val askProfileOnLaunch: Boolean = true,
    val libraryGridView: Boolean = false,
    val display: ReaderDisplaySettings = ReaderDisplaySettings(),
    val buttons: PalmaButtonSettings = PalmaButtonSettings(),
    val zlibrary: ZLibrarySettings = ZLibrarySettings(),
    val updates: UpdatePreferences = UpdatePreferences(),
    val goals: GoalPreferences = GoalPreferences()
)

class PreferencesRepository(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.dataStore)

    private object SharedKeys {
        // Multi-user active selection & launch behavior
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val ASK_PROFILE_ON_LAUNCH = booleanPreferencesKey("ask_profile_on_launch")

        // ONLY shared credentials across all profiles: Z-Library EAPI
        val ZLIB_DOMAIN = stringPreferencesKey("zlib_domain")
        val ZLIB_USER_ID = stringPreferencesKey("zlib_user_id")
        val ZLIB_USER_KEY = stringPreferencesKey("zlib_user_key")
        val ZLIB_NAME = stringPreferencesKey("zlib_name")
        val ZLIB_EMAIL = stringPreferencesKey("zlib_email")
        val ZLIB_DL_TODAY = intPreferencesKey("zlib_dl_today")
        val ZLIB_DL_LIMIT = intPreferencesKey("zlib_dl_limit")
    }

    private object ProfileFieldNames {
        // Display
        const val THEME_MODE = "theme_mode"
        const val READER_THEME = "reader_theme"
        const val FONT_CHOICE = "font_choice"
        const val FONT_SIZE_SP = "font_size_sp"
        const val FONT_WEIGHT_LEVEL = "font_weight_level"
        const val LETTER_SPACING_SP = "letter_spacing_sp"
        const val LINE_HEIGHT = "line_height"
        const val HORIZONTAL_MARGIN = "horizontal_margin"
        const val VERTICAL_MARGIN = "vertical_margin"
        const val PARAGRAPH_SPACING = "paragraph_spacing"
        const val FIRST_LINE_INDENT = "first_line_indent"
        const val JUSTIFY_TEXT = "justify_text"
        const val BOLD_BOOST_LEGACY = "bold_boost"
        const val WARMTH_OVERLAY = "warmth_overlay"
        const val SWIPE_TO_TURN = "swipe_to_turn"
        const val LAYOUT_MODE = "layout_mode"
        const val FOOTER_MODE = "footer_mode"
        const val SHOW_CLOCK_FOOTER = "show_clock_footer"
        const val EINK_ZERO_ANIM = "eink_zero_anim"
        const val AUTO_REFRESH_PAGES = "auto_refresh_pages"
        const val PDF_AUTO_CROP = "pdf_auto_crop"
        const val PDF_CONTRAST = "pdf_contrast"
        const val PDF_INVERT_DARK = "pdf_invert_dark"
        const val KEEP_SCREEN_ON = "keep_screen_on"
        const val SHOW_STATUS_FOOTER = "show_status_footer"

        // Palma Buttons
        const val VOL_ENABLED = "vol_enabled"
        const val VOL_INVERT = "vol_invert"
        const val VOL_UP_ACTION = "vol_up_action"
        const val VOL_DOWN_ACTION = "vol_down_action"
        const val VOL_UP_LONG = "vol_up_long"
        const val VOL_DOWN_LONG = "vol_down_long"
        const val SMART_ENABLED = "smart_enabled"
        const val SMART_KEYCODE = "smart_keycode"
        const val SMART_SHORT = "smart_short"
        const val SMART_DOUBLE = "smart_double"
        const val SMART_LONG = "smart_long"
        const val BT_TURNER = "bt_turner"
        const val TAP_ZONE = "tap_zone"

        // Per-profile Library, Discover & GitHub Update preferences
        const val LIBRARY_GRID_VIEW = "library_grid_view"
        const val OPEN_LIBRARY_ENABLED = "open_library_enabled"
        const val RECENT_SEARCHES = "recent_searches"
        const val AUTO_CHECK_UPDATES = "auto_check_updates"
        const val SKIPPED_UPDATE_TAG = "skipped_update_tag"

        // Per-profile Reading Goals & Notification preferences
        const val GOAL_EPUB_PAGE_MODE = "goal_epub_page_mode"
        const val GOAL_WORDS_PER_PAGE = "goal_words_per_page"
        const val GOAL_STYLE_GENERAL_DAILY = "goal_style_general_daily"
        const val GOAL_STYLE_ACADEMIC = "goal_style_academic"
        const val GOAL_STYLE_ANNUAL = "goal_style_annual"
        const val GOAL_NOTIF_ENABLED = "goal_notif_enabled"
        const val GOAL_NOTIF_PRIMARY_MIN = "goal_notif_primary_min"
        const val GOAL_NOTIF_SECONDARY_MIN = "goal_notif_secondary_min"
        const val GOAL_NOTIF_SCHEDULED_ONLY = "goal_notif_scheduled_only"
        const val GOAL_NOTIF_MISSED_NUDGE = "goal_notif_missed_nudge"
        const val GOAL_NOTIF_DEADLINE_LEAD = "goal_notif_deadline_lead"
        const val GOAL_NOTIF_MILESTONES = "goal_notif_milestones"
        const val GOAL_NOTIF_LAST_DAY = "goal_notif_last_day"
    }

    private fun pStr(profileId: Long, name: String) = stringPreferencesKey("p_${profileId}_$name")
    private fun pInt(profileId: Long, name: String) = intPreferencesKey("p_${profileId}_$name")
    private fun pLong(profileId: Long, name: String) = longPreferencesKey("p_${profileId}_$name")
    private fun pFloat(profileId: Long, name: String) = floatPreferencesKey("p_${profileId}_$name")
    private fun pBool(profileId: Long, name: String) = booleanPreferencesKey("p_${profileId}_$name")

    private fun Preferences.readStr(profileId: Long, name: String): String? =
        this[pStr(profileId, name)]
            ?: if (profileId == InkwellDatabase.DEFAULT_PROFILE_ID) this[stringPreferencesKey(name)] else null

    private fun Preferences.readInt(profileId: Long, name: String): Int? =
        this[pInt(profileId, name)]
            ?: if (profileId == InkwellDatabase.DEFAULT_PROFILE_ID) this[intPreferencesKey(name)] else null

    private fun Preferences.readFloat(profileId: Long, name: String): Float? =
        this[pFloat(profileId, name)]
            ?: if (profileId == InkwellDatabase.DEFAULT_PROFILE_ID) this[floatPreferencesKey(name)] else null

    private fun Preferences.readBool(profileId: Long, name: String): Boolean? =
        this[pBool(profileId, name)]
            ?: if (profileId == InkwellDatabase.DEFAULT_PROFILE_ID) this[booleanPreferencesKey(name)] else null

    private fun resolveProfileId(p: Preferences): Long =
        (p[SharedKeys.ACTIVE_PROFILE_ID] ?: InkwellDatabase.DEFAULT_PROFILE_ID).coerceAtLeast(1L)

    val activeProfileIdFlow: Flow<Long> = dataStore.data.map { resolveProfileId(it) }

    val askProfileOnLaunchFlow: Flow<Boolean> = dataStore.data.map {
        it[SharedKeys.ASK_PROFILE_ON_LAUNCH] ?: true
    }

    private fun readDisplay(p: Preferences, profileId: Long): ReaderDisplaySettings {
        val appTheme = runCatching { EInkThemeMode.valueOf(p.readStr(profileId, ProfileFieldNames.THEME_MODE) ?: "") }
            .getOrDefault(EInkThemeMode.PURE_EINK)
        val defaultReaderTheme = when (appTheme) {
            EInkThemeMode.WARM_PAPER -> ReaderCanvasTheme.WARM_SEPIA
            EInkThemeMode.NIGHT_INK -> ReaderCanvasTheme.NIGHT_INK
            EInkThemeMode.PURE_EINK -> ReaderCanvasTheme.PURE_PAPER
        }
        val readerTheme = runCatching {
            ReaderCanvasTheme.valueOf(p.readStr(profileId, ProfileFieldNames.READER_THEME) ?: "")
        }.getOrDefault(defaultReaderTheme)
        val legacyBold = p.readBool(profileId, ProfileFieldNames.BOLD_BOOST_LEGACY) ?: false
        val weightLevel = p.readInt(profileId, ProfileFieldNames.FONT_WEIGHT_LEVEL) ?: if (legacyBold) 2 else 1

        return ReaderDisplaySettings(
            themeMode = appTheme,
            readerTheme = readerTheme,
            fontChoice = runCatching {
                ReaderFontChoice.valueOf(p.readStr(profileId, ProfileFieldNames.FONT_CHOICE) ?: "")
            }.getOrDefault(ReaderFontChoice.LITERATA),
            fontSizeSp = (p.readFloat(profileId, ProfileFieldNames.FONT_SIZE_SP) ?: 19f).coerceIn(12f, 36f),
            fontWeightLevel = weightLevel.coerceIn(0, 4),
            letterSpacingSp = (p.readFloat(profileId, ProfileFieldNames.LETTER_SPACING_SP) ?: 0f).coerceIn(-0.5f, 2.0f),
            lineHeightMultiplier = (p.readFloat(profileId, ProfileFieldNames.LINE_HEIGHT) ?: 1.55f).coerceIn(1.1f, 2.3f),
            horizontalMarginDp = (p.readInt(profileId, ProfileFieldNames.HORIZONTAL_MARGIN) ?: 20).coerceIn(6, 48),
            verticalMarginDp = (p.readInt(profileId, ProfileFieldNames.VERTICAL_MARGIN) ?: 18).coerceIn(8, 44),
            paragraphSpacingDp = (p.readInt(profileId, ProfileFieldNames.PARAGRAPH_SPACING) ?: 12).coerceIn(4, 28),
            firstLineIndent = p.readBool(profileId, ProfileFieldNames.FIRST_LINE_INDENT) ?: false,
            justifyText = p.readBool(profileId, ProfileFieldNames.JUSTIFY_TEXT) ?: true,
            warmthOverlayAlpha = (p.readFloat(profileId, ProfileFieldNames.WARMTH_OVERLAY) ?: 0f).coerceIn(0f, 0.35f),
            swipeToTurnPages = p.readBool(profileId, ProfileFieldNames.SWIPE_TO_TURN) ?: true,
            layoutMode = runCatching {
                ReadingLayoutMode.valueOf(p.readStr(profileId, ProfileFieldNames.LAYOUT_MODE) ?: "")
            }.getOrDefault(ReadingLayoutMode.PAGINATED),
            footerMode = runCatching {
                FooterDisplayMode.valueOf(p.readStr(profileId, ProfileFieldNames.FOOTER_MODE) ?: "")
            }.getOrDefault(FooterDisplayMode.PAGE_AND_PERCENT),
            showClockInFooter = p.readBool(profileId, ProfileFieldNames.SHOW_CLOCK_FOOTER) ?: true,
            eInkZeroAnimation = p.readBool(profileId, ProfileFieldNames.EINK_ZERO_ANIM) ?: true,
            autoFullRefreshEveryPages = p.readInt(profileId, ProfileFieldNames.AUTO_REFRESH_PAGES) ?: 8,
            pdfAutoCropMargins = p.readBool(profileId, ProfileFieldNames.PDF_AUTO_CROP) ?: true,
            pdfContrastBoost = (p.readFloat(profileId, ProfileFieldNames.PDF_CONTRAST) ?: 1.15f).coerceIn(0.9f, 1.8f),
            pdfInvertInDark = p.readBool(profileId, ProfileFieldNames.PDF_INVERT_DARK) ?: true,
            keepScreenOn = p.readBool(profileId, ProfileFieldNames.KEEP_SCREEN_ON) ?: true,
            showStatusFooter = p.readBool(profileId, ProfileFieldNames.SHOW_STATUS_FOOTER) ?: true
        )
    }

    private fun readButtons(p: Preferences, profileId: Long): PalmaButtonSettings {
        val rawTapZone = p.readStr(profileId, ProfileFieldNames.TAP_ZONE) ?: ""
        val tapZone = when (rawTapZone) {
            "STANDARD" -> TapZonePreset.KINDLE
            else -> runCatching { TapZonePreset.valueOf(rawTapZone) }.getOrDefault(TapZonePreset.KINDLE)
        }
        return PalmaButtonSettings(
            volumeButtonsEnabled = p.readBool(profileId, ProfileFieldNames.VOL_ENABLED) ?: true,
            invertVolumeButtons = p.readBool(profileId, ProfileFieldNames.VOL_INVERT) ?: false,
            volumeUpAction = parseAction(p.readStr(profileId, ProfileFieldNames.VOL_UP_ACTION), ButtonAction.PREV_PAGE),
            volumeDownAction = parseAction(p.readStr(profileId, ProfileFieldNames.VOL_DOWN_ACTION), ButtonAction.NEXT_PAGE),
            volumeUpLongAction = parseAction(p.readStr(profileId, ProfileFieldNames.VOL_UP_LONG), ButtonAction.PREV_CHAPTER),
            volumeDownLongAction = parseAction(p.readStr(profileId, ProfileFieldNames.VOL_DOWN_LONG), ButtonAction.NEXT_CHAPTER),
            smartButtonEnabled = p.readBool(profileId, ProfileFieldNames.SMART_ENABLED) ?: true,
            smartButtonKeyCode = p.readInt(profileId, ProfileFieldNames.SMART_KEYCODE) ?: KeyEvent.KEYCODE_F1,
            smartButtonShortAction = parseAction(p.readStr(profileId, ProfileFieldNames.SMART_SHORT), ButtonAction.EINK_REFRESH),
            smartButtonDoubleAction = parseAction(p.readStr(profileId, ProfileFieldNames.SMART_DOUBLE), ButtonAction.TOGGLE_BOOKMARK),
            smartButtonLongAction = parseAction(p.readStr(profileId, ProfileFieldNames.SMART_LONG), ButtonAction.TOGGLE_TOOLBAR),
            bluetoothTurnerEnabled = p.readBool(profileId, ProfileFieldNames.BT_TURNER) ?: true,
            tapZonePreset = tapZone
        )
    }

    private fun readZLibrary(p: Preferences, profileId: Long): ZLibrarySettings {
        return ZLibrarySettings(
            // Shared across all profiles (EAPI credentials)
            domainUrl = p[SharedKeys.ZLIB_DOMAIN]?.ifBlank { "https://z-library.sk" } ?: "https://z-library.sk",
            remixUserId = p[SharedKeys.ZLIB_USER_ID] ?: "",
            remixUserKey = p[SharedKeys.ZLIB_USER_KEY] ?: "",
            accountName = p[SharedKeys.ZLIB_NAME] ?: "",
            accountEmail = p[SharedKeys.ZLIB_EMAIL] ?: "",
            downloadsToday = p[SharedKeys.ZLIB_DL_TODAY] ?: 0,
            downloadsLimit = (p[SharedKeys.ZLIB_DL_LIMIT] ?: 10).coerceAtLeast(1),
            // Strictly per-profile discovery settings
            openLibraryEnrichmentEnabled = p.readBool(profileId, ProfileFieldNames.OPEN_LIBRARY_ENABLED) ?: true,
            recentSearches = (p.readStr(profileId, ProfileFieldNames.RECENT_SEARCHES) ?: "")
                .split('\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(8)
        )
    }

    private fun readGoals(p: Preferences, profileId: Long): GoalPreferences {
        return GoalPreferences(
            epubPageMode = EpubPageMeasurementMode.fromName(p.readStr(profileId, ProfileFieldNames.GOAL_EPUB_PAGE_MODE)),
            wordsPerPage = (p.readInt(profileId, ProfileFieldNames.GOAL_WORDS_PER_PAGE) ?: 275).coerceIn(150, 500),
            generalDailyReaderStyle = ReaderGoalDisplayStyle.fromName(
                p.readStr(profileId, ProfileFieldNames.GOAL_STYLE_GENERAL_DAILY)
            ),
            academicScheduleReaderStyle = ReaderGoalDisplayStyle.fromName(
                p.readStr(profileId, ProfileFieldNames.GOAL_STYLE_ACADEMIC)
            ),
            annualGoalReaderStyle = p.readStr(profileId, ProfileFieldNames.GOAL_STYLE_ANNUAL)
                ?.let { ReaderGoalDisplayStyle.fromName(it) }
                ?: ReaderGoalDisplayStyle.OVERLAY_ONLY,
            notificationsEnabled = p.readBool(profileId, ProfileFieldNames.GOAL_NOTIF_ENABLED) ?: false,
            primaryReminderMinute = (p.readInt(profileId, ProfileFieldNames.GOAL_NOTIF_PRIMARY_MIN) ?: (20 * 60)).coerceIn(0, 1439),
            secondaryReminderMinute = p.readInt(profileId, ProfileFieldNames.GOAL_NOTIF_SECONDARY_MIN) ?: -1,
            scheduledDaysOnly = p.readBool(profileId, ProfileFieldNames.GOAL_NOTIF_SCHEDULED_ONLY) ?: true,
            missedReadingNudgeEnabled = p.readBool(profileId, ProfileFieldNames.GOAL_NOTIF_MISSED_NUDGE) ?: true,
            deadlineLeadDays = (p.readInt(profileId, ProfileFieldNames.GOAL_NOTIF_DEADLINE_LEAD) ?: 2).coerceIn(0, 7),
            milestoneAlertsEnabled = p.readBool(profileId, ProfileFieldNames.GOAL_NOTIF_MILESTONES) ?: true,
            lastReminderEpochDay = p[pLong(profileId, ProfileFieldNames.GOAL_NOTIF_LAST_DAY)] ?: 0L
        )
    }

    val preferencesFlow: Flow<AppPreferences> = dataStore.data.map { p ->
        val profileId = resolveProfileId(p)
        AppPreferences(
            activeProfileId = profileId,
            askProfileOnLaunch = p[SharedKeys.ASK_PROFILE_ON_LAUNCH] ?: true,
            libraryGridView = p.readBool(profileId, ProfileFieldNames.LIBRARY_GRID_VIEW) ?: false,
            display = readDisplay(p, profileId),
            buttons = readButtons(p, profileId),
            zlibrary = readZLibrary(p, profileId),
            updates = UpdatePreferences(
                autoCheckOnLaunch = p.readBool(profileId, ProfileFieldNames.AUTO_CHECK_UPDATES) ?: true,
                skippedVersionTag = p.readStr(profileId, ProfileFieldNames.SKIPPED_UPDATE_TAG) ?: ""
            ),
            goals = readGoals(p, profileId)
        )
    }

    private fun parseAction(raw: String?, fallback: ButtonAction): ButtonAction {
        return runCatching { ButtonAction.valueOf(raw ?: "") }.getOrDefault(fallback)
    }

    suspend fun setActiveProfileId(profileId: Long) {
        dataStore.edit { p ->
            p[SharedKeys.ACTIVE_PROFILE_ID] = profileId.coerceAtLeast(1L)
        }
    }

    suspend fun setAskProfileOnLaunch(ask: Boolean) {
        dataStore.edit { p ->
            p[SharedKeys.ASK_PROFILE_ON_LAUNCH] = ask
        }
    }

    suspend fun setLibraryGridView(isGrid: Boolean) {
        dataStore.edit { p ->
            val pid = resolveProfileId(p)
            p[pBool(pid, ProfileFieldNames.LIBRARY_GRID_VIEW)] = isGrid
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        dataStore.edit { p ->
            val pid = resolveProfileId(p)
            p[pBool(pid, ProfileFieldNames.AUTO_CHECK_UPDATES)] = enabled
        }
    }

    suspend fun setSkippedUpdateTag(tag: String) {
        dataStore.edit { p ->
            val pid = resolveProfileId(p)
            p[pStr(pid, ProfileFieldNames.SKIPPED_UPDATE_TAG)] = tag.trim()
        }
    }

    suspend fun updateDisplay(transform: (ReaderDisplaySettings) -> ReaderDisplaySettings) {
        dataStore.edit { p ->
            val pid = resolveProfileId(p)
            val current = readDisplay(p, pid)
            val updated = transform(current)
            p[pStr(pid, ProfileFieldNames.THEME_MODE)] = updated.themeMode.name
            p[pStr(pid, ProfileFieldNames.READER_THEME)] = updated.readerTheme.name
            p[pStr(pid, ProfileFieldNames.FONT_CHOICE)] = updated.fontChoice.name
            p[pFloat(pid, ProfileFieldNames.FONT_SIZE_SP)] = updated.fontSizeSp.coerceIn(12f, 36f)
            p[pInt(pid, ProfileFieldNames.FONT_WEIGHT_LEVEL)] = updated.fontWeightLevel.coerceIn(0, 4)
            p[pFloat(pid, ProfileFieldNames.LETTER_SPACING_SP)] = updated.letterSpacingSp.coerceIn(-0.5f, 2.0f)
            p[pFloat(pid, ProfileFieldNames.LINE_HEIGHT)] = updated.lineHeightMultiplier.coerceIn(1.1f, 2.3f)
            p[pInt(pid, ProfileFieldNames.HORIZONTAL_MARGIN)] = updated.horizontalMarginDp.coerceIn(6, 48)
            p[pInt(pid, ProfileFieldNames.VERTICAL_MARGIN)] = updated.verticalMarginDp.coerceIn(8, 44)
            p[pInt(pid, ProfileFieldNames.PARAGRAPH_SPACING)] = updated.paragraphSpacingDp.coerceIn(4, 28)
            p[pBool(pid, ProfileFieldNames.FIRST_LINE_INDENT)] = updated.firstLineIndent
            p[pBool(pid, ProfileFieldNames.JUSTIFY_TEXT)] = updated.justifyText
            p[pFloat(pid, ProfileFieldNames.WARMTH_OVERLAY)] = updated.warmthOverlayAlpha.coerceIn(0f, 0.35f)
            p[pBool(pid, ProfileFieldNames.SWIPE_TO_TURN)] = updated.swipeToTurnPages
            p[pStr(pid, ProfileFieldNames.LAYOUT_MODE)] = updated.layoutMode.name
            p[pStr(pid, ProfileFieldNames.FOOTER_MODE)] = updated.footerMode.name
            p[pBool(pid, ProfileFieldNames.SHOW_CLOCK_FOOTER)] = updated.showClockInFooter
            p[pBool(pid, ProfileFieldNames.EINK_ZERO_ANIM)] = updated.eInkZeroAnimation
            p[pInt(pid, ProfileFieldNames.AUTO_REFRESH_PAGES)] = updated.autoFullRefreshEveryPages
            p[pBool(pid, ProfileFieldNames.PDF_AUTO_CROP)] = updated.pdfAutoCropMargins
            p[pFloat(pid, ProfileFieldNames.PDF_CONTRAST)] = updated.pdfContrastBoost.coerceIn(0.9f, 1.8f)
            p[pBool(pid, ProfileFieldNames.PDF_INVERT_DARK)] = updated.pdfInvertInDark
            p[pBool(pid, ProfileFieldNames.KEEP_SCREEN_ON)] = updated.keepScreenOn
            p[pBool(pid, ProfileFieldNames.SHOW_STATUS_FOOTER)] = updated.showStatusFooter
        }
    }

    suspend fun updateButtons(transform: (PalmaButtonSettings) -> PalmaButtonSettings) {
        dataStore.edit { p ->
            val pid = resolveProfileId(p)
            val current = readButtons(p, pid)
            val updated = transform(current)
            p[pBool(pid, ProfileFieldNames.VOL_ENABLED)] = updated.volumeButtonsEnabled
            p[pBool(pid, ProfileFieldNames.VOL_INVERT)] = updated.invertVolumeButtons
            p[pStr(pid, ProfileFieldNames.VOL_UP_ACTION)] = updated.volumeUpAction.name
            p[pStr(pid, ProfileFieldNames.VOL_DOWN_ACTION)] = updated.volumeDownAction.name
            p[pStr(pid, ProfileFieldNames.VOL_UP_LONG)] = updated.volumeUpLongAction.name
            p[pStr(pid, ProfileFieldNames.VOL_DOWN_LONG)] = updated.volumeDownLongAction.name
            p[pBool(pid, ProfileFieldNames.SMART_ENABLED)] = updated.smartButtonEnabled
            p[pInt(pid, ProfileFieldNames.SMART_KEYCODE)] = updated.smartButtonKeyCode
            p[pStr(pid, ProfileFieldNames.SMART_SHORT)] = updated.smartButtonShortAction.name
            p[pStr(pid, ProfileFieldNames.SMART_DOUBLE)] = updated.smartButtonDoubleAction.name
            p[pStr(pid, ProfileFieldNames.SMART_LONG)] = updated.smartButtonLongAction.name
            p[pBool(pid, ProfileFieldNames.BT_TURNER)] = updated.bluetoothTurnerEnabled
            p[pStr(pid, ProfileFieldNames.TAP_ZONE)] = updated.tapZonePreset.name
        }
    }

    suspend fun updateZLibrary(transform: (ZLibrarySettings) -> ZLibrarySettings) {
        dataStore.edit { p ->
            val pid = resolveProfileId(p)
            val current = readZLibrary(p, pid)
            val updated = transform(current)
            // Global shared EAPI credentials
            p[SharedKeys.ZLIB_DOMAIN] = updated.domainUrl.trim().ifBlank { "https://z-library.sk" }
            p[SharedKeys.ZLIB_USER_ID] = updated.remixUserId.trim()
            p[SharedKeys.ZLIB_USER_KEY] = updated.remixUserKey.trim()
            p[SharedKeys.ZLIB_NAME] = updated.accountName.trim()
            p[SharedKeys.ZLIB_EMAIL] = updated.accountEmail.trim()
            p[SharedKeys.ZLIB_DL_TODAY] = updated.downloadsToday.coerceAtLeast(0)
            p[SharedKeys.ZLIB_DL_LIMIT] = updated.downloadsLimit.coerceAtLeast(1)
            // Per-profile discovery preferences
            p[pBool(pid, ProfileFieldNames.OPEN_LIBRARY_ENABLED)] = updated.openLibraryEnrichmentEnabled
            p[pStr(pid, ProfileFieldNames.RECENT_SEARCHES)] = updated.recentSearches
                .map { it.replace('\n', ' ').trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(8)
                .joinToString("\n")
        }
    }

    suspend fun recordRecentSearch(query: String) {
        val cleaned = query.trim()
        if (cleaned.length < 2) return
        updateZLibrary { current ->
            val next = (listOf(cleaned) + current.recentSearches.filterNot { it.equals(cleaned, true) }).take(8)
            current.copy(recentSearches = next)
        }
    }

    suspend fun clearRecentSearches() {
        updateZLibrary { it.copy(recentSearches = emptyList()) }
    }

    suspend fun signOutZLibrary() {
        updateZLibrary {
            it.copy(
                remixUserId = "",
                remixUserKey = "",
                accountName = "",
                accountEmail = "",
                downloadsToday = 0,
                downloadsLimit = 10
            )
        }
    }

    suspend fun updateGoals(transform: (GoalPreferences) -> GoalPreferences) {
        dataStore.edit { p ->
            val pid = resolveProfileId(p)
            val current = readGoals(p, pid)
            val updated = transform(current)
            p[pStr(pid, ProfileFieldNames.GOAL_EPUB_PAGE_MODE)] = updated.epubPageMode.name
            p[pInt(pid, ProfileFieldNames.GOAL_WORDS_PER_PAGE)] = updated.wordsPerPage.coerceIn(150, 500)
            p[pStr(pid, ProfileFieldNames.GOAL_STYLE_GENERAL_DAILY)] = updated.generalDailyReaderStyle.name
            p[pStr(pid, ProfileFieldNames.GOAL_STYLE_ACADEMIC)] = updated.academicScheduleReaderStyle.name
            p[pStr(pid, ProfileFieldNames.GOAL_STYLE_ANNUAL)] = updated.annualGoalReaderStyle.name
            p[pBool(pid, ProfileFieldNames.GOAL_NOTIF_ENABLED)] = updated.notificationsEnabled
            p[pInt(pid, ProfileFieldNames.GOAL_NOTIF_PRIMARY_MIN)] = updated.primaryReminderMinute.coerceIn(0, 1439)
            p[pInt(pid, ProfileFieldNames.GOAL_NOTIF_SECONDARY_MIN)] = updated.secondaryReminderMinute.coerceIn(-1, 1439)
            p[pBool(pid, ProfileFieldNames.GOAL_NOTIF_SCHEDULED_ONLY)] = updated.scheduledDaysOnly
            p[pBool(pid, ProfileFieldNames.GOAL_NOTIF_MISSED_NUDGE)] = updated.missedReadingNudgeEnabled
            p[pInt(pid, ProfileFieldNames.GOAL_NOTIF_DEADLINE_LEAD)] = updated.deadlineLeadDays.coerceIn(0, 7)
            p[pBool(pid, ProfileFieldNames.GOAL_NOTIF_MILESTONES)] = updated.milestoneAlertsEnabled
            p[pLong(pid, ProfileFieldNames.GOAL_NOTIF_LAST_DAY)] = updated.lastReminderEpochDay
        }
    }

    suspend fun clearPreferencesForProfile(profileId: Long) {
        val prefix = "p_${profileId}_"
        dataStore.edit { p ->
            val keysToRemove = p.asMap().keys.filter { it.name.startsWith(prefix) }
            keysToRemove.forEach { p.remove(it) }
        }
    }
}
