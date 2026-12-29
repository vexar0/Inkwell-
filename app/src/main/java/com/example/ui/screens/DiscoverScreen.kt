package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ZLibrarySettings
import com.example.data.remote.CatalogBook
import com.example.data.remote.OpenLibraryEnrichment
import com.example.ui.components.BookCoverThumbnail
import com.example.ui.components.EInkCard
import com.example.ui.components.FormatBadge
import com.example.ui.theme.LocalInkwellColors
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.viewmodel.CuratedCollection
import com.example.ui.viewmodel.DefaultCuratedCollections
import com.example.ui.viewmodel.DiscoverEraFilter
import com.example.ui.viewmodel.DiscoverFormatFilter
import com.example.ui.viewmodel.DiscoverLanguageFilter
import com.example.ui.viewmodel.DiscoverViewModel
import kotlin.math.roundToInt

@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    zLibrarySettings: ZLibrarySettings,
    onOpenBook: (Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val inkColors = LocalInkwellColors.current
    var showFilters by remember { mutableStateOf(false) }
    var showAuthSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Editorial Library Masthead + Live Daily Quota Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (zLibrarySettings.isSignedIn) "Z-LIBRARY EAPI • OPEN LIBRARY" else "OPEN LIBRARY PREVIEW • Z-LIBRARY",
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColors.accentRibbon,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Discover",
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (zLibrarySettings.isSignedIn) {
                    Surface(
                        onClick = { showAuthSheet = true },
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier.testTag("discover_quota_pill")
                    ) {
                        Text(
                            text = "${zLibrarySettings.downloadsLeft}/${zLibrarySettings.downloadsLimit} LEFT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (zLibrarySettings.downloadsLeft <= 1) inkColors.accentRibbon else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.width(2.dp))
                    IconButton(
                        onClick = viewModel::refreshStorefront,
                        modifier = Modifier.testTag("discover_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh catalog & quota",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = { showAuthSheet = true },
                        modifier = Modifier.testTag("discover_account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = "Sign in to Z-Library",
                            modifier = Modifier.size(24.dp),
                            tint = inkColors.accentRibbon
                        )
                    }
                }
            }
        }

        // Persistent Bookstore Search Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                placeholder = { Text("Search title, author, ISBN…") },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.search() }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("discover_search_input")
            )
            IconButton(
                onClick = { showFilters = !showFilters },
                modifier = Modifier.testTag("discover_filter_toggle")
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = "Toggle search filters",
                    tint = if (showFilters || state.eraFilter != DiscoverEraFilter.ANY || state.languageFilter != DiscoverLanguageFilter.ANY) {
                        inkColors.accentRibbon
                    } else MaterialTheme.colorScheme.onSurface
                )
            }
            if (state.isSearchActive) {
                IconButton(
                    onClick = viewModel::toggleGridView,
                    modifier = Modifier.testTag("discover_layout_toggle")
                ) {
                    Icon(
                        imageVector = if (state.isGridView) Icons.Default.ViewAgenda else Icons.Default.GridView,
                        contentDescription = "Toggle list or cover grid"
                    )
                }
            }
        }

        // Format Pills + Active Search Back Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.isSearchActive) {
                FilterChip(
                    selected = false,
                    onClick = viewModel::returnToStorefront,
                    leadingIcon = {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Storefront") },
                    modifier = Modifier.testTag("discover_back_storefront")
                )
            }
            DiscoverFormatFilter.entries.forEach { fmt ->
                val selected = state.formatFilter == fmt
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.setFormatFilter(fmt) },
                    label = { Text(fmt.label, style = MaterialTheme.typography.labelLarge) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("discover_format_${fmt.name.lowercase()}")
                )
            }
        }

        // Expandable Era & Language Filters
        if (showFilters) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DiscoverEraFilter.entries.forEach { era ->
                        FilterChip(
                            selected = state.eraFilter == era,
                            onClick = { viewModel.setEraFilter(era) },
                            label = { Text(era.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DiscoverLanguageFilter.entries.forEach { lang ->
                        FilterChip(
                            selected = state.languageFilter == lang,
                            onClick = { viewModel.setLanguageFilter(lang) },
                            label = { Text(lang.label) }
                        )
                    }
                }
            }
        }

        // Toast Feedback Strip
        state.toastMessage?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .border(1.dp, inkColors.borderStrong, RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))
                    .clickable(onClick = viewModel::clearToast)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(
                    text = "OK",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = inkColors.accentRibbon
                )
            }
        }

        HorizontalDivider(color = inkColors.borderSubtle, modifier = Modifier.padding(top = 4.dp))

        if (state.isSearchActive) {
            DiscoverSearchResultsContent(
                state = state,
                zLibrarySettings = zLibrarySettings,
                onSelectBook = viewModel::openBookDetail,
                onDownload = { book -> viewModel.downloadAndAdd(book, onOpenBook) },
                onOpenDownloaded = { key -> viewModel.openDownloadedByKey(key, onOpenBook) },
                onLoadMore = viewModel::loadMoreResults,
                onRetry = { viewModel.search() },
                onRequestSignIn = { showAuthSheet = true }
            )
        } else {
            DiscoverStorefrontContent(
                state = state,
                zLibrarySettings = zLibrarySettings,
                onOpenAuthSheet = { showAuthSheet = true },
                onOpenSettings = onOpenSettings,
                onSelectBook = viewModel::openBookDetail,
                onDownload = { book -> viewModel.downloadAndAdd(book, onOpenBook) },
                onOpenDownloaded = { key -> viewModel.openDownloadedByKey(key, onOpenBook) },
                onSeeAllTrending = {
                    val label = if (zLibrarySettings.isSignedIn) "Trending on Z-Library" else "Classic Highlights"
                    viewModel.openSeeAllShelf(label, state.trendingBooks)
                },
                onSeeAllRecent = {
                    val label = if (zLibrarySettings.isSignedIn) "Recently Added" else "Curated Non-Fiction"
                    viewModel.openSeeAllShelf(label, state.recentBooks)
                },
                onSelectCollection = { col ->
                    viewModel.search(col.searchQuery, sectionLabel = col.title)
                },
                onSelectRecentQuery = { q -> viewModel.search(q) },
                onClearRecentQueries = viewModel::clearRecentSearches,
                onRefresh = viewModel::refreshStorefront
            )
        }
    }

    // Editorial Book Detail Sheet
    state.activeDetail?.let { detail ->
        val key = detail.book.sourceKey
        BookDetailSheet(
            detail = detail,
            isSignedIn = zLibrarySettings.isSignedIn,
            isDownloaded = state.downloadedSourceKeys.contains(key),
            downloadProgress = state.downloadProgressByKey[key],
            onDownload = { viewModel.downloadAndAdd(detail.book, onOpenBook) },
            onOpenInReader = {
                viewModel.closeBookDetail()
                viewModel.openDownloadedByKey(key, onOpenBook)
            },
            onSearchOnZLibrary = { title ->
                viewModel.closeBookDetail()
                viewModel.search(title)
            },
            onRequestSignIn = {
                viewModel.closeBookDetail()
                showAuthSheet = true
            },
            onDismiss = viewModel::closeBookDetail
        )
    }

    // Dual-mode Z-Library EAPI Sign-In Sheet
    if (showAuthSheet) {
        ZLibraryAuthSheet(
            currentSettings = zLibrarySettings,
            isBusy = state.authBusy,
            errorMessage = state.authError,
            onEmailSignIn = { domain, email, pass ->
                viewModel.signInWithEmail(domain, email, pass) {
                    showAuthSheet = false
                }
            },
            onManualTokenSignIn = { domain, uid, ukey ->
                viewModel.signInWithManualTokens(domain, uid, ukey) {
                    showAuthSheet = false
                }
            },
            onDismiss = {
                viewModel.clearAuthError()
                showAuthSheet = false
            }
        )
    }
}

@Composable
private fun DiscoverStorefrontContent(
    state: com.example.ui.viewmodel.DiscoverUiState,
    zLibrarySettings: ZLibrarySettings,
    onOpenAuthSheet: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectBook: (CatalogBook) -> Unit,
    onDownload: (CatalogBook) -> Unit,
    onOpenDownloaded: (String) -> Unit,
    onSeeAllTrending: () -> Unit,
    onSeeAllRecent: () -> Unit,
    onSelectCollection: (CuratedCollection) -> Unit,
    onSelectRecentQuery: (String) -> Unit,
    onClearRecentQueries: () -> Unit,
    onRefresh: () -> Unit
) {
    val inkColors = LocalInkwellColors.current

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Compact Connect Banner when in Open Library Preview Mode
        if (!zLibrarySettings.isSignedIn) {
            item(key = "connect_banner") {
                EInkCard(
                    strongBorder = true,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 14.dp)
                        .testTag("discover_connect_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "UNLOCK DIRECT EPUB & PDF DOWNLOADS",
                                style = MaterialTheme.typography.labelSmall,
                                color = inkColors.accentRibbon
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "Sign in with Z-Library email or session tokens directly on your Palma.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = onOpenAuthSheet,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("discover_signin_cta")
                        ) {
                            Text("Sign In")
                        }
                    }
                }
            }
        }

        if (state.isLoadingStorefront) {
            item(key = "loading_storefront") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = inkColors.accentRibbon)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (zLibrarySettings.isSignedIn) "Curating Z-Library shelves…"
                            else "Loading Open Library showcase…",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        } else if (state.storefrontError != null && state.trendingBooks.isEmpty()) {
            item(key = "storefront_error") {
                EInkCard(
                    strongBorder = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Z-Library Domain Notice",
                            style = MaterialTheme.typography.titleMedium,
                            color = inkColors.accentRibbon
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(text = state.storefrontError, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenSettings) { Text("Switch Domain") }
                            Button(onClick = onRefresh) { Text("Retry") }
                        }
                    }
                }
            }
        } else {
            // 1. Featured Edition Spotlight Hero
            state.featuredBook?.let { featured ->
                item(key = "featured_spotlight") {
                    FeaturedBookSpotlightCard(
                        book = featured,
                        enrichment = state.enrichments[featured.sourceKey],
                        isDownloaded = state.downloadedSourceKeys.contains(featured.sourceKey),
                        downloadProgress = state.downloadProgressByKey[featured.sourceKey],
                        onInspect = { onSelectBook(featured) },
                        onDownload = {
                            if (featured.isPreviewOnly) onOpenAuthSheet() else onDownload(featured)
                        },
                        onOpen = { onOpenDownloaded(featured.sourceKey) },
                        modifier = Modifier.padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (zLibrarySettings.isSignedIn) 14.dp else 0.dp
                        )
                    )
                }
            }

            // 2. Horizontal Shelf: Trending on Z-Library / Classic Highlights
            if (state.trendingBooks.isNotEmpty()) {
                item(key = "trending_shelf") {
                    BookCoverShelfSection(
                        eyebrow = if (zLibrarySettings.isSignedIn) "TRENDING ON Z-LIBRARY" else "OPEN LIBRARY SHOWCASE",
                        title = if (zLibrarySettings.isSignedIn) "Most Popular Editions" else "Essential Classics",
                        books = state.trendingBooks,
                        enrichments = state.enrichments,
                        onSeeAll = onSeeAllTrending,
                        onSelectBook = onSelectBook
                    )
                }
            }

            // 3. Horizontal Shelf: Recently Added / Curated Non-Fiction
            if (state.recentBooks.isNotEmpty()) {
                item(key = "recent_shelf") {
                    BookCoverShelfSection(
                        eyebrow = if (zLibrarySettings.isSignedIn) "FRESH ARRIVALS" else "CURATED READS",
                        title = if (zLibrarySettings.isSignedIn) "Recently Added" else "Design, Science & Ideas",
                        books = state.recentBooks,
                        enrichments = state.enrichments,
                        onSeeAll = onSeeAllRecent,
                        onSelectBook = onSelectBook
                    )
                }
            }
        }

        // 4. Recent Searches Strip
        if (zLibrarySettings.recentSearches.isNotEmpty()) {
            item(key = "recent_searches") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RECENT SEARCHES",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onClearRecentQueries) {
                            Text("CLEAR", style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        zLibrarySettings.recentSearches.forEach { recentQ ->
                            FilterChip(
                                selected = false,
                                onClick = { onSelectRecentQuery(recentQ) },
                                label = { Text(recentQ) }
                            )
                        }
                    }
                }
            }
        }

        // 5. Curated 2-Column Editorial Collections Grid
        item(key = "collections_grid") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column {
                    Text(
                        text = "CURATED SHELVES",
                        style = MaterialTheme.typography.labelSmall,
                        color = inkColors.accentRibbon
                    )
                    Text(
                        text = "Browse by Collection",
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                DefaultCuratedCollections.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { collection ->
                            EInkCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onSelectCollection(collection) }
                                    .testTag("collection_${collection.id}")
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .width(18.dp)
                                            .height(3.dp)
                                            .background(inkColors.accentRibbon)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = collection.title,
                                        fontFamily = NewsreaderFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = collection.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedBookSpotlightCard(
    book: CatalogBook,
    enrichment: OpenLibraryEnrichment?,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    onInspect: () -> Unit,
    onDownload: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inkColors = LocalInkwellColors.current
    val cover = enrichment?.coverLargeUrl ?: enrichment?.coverMediumUrl ?: book.coverUrl
    val snippet = enrichment?.description ?: book.description

    EInkCard(
        strongBorder = true,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .testTag("featured_spotlight_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FEATURED EDITION",
                    style = MaterialTheme.typography.labelSmall,
                    color = inkColors.accentRibbon
                )
                FormatBadge(
                    format = if (book.isPreviewOnly) "PREVIEW" else book.normalizedFormat,
                    accent = !book.isPreviewOnly
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                BookCoverThumbnail(
                    title = book.title,
                    author = book.author,
                    format = book.normalizedFormat,
                    coverModel = cover,
                    width = 86.dp,
                    height = 126.dp
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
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
                    Spacer(Modifier.height(6.dp))
                    val meta = listOfNotNull(book.year, book.filesizeString, book.pages?.let { "$it pp" })
                        .joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!snippet.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = snippet,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            if (downloadProgress != null) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp),
                    color = inkColors.accentRibbon,
                    trackColor = inkColors.borderSubtle
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onInspect,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, inkColors.borderStrong),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Details")
                    }
                    Button(
                        onClick = if (isDownloaded) onOpen else onDownload,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1.25f)
                            .height(48.dp)
                    ) {
                        Text(
                            when {
                                isDownloaded -> "Open Reader"
                                book.isPreviewOnly -> "Sign In to Get"
                                else -> "Download ${book.normalizedFormat.uppercase()}"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookCoverShelfSection(
    eyebrow: String,
    title: String,
    books: List<CatalogBook>,
    enrichments: Map<String, OpenLibraryEnrichment>,
    onSeeAll: () -> Unit,
    onSelectBook: (CatalogBook) -> Unit
) {
    val inkColors = LocalInkwellColors.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = eyebrow, style = MaterialTheme.typography.labelSmall, color = inkColors.accentRibbon)
                Text(text = title, style = MaterialTheme.typography.titleLarge)
            }
            TextButton(onClick = onSeeAll) {
                Text("See all →", style = MaterialTheme.typography.labelLarge, color = inkColors.accentRibbon)
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(books, key = { it.sourceKey }) { book ->
                val enriched = enrichments[book.sourceKey]
                val cover = enriched?.coverMediumUrl ?: book.coverUrl
                Column(
                    modifier = Modifier
                        .width(104.dp)
                        .clickable { onSelectBook(book) }
                        .testTag("shelf_book_${book.id}")
                ) {
                    BookCoverThumbnail(
                        title = book.title,
                        author = book.author,
                        format = book.normalizedFormat,
                        coverModel = cover,
                        width = 104.dp,
                        height = 152.dp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = book.author,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverSearchResultsContent(
    state: com.example.ui.viewmodel.DiscoverUiState,
    zLibrarySettings: ZLibrarySettings,
    onSelectBook: (CatalogBook) -> Unit,
    onDownload: (CatalogBook) -> Unit,
    onOpenDownloaded: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onRequestSignIn: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val results = state.visibleSearchResults

    when {
        state.isSearching -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = inkColors.accentRibbon)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (zLibrarySettings.isSignedIn) "Searching Z-Library EAPI…" else "Searching Open Library…",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        state.errorMessage != null && results.isEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                EInkCard(strongBorder = true, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Search Notice", style = MaterialTheme.typography.titleMedium, color = inkColors.accentRibbon)
                        Spacer(Modifier.height(6.dp))
                        Text(state.errorMessage, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!zLibrarySettings.isSignedIn) {
                                Button(onClick = onRequestSignIn) { Text("Sign In") }
                            }
                            OutlinedButton(onClick = onRetry) { Text("Retry") }
                        }
                    }
                }
            }
        }
        else -> {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "results_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.activeSectionTitle ?: "RESULTS FOR “${state.query}”",
                            style = MaterialTheme.typography.labelMedium,
                            color = inkColors.accentRibbon,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${results.size} editions",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (state.isGridView) {
                    val rows = results.chunked(2)
                    items(rows) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { book ->
                                val enriched = state.enrichments[book.sourceKey]
                                val cover = enriched?.coverMediumUrl ?: book.coverUrl
                                EInkCard(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSelectBook(book) }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                            BookCoverThumbnail(
                                                title = book.title,
                                                author = book.author,
                                                format = book.normalizedFormat,
                                                coverModel = cover,
                                                width = 112.dp,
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
                                            style = MaterialTheme.typography.labelSmall,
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
                                            FormatBadge(
                                                format = if (book.isPreviewOnly) "PREVIEW" else book.normalizedFormat,
                                                accent = !book.isPreviewOnly && book.normalizedFormat == "epub"
                                            )
                                            book.filesizeString?.let {
                                                Text(it, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    items(results, key = { it.sourceKey }) { book ->
                        val enriched = state.enrichments[book.sourceKey]
                        DiscoverResultRowCard(
                            book = book,
                            enrichment = enriched,
                            downloadProgress = state.downloadProgressByKey[book.sourceKey],
                            isDownloaded = state.downloadedSourceKeys.contains(book.sourceKey),
                            onClick = { onSelectBook(book) },
                            onDownload = {
                                if (book.isPreviewOnly) onRequestSignIn() else onDownload(book)
                            },
                            onOpen = { onOpenDownloaded(book.sourceKey) }
                        )
                    }
                }

                if (state.hasMoreResults) {
                    item(key = "load_more") {
                        OutlinedButton(
                            onClick = onLoadMore,
                            enabled = !state.isLoadingMore,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.5.dp, inkColors.borderStrong),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("discover_load_more_button")
                        ) {
                            if (state.isLoadingMore) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Load More Editions (Page ${state.currentPage + 1})")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverResultRowCard(
    book: CatalogBook,
    enrichment: OpenLibraryEnrichment?,
    downloadProgress: Float?,
    isDownloaded: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onOpen: () -> Unit
) {
    val inkColors = LocalInkwellColors.current
    val cover = enrichment?.coverMediumUrl ?: book.coverUrl

    EInkCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("discover_result_${book.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                BookCoverThumbnail(
                    title = book.title,
                    author = book.author,
                    format = book.normalizedFormat,
                    coverModel = cover,
                    width = 64.dp,
                    height = 94.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.title,
                        fontFamily = NewsreaderFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleMedium,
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FormatBadge(
                            format = if (book.isPreviewOnly) "PREVIEW" else book.normalizedFormat,
                            accent = !book.isPreviewOnly && book.normalizedFormat == "epub"
                        )
                        book.filesizeString?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                        (book.year ?: enrichment?.firstPublishYear)?.let { yr ->
                            Text("• $yr", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val subMeta = listOfNotNull(
                        book.publisher?.takeIf { it.isNotBlank() },
                        book.pages?.let { "$it pp" },
                        enrichment?.subjects?.firstOrNull()
                    )
                    if (subMeta.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = subMeta.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (downloadProgress != null) {
                val pct = (downloadProgress * 100).roundToInt()
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = inkColors.accentRibbon,
                    trackColor = inkColors.borderSubtle
                )
                Spacer(Modifier.height(4.dp))
                Text("Downloading… $pct%", style = MaterialTheme.typography.labelSmall)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (enrichment != null) "Z-Library + Open Library" else "Tap for details",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isDownloaded) {
                        OutlinedButton(
                            onClick = onOpen,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.5.dp, inkColors.borderStrong),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Read")
                        }
                    } else {
                        Button(
                            onClick = onDownload,
                            shape = MaterialTheme.shapes.small,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (book.isPreviewOnly) "Sign In" else "Download")
                        }
                    }
                }
            }
        }
    }
}
