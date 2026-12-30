package com.example.ui.screens

import android.graphics.Bitmap
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.GoalStatusSnapshot
import com.example.data.LibraryRepository
import com.example.data.ReadingGoalRepository
import com.example.data.local.AppPreferences
import com.example.data.local.BookEntity
import com.example.data.local.BookFormat
import com.example.data.local.ButtonAction
import com.example.data.local.FooterDisplayMode
import com.example.data.local.PalmaButtonSettings
import com.example.data.local.ReaderCanvasTheme
import com.example.data.local.ReaderDisplaySettings
import com.example.data.local.ReadingLayoutMode
import com.example.data.local.TapZonePreset
import com.example.reader.BookSearchHit
import com.example.reader.EpubEngine
import com.example.reader.HardwareKeyController
import com.example.reader.ParsedEpubBook
import com.example.reader.PdfDocumentSession
import com.example.reader.ReaderBlock
import com.example.reader.TextBlockKind
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.theme.NewsreaderFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val ReaderWarmthTint = Color(0xFFD99A4E)

private data class SavedReadingPosition(
    val chapterIndex: Int,
    val pageIndex: Int
)

@Composable
fun ReaderScreen(
    bookId: Long,
    libraryRepository: LibraryRepository,
    readingGoalRepository: ReadingGoalRepository? = null,
    bookGoalSnapshots: List<GoalStatusSnapshot> = emptyList(),
    preferences: AppPreferences,
    hardwareKeyController: HardwareKeyController,
    onUpdateDisplay: ((ReaderDisplaySettings) -> ReaderDisplaySettings) -> Unit,
    onUpdateButtons: ((PalmaButtonSettings) -> PalmaButtonSettings) -> Unit,
    onOpenPaperbackSync: (BookEntity) -> Unit = {},
    onOpenGoalSettings: () -> Unit = {},
    onTriggerRefresh: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val display = preferences.display
    val readerTheme = display.readerTheme

    val book by libraryRepository.observeBook(bookId).collectAsStateWithLifecycle(initialValue = null)
    val bookmarks by libraryRepository.observeBookmarks(bookId).collectAsStateWithLifecycle(initialValue = emptyList())
    val highlights by libraryRepository.observeHighlights(bookId).collectAsStateWithLifecycle(initialValue = emptyList())

    var isLoading by remember(bookId) { mutableStateOf(true) }
    var loadError by remember(bookId) { mutableStateOf<String?>(null) }

    // EPUB state
    var parsedEpub by remember(bookId) { mutableStateOf<ParsedEpubBook?>(null) }
    var currentChapterIndex by remember(bookId) { mutableIntStateOf(0) }
    var currentPageInChapter by remember(bookId) { mutableIntStateOf(0) }
    var currentChapterPageCount by remember(bookId) { mutableIntStateOf(1) }

    // PDF state
    var pdfSession by remember(bookId) { mutableStateOf<PdfDocumentSession?>(null) }
    var pdfPageIndex by remember(bookId) { mutableIntStateOf(0) }
    var pdfTotalPages by remember(bookId) { mutableIntStateOf(1) }
    var pdfCurrentBitmap by remember(bookId) { mutableStateOf<Bitmap?>(null) }
    var pdfZoom by remember(bookId) { mutableFloatStateOf(1f) }
    var pdfOffset by remember(bookId) { mutableStateOf(Offset.Zero) }

    // Kindle-style scrubber jump-back position
    var jumpBackPosition by remember(bookId) { mutableStateOf<SavedReadingPosition?>(null) }

    // UI overlay & sheet states
    var showOverlay by remember { mutableStateOf(false) }
    var showTypographySheet by remember { mutableStateOf(false) }
    var showContentsSheet by remember { mutableStateOf(false) }
    var showSearchSheet by remember { mutableStateOf(false) }
    var showGoalBreakdownSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchHits by remember { mutableStateOf<List<BookSearchHit>>(emptyList()) }
    var pendingHighlightQuote by remember { mutableStateOf<String?>(null) }
    var hudFeedback by remember { mutableStateOf<String?>(null) }
    var pageTurnCounter by remember { mutableIntStateOf(0) }

    // Live clock string for footer
    var clockText by remember { mutableStateOf(formatCurrentTime()) }
    LaunchedEffect(display.showClockInFooter) {
        if (display.showClockInFooter) {
            while (true) {
                clockText = formatCurrentTime()
                delay(30_000L)
            }
        }
    }

    val isPdf = book?.format?.equals(BookFormat.PDF.extension, ignoreCase = true) == true

    // Precompute per-chapter word counts for Kindle reading-time estimates (~240 WPM)
    val chapterWordCounts = remember(parsedEpub) {
        parsedEpub?.chapters?.map { ch ->
            ch.blocks.sumOf { block ->
                block.text.split(Regex("\\s+")).count { it.isNotBlank() }
            }.coerceAtLeast(1)
        } ?: emptyList()
    }

    // Persist exact parsed EPUB word counts & per-chapter weights so ReadingGoalEngine maps chapters to accurate pages
    LaunchedEffect(chapterWordCounts, book?.id) {
        val currentBook = book ?: return@LaunchedEffect
        if (!isPdf && chapterWordCounts.isNotEmpty()) {
            val totalWords = chapterWordCounts.sum()
            if (totalWords > 0 && (currentBook.estimatedWordCount != totalWords || currentBook.chapterWordCountsCsv.isNullOrBlank())) {
                libraryRepository.updateChapterMetrics(
                    bookId = currentBook.id,
                    wordCount = totalWords,
                    chapterWordCounts = chapterWordCounts
                )
            }
        }
    }

    val resolvedGoals = remember(bookGoalSnapshots, preferences.goals) {
        resolveReaderGoalUi(bookGoalSnapshots, preferences.goals)
    }

    val chapterRemainingMins = remember(chapterWordCounts, currentChapterIndex, currentPageInChapter, currentChapterPageCount) {
        val words = chapterWordCounts.getOrNull(currentChapterIndex) ?: 0
        val remainingFrac = (1f - (currentPageInChapter.toFloat() / currentChapterPageCount.coerceAtLeast(1).toFloat()))
            .coerceIn(0f, 1f)
        ((words * remainingFrac) / 240f).roundToInt().coerceAtLeast(1)
    }

    val bookRemainingMins = remember(chapterWordCounts, currentChapterIndex, currentPageInChapter, currentChapterPageCount) {
        if (chapterWordCounts.isEmpty()) 1
        else {
            val curWords = chapterWordCounts.getOrNull(currentChapterIndex) ?: 0
            val curRemFrac = (1f - (currentPageInChapter.toFloat() / currentChapterPageCount.coerceAtLeast(1).toFloat()))
                .coerceIn(0f, 1f)
            val futureWords = chapterWordCounts.drop(currentChapterIndex + 1).sum()
            ((curWords * curRemFrac + futureWords) / 240f).roundToInt().coerceAtLeast(1)
        }
    }

    // Keep screen on & enable hardware button capture while reading
    DisposableEffect(display.keepScreenOn) {
        hardwareKeyController.isReaderActive = true
        val activity = context as? ComponentActivity
        if (display.keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            hardwareKeyController.isReaderActive = false
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(bookId) {
        onDispose {
            pdfSession?.close()
            pdfSession = null
        }
    }

    BackHandler {
        when {
            showGoalBreakdownSheet -> showGoalBreakdownSheet = false
            showTypographySheet -> showTypographySheet = false
            showContentsSheet -> showContentsSheet = false
            showSearchSheet -> showSearchSheet = false
            showOverlay -> showOverlay = false
            else -> onClose()
        }
    }

    // Load document once book entity is ready
    LaunchedEffect(book?.filePath) {
        val b = book ?: return@LaunchedEffect
        val file = File(b.filePath)
        if (!file.exists()) {
            loadError = "Book file not found on device (${file.name})."
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        loadError = null
        if (b.format.equals("pdf", ignoreCase = true)) {
            val session = PdfDocumentSession.open(file)
            if (session == null) {
                loadError = "Could not open PDF document."
            } else {
                pdfSession = session
                pdfTotalPages = session.pageCount.coerceAtLeast(1)
                pdfPageIndex = b.currentPageIndex.coerceIn(0, pdfTotalPages - 1)
            }
        } else {
            runCatching { EpubEngine.loadBook(context, file) }
                .onSuccess { epub ->
                    parsedEpub = epub
                    currentChapterIndex = b.currentChapterIndex.coerceIn(0, (epub.chapters.size - 1).coerceAtLeast(0))
                    currentPageInChapter = b.currentPageIndex.coerceAtLeast(0)
                }
                .onFailure { err ->
                    loadError = "Failed to parse EPUB: ${err.localizedMessage ?: "Corrupt archive"}"
                }
        }
        isLoading = false
    }

    fun showTransientHud(msg: String) {
        hudFeedback = msg
    }

    LaunchedEffect(hudFeedback) {
        if (hudFeedback != null) {
            delay(1300)
            hudFeedback = null
        }
    }

    fun checkAutoRefresh() {
        val every = display.autoFullRefreshEveryPages
        if (every > 0) {
            pageTurnCounter++
            if (pageTurnCounter >= every) {
                pageTurnCounter = 0
                onTriggerRefresh()
            }
        }
    }

    fun persistProgress(screenPageDelta: Int = 0) {
        val beforeBook = book ?: return
        scope.launch {
            if (isPdf) {
                val pct = ((pdfPageIndex + 1).toFloat() / pdfTotalPages.coerceAtLeast(1).toFloat())
                libraryRepository.updateProgress(
                    bookId = beforeBook.id,
                    chapterIndex = 0,
                    pageIndex = pdfPageIndex,
                    totalPages = pdfTotalPages,
                    progressPercent = pct
                )
                val afterBook = beforeBook.copy(
                    currentChapterIndex = 0,
                    currentPageIndex = pdfPageIndex,
                    totalPages = pdfTotalPages,
                    progressPercent = pct.coerceIn(0f, 1f),
                    lastReadAt = System.currentTimeMillis()
                )
                val celebration = readingGoalRepository?.recordProgressFromReader(
                    beforeBook = beforeBook,
                    afterBook = afterBook,
                    screenPageDelta = screenPageDelta
                )
                if (celebration != null) {
                    showTransientHud(celebration)
                }
            } else {
                val epub = parsedEpub ?: return@launch
                val totalCh = epub.chapters.size.coerceAtLeast(1)
                val chapterFrac = (currentPageInChapter + 1).toFloat() / currentChapterPageCount.coerceAtLeast(1).toFloat()
                val overallPct = ((currentChapterIndex + chapterFrac) / totalCh.toFloat()).coerceIn(0f, 1f)
                libraryRepository.updateProgress(
                    bookId = beforeBook.id,
                    chapterIndex = currentChapterIndex,
                    pageIndex = currentPageInChapter,
                    totalPages = totalCh,
                    progressPercent = overallPct
                )
                val afterBook = beforeBook.copy(
                    currentChapterIndex = currentChapterIndex,
                    currentPageIndex = currentPageInChapter,
                    totalPages = totalCh,
                    progressPercent = overallPct,
                    lastReadAt = System.currentTimeMillis()
                )
                val celebration = readingGoalRepository?.recordProgressFromReader(
                    beforeBook = beforeBook,
                    afterBook = afterBook,
                    screenPageDelta = screenPageDelta
                )
                if (celebration != null) {
                    showTransientHud(celebration)
                }
            }
        }
    }

    fun goNextPage() {
        if (isPdf) {
            if (pdfPageIndex < pdfTotalPages - 1) {
                pdfPageIndex++
                pdfZoom = 1f
                pdfOffset = Offset.Zero
                checkAutoRefresh()
                persistProgress(screenPageDelta = 1)
            } else {
                showTransientHud("End of PDF")
            }
        } else {
            val epub = parsedEpub ?: return
            if (currentPageInChapter < currentChapterPageCount - 1) {
                currentPageInChapter++
                checkAutoRefresh()
                persistProgress(screenPageDelta = 1)
            } else if (currentChapterIndex < epub.chapters.lastIndex) {
                currentChapterIndex++
                currentPageInChapter = 0
                checkAutoRefresh()
                persistProgress(screenPageDelta = 1)
            } else {
                showTransientHud("End of book")
            }
        }
    }

    fun goPrevPage() {
        if (isPdf) {
            if (pdfPageIndex > 0) {
                pdfPageIndex--
                pdfZoom = 1f
                pdfOffset = Offset.Zero
                checkAutoRefresh()
                persistProgress()
            } else {
                showTransientHud("First page")
            }
        } else {
            if (currentPageInChapter > 0) {
                currentPageInChapter--
                checkAutoRefresh()
                persistProgress()
            } else if (currentChapterIndex > 0) {
                currentChapterIndex--
                currentPageInChapter = 0
                checkAutoRefresh()
                persistProgress()
            } else {
                showTransientHud("Start of book")
            }
        }
    }

    fun goNextChapter() {
        if (isPdf) {
            pdfPageIndex = (pdfPageIndex + 10).coerceAtMost(pdfTotalPages - 1)
            persistProgress()
            showTransientHud("Page ${pdfPageIndex + 1}")
        } else {
            val epub = parsedEpub ?: return
            if (currentChapterIndex < epub.chapters.lastIndex) {
                currentChapterIndex++
                currentPageInChapter = 0
                onTriggerRefresh()
                persistProgress()
                showTransientHud(epub.chapters[currentChapterIndex].title)
            }
        }
    }

    fun goPrevChapter() {
        if (isPdf) {
            pdfPageIndex = (pdfPageIndex - 10).coerceAtLeast(0)
            persistProgress()
            showTransientHud("Page ${pdfPageIndex + 1}")
        } else {
            val epub = parsedEpub ?: return
            if (currentChapterIndex > 0) {
                currentChapterIndex--
                currentPageInChapter = 0
                onTriggerRefresh()
                persistProgress()
                showTransientHud(epub.chapters[currentChapterIndex].title)
            }
        }
    }

    val isCurrentBookmarked = bookmarks.any {
        if (isPdf) it.pageIndex == pdfPageIndex
        else it.chapterIndex == currentChapterIndex && it.pageIndex == currentPageInChapter
    }

    fun toggleCurrentBookmark() {
        val b = book ?: return
        scope.launch {
            val ch = if (isPdf) 0 else currentChapterIndex
            val pg = if (isPdf) pdfPageIndex else currentPageInChapter
            if (isCurrentBookmarked) {
                libraryRepository.removeBookmarkAt(b.id, ch, pg)
                showTransientHud("Bookmark removed")
            } else {
                val label = if (isPdf) {
                    "Page ${pdfPageIndex + 1} of $pdfTotalPages"
                } else {
                    val chTitle = parsedEpub?.chapters?.getOrNull(currentChapterIndex)?.title ?: "Chapter ${currentChapterIndex + 1}"
                    "$chTitle • Pg ${currentPageInChapter + 1}"
                }
                val excerpt = if (isPdf) {
                    b.title
                } else {
                    parsedEpub?.chapters?.getOrNull(currentChapterIndex)?.blocks?.firstOrNull()?.text.orEmpty()
                }
                libraryRepository.addBookmark(b.id, ch, pg, label, excerpt)
                showTransientHud("Page bookmarked")
            }
        }
    }

    fun cycleFooterMode() {
        val nextMode = display.footerMode.next()
        onUpdateDisplay {
            it.copy(
                footerMode = nextMode,
                showStatusFooter = nextMode != FooterDisplayMode.HIDDEN
            )
        }
        showTransientHud("Footer: ${nextMode.label}")
    }

    // Listen to Boox Palma 2 Pro Physical Button Events
    LaunchedEffect(Unit) {
        hardwareKeyController.readerActions.collect { dispatched ->
            when (dispatched.action) {
                ButtonAction.NEXT_PAGE -> goNextPage()
                ButtonAction.PREV_PAGE -> goPrevPage()
                ButtonAction.NEXT_CHAPTER -> goNextChapter()
                ButtonAction.PREV_CHAPTER -> goPrevChapter()
                ButtonAction.EINK_REFRESH -> {
                    onTriggerRefresh()
                    showTransientHud("E-Ink Refresh")
                }
                ButtonAction.TOGGLE_BOOKMARK -> toggleCurrentBookmark()
                ButtonAction.CYCLE_THEME -> {
                    val themes = ReaderCanvasTheme.entries
                    val next = themes[(display.readerTheme.ordinal + 1) % themes.size]
                    onUpdateDisplay { it.copy(readerTheme = next, themeMode = next.toAppThemeMode()) }
                    showTransientHud("Theme: ${next.label}")
                }
                ButtonAction.INCREASE_FONT -> {
                    val nextSize = (display.fontSizeSp + 1f).coerceAtMost(36f)
                    onUpdateDisplay { it.copy(fontSizeSp = nextSize) }
                    showTransientHud("Font ${nextSize.roundToInt()}sp")
                }
                ButtonAction.DECREASE_FONT -> {
                    val nextSize = (display.fontSizeSp - 1f).coerceAtLeast(12f)
                    onUpdateDisplay { it.copy(fontSizeSp = nextSize) }
                    showTransientHud("Font ${nextSize.roundToInt()}sp")
                }
                ButtonAction.TOGGLE_TOOLBAR -> showOverlay = !showOverlay
                ButtonAction.NONE -> Unit
            }
        }
    }

    fun handleTapZone(tapOffset: Offset, widthPx: Float, heightPx: Float) {
        if (widthPx <= 0f || heightPx <= 0f) return
        val xFrac = (tapOffset.x / widthPx).coerceIn(0f, 1f)
        val yFrac = (tapOffset.y / heightPx).coerceIn(0f, 1f)

        // Like Kindle: tapping anywhere on the reading page closes the overlay menu
        if (showOverlay) {
            showOverlay = false
            return
        }

        when (preferences.buttons.tapZonePreset) {
            TapZonePreset.KINDLE -> when {
                xFrac < 0.30f -> goPrevPage()
                xFrac > 0.70f -> goNextPage()
                else -> showOverlay = true
            }
            TapZonePreset.RIGHT_HANDED -> when {
                xFrac in 0.30f..0.70f && yFrac in 0.25f..0.75f -> showOverlay = true
                xFrac < 0.35f && yFrac < 0.45f -> goPrevPage()
                else -> goNextPage()
            }
            TapZonePreset.LEFT_HANDED -> when {
                xFrac in 0.30f..0.70f && yFrac in 0.25f..0.75f -> showOverlay = true
                xFrac > 0.65f && yFrac < 0.45f -> goPrevPage()
                else -> goNextPage()
            }
            TapZonePreset.BUTTONS_ONLY -> {
                if (xFrac in 0.25f..0.75f && yFrac in 0.25f..0.75f) {
                    showOverlay = true
                }
            }
        }
    }

    val overallPercent = remember(isPdf, pdfPageIndex, pdfTotalPages, currentChapterIndex, currentPageInChapter, currentChapterPageCount, parsedEpub) {
        if (isPdf) {
            (((pdfPageIndex + 1).toFloat() / pdfTotalPages.coerceAtLeast(1)) * 100f).roundToInt().coerceIn(0, 100)
        } else {
            val totalCh = (parsedEpub?.chapters?.size ?: 1).coerceAtLeast(1)
            val chFrac = (currentPageInChapter + 1).toFloat() / currentChapterPageCount.coerceAtLeast(1).toFloat()
            (((currentChapterIndex + chFrac) / totalCh.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readerTheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("reader_root")
    ) {
        when {
            isLoading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = readerTheme.accent)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Opening book…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = readerTheme.text
                    )
                }
            }
            loadError != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = loadError.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = readerTheme.accent,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to library",
                            tint = readerTheme.text
                        )
                    }
                }
            }
            isPdf -> {
                PdfReaderCanvas(
                    session = pdfSession,
                    pageIndex = pdfPageIndex,
                    totalPages = pdfTotalPages,
                    display = display,
                    zoom = pdfZoom,
                    offset = pdfOffset,
                    currentBitmap = pdfCurrentBitmap,
                    clockText = clockText,
                    footerGoalSnapshot = resolvedGoals.footerSnapshot,
                    onOpenGoalBreakdown = { showGoalBreakdownSheet = true },
                    onBitmapReady = { pdfCurrentBitmap = it },
                    onTransform = { z, off ->
                        pdfZoom = z
                        pdfOffset = off
                    },
                    onTap = { pos, w, h -> handleTapZone(pos, w, h) },
                    onSwipeNext = { goNextPage() },
                    onSwipePrev = { goPrevPage() },
                    onCycleFooter = { cycleFooterMode() }
                )
            }
            parsedEpub != null -> {
                val epub = parsedEpub!!
                val chapter = epub.chapters.getOrNull(currentChapterIndex) ?: epub.chapters.first()
                EpubReaderCanvas(
                    chapterTitle = chapter.title,
                    blocks = chapter.blocks,
                    currentPage = currentPageInChapter,
                    chapterPageCount = currentChapterPageCount,
                    display = display,
                    bookTitle = book?.title ?: epub.metadata.title,
                    chapterIndex = currentChapterIndex,
                    chapterCount = epub.chapters.size,
                    overallPercent = overallPercent,
                    chapterRemainingMins = chapterRemainingMins,
                    bookRemainingMins = bookRemainingMins,
                    clockText = clockText,
                    isBookmarked = isCurrentBookmarked,
                    footerGoalSnapshot = resolvedGoals.footerSnapshot,
                    onOpenGoalBreakdown = { showGoalBreakdownSheet = true },
                    onPageCountCalculated = { count ->
                        currentChapterPageCount = count.coerceAtLeast(1)
                        if (currentPageInChapter >= currentChapterPageCount) {
                            currentPageInChapter = currentChapterPageCount - 1
                        }
                    },
                    onTap = { pos, w, h -> handleTapZone(pos, w, h) },
                    onSwipeNext = { goNextPage() },
                    onSwipePrev = { goPrevPage() },
                    onCycleFooter = { cycleFooterMode() },
                    onLongPressBlock = { block ->
                        if (block.kind != TextBlockKind.SCENE_BREAK) {
                            pendingHighlightQuote = block.text
                        }
                    }
                )
            }
        }

        // Optional Top Edge Hairline Goal Bar (when configured in Goal Display Settings)
        resolvedGoals.edgeBarSnapshot?.takeIf { !showOverlay }?.let { edgeSnap ->
            InReaderTopGoalHairline(
                snapshot = edgeSnap,
                readerTheme = readerTheme,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        // Non-blocking Warmth / Night Comfort Amber Overlay over page content
        if (display.warmthOverlayAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ReaderWarmthTint.copy(alpha = display.warmthOverlayAlpha))
            )
        }

        // Transient HUD feedback pill (e.g., "Theme: Sepia", "Footer: Time in Chapter")
        hudFeedback?.let { msg ->
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp),
                shape = RoundedCornerShape(4.dp),
                color = readerTheme.text,
                contentColor = readerTheme.background
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Kindle-style Reader Chrome Overlay (Top & Bottom Bar)
        if (showOverlay && book != null) {
            ReaderTopBar(
                title = book!!.title,
                isPdf = isPdf,
                isBookmarked = isCurrentBookmarked,
                autoCropActive = display.pdfAutoCropMargins,
                onBack = {
                    persistProgress()
                    onClose()
                },
                onOpenTypography = {
                    showOverlay = false
                    showTypographySheet = true
                },
                onToggleBookmark = { toggleCurrentBookmark() },
                onOpenSearch = {
                    showOverlay = false
                    showSearchSheet = true
                },
                onTogglePdfCrop = {
                    onUpdateDisplay { it.copy(pdfAutoCropMargins = !it.pdfAutoCropMargins) }
                },
                onRefresh = {
                    onTriggerRefresh()
                    showOverlay = false
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            val subtitleMeta = if (isPdf) {
                "Page ${pdfPageIndex + 1} of $pdfTotalPages • $overallPercent%"
            } else {
                "Pg ${currentPageInChapter + 1}/$currentChapterPageCount • ${formatReadingMinutes(chapterRemainingMins)} left in ch. • $overallPercent%"
            }

            ReaderBottomBar(
                chapterTitle = if (isPdf) "Page ${pdfPageIndex + 1} / $pdfTotalPages"
                else parsedEpub?.chapters?.getOrNull(currentChapterIndex)?.title ?: "",
                subtitleMeta = subtitleMeta,
                sliderValue = if (isPdf) pdfPageIndex.toFloat() else currentChapterIndex.toFloat(),
                sliderMax = if (isPdf) (pdfTotalPages - 1).coerceAtLeast(1).toFloat()
                else ((parsedEpub?.chapters?.size ?: 1) - 1).coerceAtLeast(1).toFloat(),
                canJumpBack = jumpBackPosition != null,
                onJumpBack = {
                    jumpBackPosition?.let { saved ->
                        if (isPdf) {
                            pdfPageIndex = saved.pageIndex.coerceIn(0, pdfTotalPages - 1)
                        } else {
                            currentChapterIndex = saved.chapterIndex
                            currentPageInChapter = saved.pageIndex
                        }
                        jumpBackPosition = null
                        persistProgress()
                        showTransientHud("Returned to previous spot")
                    }
                },
                onSliderChange = { v ->
                    if (jumpBackPosition == null) {
                        jumpBackPosition = SavedReadingPosition(
                            chapterIndex = if (isPdf) 0 else currentChapterIndex,
                            pageIndex = if (isPdf) pdfPageIndex else currentPageInChapter
                        )
                    }
                    if (isPdf) {
                        pdfPageIndex = v.roundToInt().coerceIn(0, pdfTotalPages - 1)
                        pdfZoom = 1f
                        pdfOffset = Offset.Zero
                    } else {
                        currentChapterIndex = v.roundToInt()
                            .coerceIn(0, ((parsedEpub?.chapters?.size ?: 1) - 1).coerceAtLeast(0))
                        currentPageInChapter = 0
                    }
                    persistProgress()
                },
                onOpenContents = {
                    showOverlay = false
                    showContentsSheet = true
                },
                onOpenTypography = {
                    showOverlay = false
                    showTypographySheet = true
                },
                onPrevChapter = { goPrevChapter() },
                onNextChapter = { goNextChapter() },
                onPrev = { goPrevPage() },
                onNext = { goNextPage() },
                goalSnapshots = resolvedGoals.overlaySnapshots,
                onOpenGoalBreakdown = {
                    showOverlay = false
                    showGoalBreakdownSheet = true
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    // Kindle-style 4-Tab Appearance Sheet
    if (showTypographySheet) {
        ReaderDisplaySheet(
            display = display,
            buttons = preferences.buttons,
            isPdf = isPdf,
            onUpdateDisplay = onUpdateDisplay,
            onUpdateButtons = onUpdateButtons,
            onTriggerRefresh = onTriggerRefresh,
            onDismiss = { showTypographySheet = false }
        )
    }

    if (showContentsSheet) {
        val tocList = if (isPdf) {
            (0 until pdfTotalPages).map { idx ->
                com.example.reader.EpubTocItem("Page ${idx + 1}", idx)
            }
        } else {
            parsedEpub?.toc ?: emptyList()
        }
        ReaderContentsSheet(
            toc = tocList,
            currentChapterIndex = if (isPdf) pdfPageIndex else currentChapterIndex,
            bookmarks = bookmarks,
            highlights = highlights,
            onSelectChapter = { idx ->
                jumpBackPosition = SavedReadingPosition(
                    chapterIndex = if (isPdf) 0 else currentChapterIndex,
                    pageIndex = if (isPdf) pdfPageIndex else currentPageInChapter
                )
                if (isPdf) {
                    pdfPageIndex = idx.coerceIn(0, pdfTotalPages - 1)
                } else {
                    currentChapterIndex = idx
                    currentPageInChapter = 0
                }
                persistProgress()
            },
            onSelectBookmark = { bm ->
                if (isPdf) {
                    pdfPageIndex = bm.pageIndex.coerceIn(0, pdfTotalPages - 1)
                } else {
                    currentChapterIndex = bm.chapterIndex
                    currentPageInChapter = bm.pageIndex
                }
                persistProgress()
            },
            onDeleteBookmark = { id -> scope.launch { libraryRepository.deleteBookmark(id) } },
            onSelectHighlight = { hl ->
                currentChapterIndex = hl.chapterIndex
                currentPageInChapter = hl.pageIndex
                persistProgress()
            },
            onDeleteHighlight = { id -> scope.launch { libraryRepository.deleteHighlight(id) } },
            onDismiss = { showContentsSheet = false }
        )
    }

    if (showSearchSheet && !isPdf && parsedEpub != null) {
        InBookSearchSheet(
            query = searchQuery,
            hits = searchHits,
            onQueryChange = { q ->
                searchQuery = q
                searchHits = EpubEngine.searchInBook(parsedEpub!!, q)
            },
            onSelectHit = { hit ->
                jumpBackPosition = SavedReadingPosition(currentChapterIndex, currentPageInChapter)
                currentChapterIndex = hit.chapterIndex
                currentPageInChapter = 0
                persistProgress()
            },
            onDismiss = { showSearchSheet = false }
        )
    }

    pendingHighlightQuote?.let { quote ->
        AddHighlightDialog(
            quote = quote,
            onSave = { note ->
                val b = book
                if (b != null) {
                    scope.launch {
                        libraryRepository.addHighlight(
                            bookId = b.id,
                            chapterIndex = currentChapterIndex,
                            pageIndex = currentPageInChapter,
                            quote = quote,
                            note = note
                        )
                        showTransientHud("Highlight saved")
                    }
                }
                pendingHighlightQuote = null
            },
            onDismiss = { pendingHighlightQuote = null }
        )
    }

    if (showGoalBreakdownSheet && book != null && bookGoalSnapshots.isNotEmpty()) {
        InReaderGoalBreakdownSheet(
            book = book!!,
            snapshots = bookGoalSnapshots,
            goalPrefs = preferences.goals,
            onOpenPaperbackSync = { onOpenPaperbackSync(book!!) },
            onOpenGoalSettings = onOpenGoalSettings,
            onDismiss = { showGoalBreakdownSheet = false }
        )
    }
}

@Composable
private fun EpubReaderCanvas(
    chapterTitle: String,
    blocks: List<ReaderBlock>,
    currentPage: Int,
    chapterPageCount: Int,
    display: ReaderDisplaySettings,
    bookTitle: String,
    chapterIndex: Int,
    chapterCount: Int,
    overallPercent: Int,
    chapterRemainingMins: Int,
    bookRemainingMins: Int,
    clockText: String,
    isBookmarked: Boolean,
    footerGoalSnapshot: GoalStatusSnapshot?,
    onOpenGoalBreakdown: () -> Unit,
    onPageCountCalculated: (Int) -> Unit,
    onTap: (Offset, Float, Float) -> Unit,
    onSwipeNext: () -> Unit,
    onSwipePrev: () -> Unit,
    onCycleFooter: () -> Unit,
    onLongPressBlock: (ReaderBlock) -> Unit
) {
    val readerTheme = display.readerTheme
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 54.dp.toPx() }

    val latestOnTap by rememberUpdatedState(onTap)
    val latestSwipeNext by rememberUpdatedState(onSwipeNext)
    val latestSwipePrev by rememberUpdatedState(onSwipePrev)
    val latestLongPressBlock by rememberUpdatedState(onLongPressBlock)

    var viewportPosInWindow by remember { mutableStateOf(Offset.Zero) }
    var viewportSizePx by remember { mutableStateOf(IntSize.Zero) }

    Column(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    viewportPosInWindow = coords.positionInWindow()
                    viewportSizePx = coords.size
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        latestOnTap(offset, size.width.toFloat(), size.height.toFloat())
                    }
                }
                .pointerInput(display.swipeToTurnPages, display.layoutMode) {
                    if (display.swipeToTurnPages && display.layoutMode == ReadingLayoutMode.PAGINATED) {
                        var totalDragX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDragX = 0f },
                            onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount },
                            onDragEnd = {
                                when {
                                    totalDragX <= -swipeThresholdPx -> latestSwipeNext()
                                    totalDragX >= swipeThresholdPx -> latestSwipePrev()
                                }
                            }
                        )
                    }
                }
        ) {
            val widthDp = maxWidth.value
            val heightDp = maxHeight.value

            val pages = remember(
                blocks,
                widthDp.roundToInt(),
                heightDp.roundToInt(),
                display.fontSizeSp,
                display.lineHeightMultiplier,
                display.horizontalMarginDp,
                display.verticalMarginDp,
                display.paragraphSpacingDp,
                display.letterSpacingSp
            ) {
                EpubEngine.paginateChapter(
                    blocks = blocks,
                    viewportWidthDp = widthDp,
                    viewportHeightDp = heightDp,
                    fontSizeSp = display.fontSizeSp,
                    lineHeightMultiplier = display.lineHeightMultiplier,
                    horizontalMarginDp = display.horizontalMarginDp,
                    verticalMarginDp = display.verticalMarginDp,
                    paragraphSpacingDp = display.paragraphSpacingDp,
                    letterSpacingSp = display.letterSpacingSp
                )
            }

            LaunchedEffect(pages.size) {
                onPageCountCalculated(pages.size)
            }

            val visibleBlocks = if (display.layoutMode == ReadingLayoutMode.SCROLL) {
                blocks
            } else {
                pages.getOrElse(currentPage.coerceIn(0, pages.lastIndex)) { emptyList() }
            }

            val handleBlockWindowTap: (Offset) -> Unit = { windowTapPos ->
                val localInViewport = windowTapPos - viewportPosInWindow
                latestOnTap(
                    localInViewport,
                    viewportSizePx.width.toFloat(),
                    viewportSizePx.height.toFloat()
                )
            }

            if (display.layoutMode == ReadingLayoutMode.SCROLL) {
                LazyColumn(
                    contentPadding = PaddingValues(
                        horizontal = display.horizontalMarginDp.dp,
                        vertical = display.verticalMarginDp.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(display.paragraphSpacingDp.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(visibleBlocks) { block ->
                        ReaderBlockView(
                            block = block,
                            display = display,
                            onTapWindowOffset = handleBlockWindowTap,
                            onLongPress = { latestLongPressBlock(block) }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = display.horizontalMarginDp.dp,
                            vertical = display.verticalMarginDp.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(display.paragraphSpacingDp.dp)
                ) {
                    visibleBlocks.forEach { block ->
                        ReaderBlockView(
                            block = block,
                            display = display,
                            onTapWindowOffset = handleBlockWindowTap,
                            onLongPress = { latestLongPressBlock(block) }
                        )
                    }
                }
            }

            // Subtle top-right ribbon indicator if page is bookmarked
            if (isBookmarked) {
                Icon(
                    imageVector = Icons.Default.Bookmark,
                    contentDescription = "Bookmarked page",
                    tint = readerTheme.accent,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 14.dp, top = 4.dp)
                        .size(20.dp)
                )
            }
        }

        // Kindle-style Tap-to-Cycle Reading Footer
        if (display.footerMode == FooterDisplayMode.HIDDEN || !display.showStatusFooter) {
            // Subtle bottom tap zone to easily cycle footer back on
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clickable(onClick = onCycleFooter)
            )
        } else {
            HorizontalDivider(color = readerTheme.border, thickness = 0.5.dp)
            val leftText = when (display.footerMode) {
                FooterDisplayMode.PAGE_AND_PERCENT -> chapterTitle.ifBlank { bookTitle }
                FooterDisplayMode.TIME_IN_CHAPTER -> "${formatReadingMinutes(chapterRemainingMins)} left in chapter"
                FooterDisplayMode.TIME_IN_BOOK -> "${formatReadingMinutes(bookRemainingMins)} left in book"
                FooterDisplayMode.CHAPTER_TITLE -> chapterTitle.ifBlank { bookTitle }
                FooterDisplayMode.HIDDEN -> ""
            }
            val rightCore = when (display.footerMode) {
                FooterDisplayMode.PAGE_AND_PERCENT -> "Pg ${currentPage + 1}/$chapterPageCount • $overallPercent%"
                FooterDisplayMode.TIME_IN_CHAPTER -> "$overallPercent%"
                FooterDisplayMode.TIME_IN_BOOK -> "$overallPercent%"
                FooterDisplayMode.CHAPTER_TITLE -> "Ch ${chapterIndex + 1}/$chapterCount"
                FooterDisplayMode.HIDDEN -> ""
            }
            val rightText = if (display.showClockInFooter) "$rightCore  •  $clockText" else rightCore

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCycleFooter)
                    .padding(horizontal = display.horizontalMarginDp.dp, vertical = 4.dp)
                    .testTag("reader_footer_bar"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = leftText,
                    style = MaterialTheme.typography.labelSmall,
                    color = readerTheme.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (footerGoalSnapshot != null) {
                    Spacer(Modifier.width(8.dp))
                    InReaderFooterGoalPill(
                        snapshot = footerGoalSnapshot,
                        readerTheme = readerTheme,
                        onClick = onOpenGoalBreakdown
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = rightText,
                    style = MaterialTheme.typography.labelSmall,
                    color = readerTheme.secondaryText,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ReaderBlockView(
    block: ReaderBlock,
    display: ReaderDisplaySettings,
    onTapWindowOffset: (Offset) -> Unit,
    onLongPress: () -> Unit
) {
    val readerTheme = display.readerTheme
    val fontFamily = display.fontChoice.toFontFamily()
    val baseWeight = display.toFontWeight()
    val align = if (display.justifyText) TextAlign.Justify else TextAlign.Start
    val tracking = display.letterSpacingSp.sp

    val latestTap by rememberUpdatedState(onTapWindowOffset)
    val latestLongPress by rememberUpdatedState(onLongPress)
    var blockPosInWindow by remember { mutableStateOf(Offset.Zero) }

    val gestureModifier = Modifier
        .onGloballyPositioned { coords -> blockPosInWindow = coords.positionInWindow() }
        .pointerInput(block) {
            detectTapGestures(
                onTap = { localOffset ->
                    latestTap(blockPosInWindow + localOffset)
                },
                onLongPress = {
                    latestLongPress()
                }
            )
        }

    when (block.kind) {
        TextBlockKind.SCENE_BREAK -> {
            Text(
                text = "•  •  •",
                style = MaterialTheme.typography.labelMedium,
                color = readerTheme.secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            )
        }
        TextBlockKind.HEADING_1 -> {
            Text(
                text = block.text,
                fontFamily = NewsreaderFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (display.fontSizeSp * 1.35f).sp,
                lineHeight = (display.fontSizeSp * 1.65f).sp,
                letterSpacing = tracking,
                color = readerTheme.text,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(gestureModifier)
                    .padding(top = 6.dp, bottom = 4.dp)
            )
        }
        TextBlockKind.HEADING_2 -> {
            Text(
                text = block.text,
                fontFamily = NewsreaderFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (display.fontSizeSp * 1.15f).sp,
                lineHeight = (display.fontSizeSp * 1.45f).sp,
                letterSpacing = tracking,
                color = readerTheme.text,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(gestureModifier)
                    .padding(top = 4.dp, bottom = 2.dp)
            )
        }
        TextBlockKind.BLOCKQUOTE -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(gestureModifier)
                    .padding(vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(36.dp)
                        .background(readerTheme.accent)
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = buildStyledText(block),
                    fontFamily = fontFamily,
                    fontStyle = FontStyle.Italic,
                    fontWeight = baseWeight,
                    fontSize = (display.fontSizeSp * 0.96f).sp,
                    lineHeight = (display.fontSizeSp * display.lineHeightMultiplier).sp,
                    letterSpacing = tracking,
                    color = readerTheme.secondaryText,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        TextBlockKind.LIST_ITEM -> {
            Text(
                text = "•  ${block.text}",
                fontFamily = fontFamily,
                fontWeight = baseWeight,
                fontSize = display.fontSizeSp.sp,
                lineHeight = (display.fontSizeSp * display.lineHeightMultiplier).sp,
                letterSpacing = tracking,
                color = readerTheme.text,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(gestureModifier)
                    .padding(start = 10.dp)
            )
        }
        TextBlockKind.PARAGRAPH -> {
            Text(
                text = buildStyledText(block),
                fontFamily = fontFamily,
                fontWeight = baseWeight,
                fontSize = display.fontSizeSp.sp,
                lineHeight = (display.fontSizeSp * display.lineHeightMultiplier).sp,
                letterSpacing = tracking,
                textAlign = align,
                style = MaterialTheme.typography.bodyLarge.copy(
                    textIndent = if (display.firstLineIndent) {
                        TextIndent(firstLine = (display.fontSizeSp * 1.4f).sp)
                    } else {
                        TextIndent.None
                    }
                ),
                color = readerTheme.text,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(gestureModifier)
            )
        }
    }
}

private fun buildStyledText(block: ReaderBlock) = buildAnnotatedString {
    append(block.text)
    block.spans.forEach { span ->
        if (span.start in 0 until block.text.length && span.end in (span.start + 1)..block.text.length) {
            addStyle(
                style = SpanStyle(
                    fontWeight = if (span.bold) FontWeight.Bold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null
                ),
                start = span.start,
                end = span.end
            )
        }
    }
}

@Composable
private fun PdfReaderCanvas(
    session: PdfDocumentSession?,
    pageIndex: Int,
    totalPages: Int,
    display: ReaderDisplaySettings,
    zoom: Float,
    offset: Offset,
    currentBitmap: Bitmap?,
    clockText: String,
    footerGoalSnapshot: GoalStatusSnapshot?,
    onOpenGoalBreakdown: () -> Unit,
    onBitmapReady: (Bitmap?) -> Unit,
    onTransform: (Float, Offset) -> Unit,
    onTap: (Offset, Float, Float) -> Unit,
    onSwipeNext: () -> Unit,
    onSwipePrev: () -> Unit,
    onCycleFooter: () -> Unit
) {
    val readerTheme = display.readerTheme
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 54.dp.toPx() }

    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnTransform by rememberUpdatedState(onTransform)
    val latestSwipeNext by rememberUpdatedState(onSwipeNext)
    val latestSwipePrev by rememberUpdatedState(onSwipePrev)
    val latestZoom by rememberUpdatedState(zoom)
    val latestOffset by rememberUpdatedState(offset)

    Column(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (latestZoom > 1.05f) latestOnTransform(1f, Offset.Zero)
                            else latestOnTransform(1.85f, Offset.Zero)
                        },
                        onTap = { pos ->
                            latestOnTap(pos, size.width.toFloat(), size.height.toFloat())
                        }
                    )
                }
                .pointerInput(display.swipeToTurnPages) {
                    if (display.swipeToTurnPages) {
                        var totalDragX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDragX = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                if (latestZoom <= 1.02f) {
                                    totalDragX += dragAmount
                                }
                            },
                            onDragEnd = {
                                if (latestZoom <= 1.02f) {
                                    when {
                                        totalDragX <= -swipeThresholdPx -> latestSwipeNext()
                                        totalDragX >= swipeThresholdPx -> latestSwipePrev()
                                    }
                                }
                            }
                        )
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val newZoom = (latestZoom * gestureZoom).coerceIn(1f, 3.5f)
                        val newOffset = if (newZoom <= 1.02f) {
                            Offset.Zero
                        } else {
                            Offset(
                                x = (latestOffset.x + pan.x).coerceIn(-600f, 600f),
                                y = (latestOffset.y + pan.y).coerceIn(-900f, 900f)
                            )
                        }
                        latestOnTransform(newZoom, newOffset)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val widthPx = with(density) { maxWidth.toPx().roundToInt().coerceAtLeast(720) }

            LaunchedEffect(session, pageIndex, widthPx, display.pdfAutoCropMargins) {
                if (session == null) return@LaunchedEffect
                val bmp = session.renderPage(pageIndex, widthPx, display.pdfAutoCropMargins)
                onBitmapReady(bmp)
                if (pageIndex + 1 < totalPages) {
                    session.renderPage(pageIndex + 1, widthPx, display.pdfAutoCropMargins)
                }
            }

            val colorFilter = remember(display.pdfContrastBoost, readerTheme.isDark, display.pdfInvertInDark) {
                val c = display.pdfContrastBoost
                val t = (-0.5f * c + 0.5f) * 255f
                val contrastMatrix = ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                if (readerTheme.isDark && display.pdfInvertInDark) {
                    val invert = ColorMatrix(
                        floatArrayOf(
                            -1f, 0f, 0f, 0f, 255f,
                            0f, -1f, 0f, 0f, 255f,
                            0f, 0f, -1f, 0f, 255f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    contrastMatrix.timesAssign(invert)
                }
                ColorFilter.colorMatrix(contrastMatrix)
            }

            if (currentBitmap != null && !currentBitmap.isRecycled) {
                Image(
                    bitmap = currentBitmap.asImageBitmap(),
                    contentDescription = "PDF page ${pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    colorFilter = colorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = zoom,
                            scaleY = zoom,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            } else {
                CircularProgressIndicator(color = readerTheme.accent)
            }
        }

        if (display.showStatusFooter && display.footerMode != FooterDisplayMode.HIDDEN) {
            HorizontalDivider(color = readerTheme.border, thickness = 0.5.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCycleFooter)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (display.pdfAutoCropMargins) "PDF • AUTO-CROP" else "PDF • ORIGINAL",
                    style = MaterialTheme.typography.labelSmall,
                    color = readerTheme.secondaryText
                )
                if (footerGoalSnapshot != null) {
                    Spacer(Modifier.width(8.dp))
                    InReaderFooterGoalPill(
                        snapshot = footerGoalSnapshot,
                        readerTheme = readerTheme,
                        onClick = onOpenGoalBreakdown
                    )
                }
                val pct = (((pageIndex + 1).toFloat() / totalPages.coerceAtLeast(1)) * 100).roundToInt()
                val right = "Page ${pageIndex + 1} / $totalPages • $pct%"
                Text(
                    text = if (display.showClockInFooter) "$right  •  $clockText" else right,
                    style = MaterialTheme.typography.labelSmall,
                    color = readerTheme.secondaryText
                )
            }
        }
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    isPdf: Boolean,
    isBookmarked: Boolean,
    autoCropActive: Boolean,
    onBack: () -> Unit,
    onOpenTypography: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenSearch: () -> Unit,
    onTogglePdfCrop: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inkColors = LocalInkwellColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, inkColors.borderStrong)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("reader_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back_desc))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            // Kindle-style prominent "Aa" appearance button in top bar
            IconButton(
                onClick = onOpenTypography,
                modifier = Modifier.testTag("reader_top_aa_button")
            ) {
                Text(
                    text = "Aa",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (isPdf) {
                IconButton(onClick = onTogglePdfCrop) {
                    Icon(
                        Icons.Default.Crop,
                        contentDescription = "Toggle PDF margin auto-crop",
                        tint = if (autoCropActive) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("reader_search_button")
                ) {
                    Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search_in_book_desc))
                }
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("reader_refresh_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.eink_refresh_desc))
            }
            IconButton(
                onClick = onToggleBookmark,
                modifier = Modifier.testTag("reader_bookmark_button")
            ) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = stringResource(R.string.bookmark_desc),
                    tint = if (isBookmarked) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ReaderBottomBar(
    chapterTitle: String,
    subtitleMeta: String,
    sliderValue: Float,
    sliderMax: Float,
    canJumpBack: Boolean,
    onJumpBack: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onOpenContents: () -> Unit,
    onOpenTypography: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    goalSnapshots: List<GoalStatusSnapshot> = emptyList(),
    onOpenGoalBreakdown: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val inkColors = LocalInkwellColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, inkColors.borderStrong)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            if (goalSnapshots.isNotEmpty()) {
                InReaderOverlayGoalStrip(
                    snapshots = goalSnapshots,
                    onOpenBreakdown = onOpenGoalBreakdown
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chapterTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitleMeta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (canJumpBack) {
                    Surface(
                        onClick = onJumpBack,
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier.testTag("reader_jump_back_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Jump back to previous location",
                                modifier = Modifier.size(16.dp),
                                tint = inkColors.accentRibbon
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "BACK",
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColors.accentRibbon,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onPrevChapter,
                    modifier = Modifier.testTag("reader_prev_chapter_button")
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous chapter")
                }
                Slider(
                    value = sliderValue.coerceIn(0f, sliderMax),
                    onValueChange = onSliderChange,
                    valueRange = 0f..sliderMax,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onNextChapter,
                    modifier = Modifier.testTag("reader_next_chapter_button")
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next chapter")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenContents,
                    modifier = Modifier.testTag("reader_toc_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = stringResource(R.string.toc_desc))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = onPrev,
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, inkColors.borderSubtle),
                        modifier = Modifier.testTag("reader_prev_page_button")
                    ) {
                        Text(
                            text = "← PREV",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                    Surface(
                        onClick = onNext,
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier.testTag("reader_next_page_button")
                    ) {
                        Text(
                            text = "NEXT →",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onOpenTypography,
                    modifier = Modifier.testTag("reader_typography_button")
                ) {
                    Text(
                        text = "Aa",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun formatReadingMinutes(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(1)
    return if (safe < 60) {
        "$safe min"
    } else {
        val h = safe / 60
        val m = safe % 60
        if (m == 0) "$h hr" else "${h}h ${m}m"
    }
}

private fun formatCurrentTime(): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
}
