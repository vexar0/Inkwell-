package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.BookEntity
import com.example.data.local.ReadingGoalType
import com.example.data.local.UserProfileEntity
import com.example.ui.components.BookCoverThumbnail
import com.example.ui.components.EInkCard
import com.example.ui.components.FormatBadge
import com.example.ui.components.formatFileSize
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.viewmodel.GoalsUiState
import com.example.ui.viewmodel.LibraryFilter
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.UpdateUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    activeProfile: UserProfileEntity?,
    goalsState: GoalsUiState = GoalsUiState(),
    updateState: UpdateUiState = UpdateUiState(),
    onOpenGoalsManager: () -> Unit = {},
    onQuickCreateGoal: (ReadingGoalType) -> Unit = {},
    onSetGoalForBook: (BookEntity) -> Unit = {},
    onSyncPaperbackForBook: (BookEntity) -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {},
    onDismissUpdateBanner: () -> Unit = {},
    onOpenBook: (Long) -> Unit,
    onGoToArchive: () -> Unit,
    onOpenProfileSwitcher: () -> Unit,
    onTriggerRefresh: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val inkColors = LocalInkwellColors.current
    var showSearch by remember { mutableStateOf(false) }
    var selectedBookForMenu by remember { mutableStateOf<BookEntity?>(null) }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importDocument(uri)
        }
    }

    val openImportPicker = {
        documentPicker.launch(
            arrayOf(
                "application/epub+zip",
                "application/pdf",
                "text/plain",
                "application/octet-stream"
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Editorial Header with Netflix-style Active Profile Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (activeProfile != null) "INKWELL • ${activeProfile.name.uppercase()}" else "INKWELL",
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColors.accentRibbon,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                activeProfile?.let { profile ->
                    ProfileHeaderChip(
                        profile = profile,
                        onClick = onOpenProfileSwitcher
                    )
                    Spacer(Modifier.width(2.dp))
                }
                IconButton(
                    onClick = { showSearch = !showSearch },
                    modifier = Modifier.testTag("library_search_toggle")
                ) {
                    Icon(
                        imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = "Filter library",
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = { viewModel.toggleGridView() },
                    modifier = Modifier.testTag("library_layout_toggle")
                ) {
                    Icon(
                        imageVector = if (state.isGridView) Icons.Default.ViewAgenda else Icons.Default.GridView,
                        contentDescription = "Toggle list or grid view",
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = openImportPicker,
                    modifier = Modifier.testTag("library_import_icon_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.action_import_book),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        if (showSearch) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                placeholder = { Text("Filter by title or author…") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("library_search_input")
            )
        }

        // GitHub Release Update Banner (when a newer release is available & not skipped)
        val bannerRelease = updateState.availableRelease
        if (updateState.shouldShowBanner && bannerRelease != null) {
            UpdateAvailableBanner(
                currentVersion = updateState.currentVersion,
                release = bannerRelease,
                downloadState = updateState.downloadState,
                onInspectUpdate = onOpenUpdateSheet,
                onDismiss = onDismissUpdateBanner
            )
        }

        // Status banner if importing or message available
        state.statusMessage?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .border(1.dp, inkColors.borderStrong, RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = viewModel::clearMessage) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss message",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (state.isImporting) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                color = inkColors.accentRibbon
            )
        }

        // Shelf Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibraryFilter.entries.forEach { filter ->
                val selected = state.selectedFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.setFilter(filter) },
                    label = {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = inkColors.borderSubtle,
                        selectedBorderColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("library_filter_${filter.name.lowercase()}")
                )
            }
        }

        HorizontalDivider(color = inkColors.borderSubtle)

        if (state.books.isEmpty() && state.selectedFilter == LibraryFilter.ALL && state.searchQuery.isBlank()) {
            EmptyLibraryView(
                goalsState = goalsState,
                onOpenGoalsManager = onOpenGoalsManager,
                onQuickCreateGoal = onQuickCreateGoal,
                onOpenBook = onOpenBook,
                onImportClick = openImportPicker,
                onSearchArchiveClick = onGoToArchive,
                onLoadGuideClick = {
                    viewModel.installPalmaGuide { bookId -> onOpenBook(bookId) }
                }
            )
        } else if (state.books.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "No matching books",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Try clearing your search or switching shelf filters.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else if (state.isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (state.selectedFilter == LibraryFilter.ALL && state.searchQuery.isBlank()) {
                    item(key = "goals_summary_grid", span = { GridItemSpan(maxLineSpan) }) {
                        LibraryReadingGoalsSummaryCard(
                            goalsState = goalsState,
                            onOpenGoalsManager = onOpenGoalsManager,
                            onQuickCreateGoal = onQuickCreateGoal,
                            onOpenBook = onOpenBook
                        )
                    }
                }
                items(state.books, key = { it.id }) { book ->
                    LibraryGridCard(
                        book = book,
                        onClick = { onOpenBook(book.id) },
                        onMenuClick = { selectedBookForMenu = book }
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (state.selectedFilter == LibraryFilter.ALL && state.searchQuery.isBlank()) {
                    item(key = "goals_summary_list") {
                        LibraryReadingGoalsSummaryCard(
                            goalsState = goalsState,
                            onOpenGoalsManager = onOpenGoalsManager,
                            onQuickCreateGoal = onQuickCreateGoal,
                            onOpenBook = onOpenBook
                        )
                    }
                }

                state.continueReadingBook?.takeIf {
                    state.selectedFilter == LibraryFilter.ALL && state.searchQuery.isBlank()
                }?.let { current ->
                    item(key = "continue_hero") {
                        ContinueReadingHeroCard(
                            book = current,
                            onContinue = { onOpenBook(current.id) }
                        )
                    }
                }

                item(key = "section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SHELF • ${state.books.size} VOLUMES",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onTriggerRefresh,
                            modifier = Modifier.testTag("library_eink_refresh_button")
                        ) {
                            Text(
                                text = "E-INK REFRESH",
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColors.accentRibbon
                            )
                        }
                    }
                }

                items(state.books, key = { it.id }) { book ->
                    LibraryListRow(
                        book = book,
                        onClick = { onOpenBook(book.id) },
                        onMenuClick = { selectedBookForMenu = book }
                    )
                }
            }
        }
    }

    // Book Action Bottom Sheet
    selectedBookForMenu?.let { book ->
        ModalBottomSheet(
            onDismissRequest = { selectedBookForMenu = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${book.author} • ${book.format.uppercase()} • ${formatFileSize(book.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = inkColors.borderSubtle)
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clickable {
                            selectedBookForMenu = null
                            onOpenBook(book.id)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null)
                    Spacer(Modifier.width(14.dp))
                    Text("Open in Reader", style = MaterialTheme.typography.titleMedium)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clickable {
                            selectedBookForMenu = null
                            onSetGoalForBook(book)
                        }
                        .testTag("book_menu_set_goal"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Flag, contentDescription = null, tint = inkColors.accentRibbon)
                    Spacer(Modifier.width(14.dp))
                    Text("Set Reading Goal / Schedule", style = MaterialTheme.typography.titleMedium)
                }

                if (!book.format.equals("pdf", ignoreCase = true)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clickable {
                                selectedBookForMenu = null
                                onSyncPaperbackForBook(book)
                            }
                            .testTag("book_menu_sync_paperback"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Sync Paperback Page Count", style = MaterialTheme.typography.titleMedium)
                            book.printPageCount?.let { printPages ->
                                Text(
                                    text = "$printPages pp. • ${book.printEditionLabel ?: "Synced edition"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = inkColors.accentRibbon,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clickable {
                            viewModel.toggleFavorite(book)
                            selectedBookForMenu = null
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (book.isFavorite) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        if (book.isFavorite) "Remove from Saved" else "Save to Favorites",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clickable {
                            viewModel.deleteBook(book)
                            selectedBookForMenu = null
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = inkColors.accentRibbon
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "Delete from Device",
                        style = MaterialTheme.typography.titleMedium,
                        color = inkColors.accentRibbon
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ContinueReadingHeroCard(
    book: BookEntity,
    onContinue: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val pct = (book.progressPercent * 100).roundToInt().coerceIn(0, 100)

    EInkCard(
        strongBorder = true,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onContinue)
            .testTag("continue_reading_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCoverThumbnail(
                title = book.title,
                author = book.author,
                format = book.format,
                coverModel = book.coverPath,
                width = 68.dp,
                height = 98.dp
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "CURRENTLY READING",
                        style = MaterialTheme.typography.labelSmall,
                        color = inkColors.accentRibbon
                    )
                    FormatBadge(format = book.format, accent = false)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { book.progressPercent.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = inkColors.accentRibbon,
                    trackColor = inkColors.borderSubtle
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$pct% • Resume reading →",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun LibraryListRow(
    book: BookEntity,
    onClick: () -> Unit,
    onMenuClick: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val pct = (book.progressPercent * 100).roundToInt().coerceIn(0, 100)

    EInkCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("book_item_${book.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BookCoverThumbnail(
                title = book.title,
                author = book.author,
                format = book.format,
                coverModel = book.coverPath,
                width = 48.dp,
                height = 68.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FormatBadge(format = book.format)
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (pct > 0) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatFileSize(book.fileSizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.testTag("book_menu_${book.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Book options",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun LibraryGridCard(
    book: BookEntity,
    onClick: () -> Unit,
    onMenuClick: () -> Unit
) {
    val pct = (book.progressPercent * 100).roundToInt().coerceIn(0, 100)
    EInkCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("book_grid_item_${book.id}")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                BookCoverThumbnail(
                    title = book.title,
                    author = book.author,
                    format = book.format,
                    coverModel = book.coverPath,
                    width = 116.dp,
                    height = 160.dp
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = book.author,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FormatBadge(format = book.format)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall
                    )
                    IconButton(onClick = onMenuClick) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Book options",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryView(
    goalsState: GoalsUiState,
    onOpenGoalsManager: () -> Unit,
    onQuickCreateGoal: (ReadingGoalType) -> Unit,
    onOpenBook: (Long) -> Unit,
    onImportClick: () -> Unit,
    onSearchArchiveClick: () -> Unit,
    onLoadGuideClick: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_library_1798225928424)
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "empty_goals_summary") {
            LibraryReadingGoalsSummaryCard(
                goalsState = goalsState,
                onOpenGoalsManager = onOpenGoalsManager,
                onQuickCreateGoal = onQuickCreateGoal,
                onOpenBook = onOpenBook
            )
            Spacer(Modifier.height(16.dp))
        }
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, inkColors.borderSubtle),
                color = MaterialTheme.colorScheme.surface
            ) {
                AsyncImage(
                    model = R.drawable.img_empty_library_1798225928424,
                    contentDescription = "Editorial illustration of books and pocket e-reader",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.empty_library_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.empty_library_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))

            Button(
                onClick = onImportClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_import_book_button"),
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_import_book))
            }

            Spacer(Modifier.height(10.dp))

            OutlinedButton(
                onClick = onSearchArchiveClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("empty_search_archive_button"),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.5.dp, inkColors.borderStrong)
            ) {
                Icon(Icons.Default.TravelExplore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_browse_discover))
            }

            Spacer(Modifier.height(14.dp))

            TextButton(
                onClick = onLoadGuideClick,
                modifier = Modifier.testTag("empty_load_palma_guide_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = inkColors.accentRibbon
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_load_guide),
                    color = inkColors.accentRibbon,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
