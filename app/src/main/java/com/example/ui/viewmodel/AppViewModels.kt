package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.LibraryRepository
import com.example.data.local.AppPreferences
import com.example.data.local.BookEntity
import com.example.data.local.GoalPreferences
import com.example.data.local.PalmaButtonSettings
import com.example.data.local.PreferencesRepository
import com.example.data.local.ReaderDisplaySettings
import com.example.data.local.ZLibrarySettings
import com.example.data.remote.ApiResult
import com.example.data.remote.CatalogBook
import com.example.data.remote.OpenLibraryEnrichment
import com.example.data.remote.OpenLibraryRepository
import com.example.data.remote.ZLibraryRepository
import com.example.di.AppContainer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LibraryFilter(val label: String) {
    ALL("All"),
    READING("Reading"),
    EPUB("EPUB"),
    PDF("PDF"),
    FAVORITES("Saved")
}

data class LibraryUiState(
    val books: List<BookEntity> = emptyList(),
    val continueReadingBook: BookEntity? = null,
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val searchQuery: String = "",
    val isGridView: Boolean = false,
    val isImporting: Boolean = false,
    val statusMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val libraryRepository: LibraryRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val filterFlow = MutableStateFlow(LibraryFilter.ALL)
    private val searchFlow = MutableStateFlow("")
    private val importingFlow = MutableStateFlow(false)
    private val messageFlow = MutableStateFlow<String?>(null)

    private val activeProfileBooks = preferencesRepository.activeProfileIdFlow
        .distinctUntilChanged()
        .flatMapLatest { profileId ->
            libraryRepository.observeBooksForProfile(profileId)
        }

    private val gridViewFlow = preferencesRepository.preferencesFlow
        .map { it.libraryGridView }
        .distinctUntilChanged()

    init {
        viewModelScope.launch {
            var previousProfileId: Long? = null
            preferencesRepository.activeProfileIdFlow.distinctUntilChanged().collect { pid ->
                if (previousProfileId != null && previousProfileId != pid) {
                    filterFlow.value = LibraryFilter.ALL
                    searchFlow.value = ""
                    messageFlow.value = null
                }
                previousProfileId = pid
            }
        }
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        activeProfileBooks,
        filterFlow,
        searchFlow,
        gridViewFlow,
        combine(importingFlow, messageFlow) { imp, msg -> imp to msg }
    ) { allBooks, filter, query, isGrid, (importing, msg) ->
        val continueBook = allBooks.firstOrNull { it.lastReadAt > 0L } ?: allBooks.firstOrNull()
        val filtered = allBooks.filter { book ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.READING -> book.progressPercent > 0f && book.progressPercent < 0.99f
                LibraryFilter.EPUB -> book.format.equals("epub", true) || book.format.equals("txt", true)
                LibraryFilter.PDF -> book.format.equals("pdf", true)
                LibraryFilter.FAVORITES -> book.isFavorite
            }
            val matchesSearch = query.isBlank() ||
                book.title.contains(query, ignoreCase = true) ||
                book.author.contains(query, ignoreCase = true)
            matchesFilter && matchesSearch
        }
        LibraryUiState(
            books = filtered,
            continueReadingBook = continueBook,
            selectedFilter = filter,
            searchQuery = query,
            isGridView = isGrid,
            isImporting = importing,
            statusMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryUiState())

    fun setFilter(filter: LibraryFilter) {
        filterFlow.value = filter
    }

    fun setSearchQuery(query: String) {
        searchFlow.value = query
    }

    fun toggleGridView() {
        viewModelScope.launch {
            val current = preferencesRepository.preferencesFlow.first().libraryGridView
            preferencesRepository.setLibraryGridView(!current)
        }
    }

    fun clearMessage() {
        messageFlow.value = null
    }

    fun importDocument(uri: Uri, onImported: (Long) -> Unit = {}) {
        viewModelScope.launch {
            importingFlow.value = true
            val profileId = preferencesRepository.activeProfileIdFlow.first()
            val result = libraryRepository.importLocalDocument(profileId, uri)
            importingFlow.value = false
            result.fold(
                onSuccess = { book ->
                    messageFlow.value = "Added \"${book.title}\" to library"
                    onImported(book.id)
                },
                onFailure = { err ->
                    messageFlow.value = "Import failed: ${err.localizedMessage ?: "Unsupported file"}"
                }
            )
        }
    }

    fun installPalmaGuide(onReady: (Long) -> Unit) {
        viewModelScope.launch {
            importingFlow.value = true
            val profileId = preferencesRepository.activeProfileIdFlow.first()
            val book = libraryRepository.installPalmaCalibrationGuide(profileId)
            importingFlow.value = false
            messageFlow.value = "Loaded Palma 2 Pro Guide & Meditations Specimen"
            onReady(book.id)
        }
    }

    fun toggleFavorite(book: BookEntity) {
        viewModelScope.launch {
            libraryRepository.toggleFavorite(book)
        }
    }

    fun deleteBook(book: BookEntity) {
        viewModelScope.launch {
            libraryRepository.deleteBook(book)
            messageFlow.value = "Removed \"${book.title}\""
        }
    }
}

enum class DiscoverFormatFilter(val label: String, val apiValue: String?) {
    ALL("All", null),
    EPUB("EPUB", "epub"),
    PDF("PDF", "pdf")
}

enum class DiscoverEraFilter(val label: String, val yearFrom: Int?, val yearTo: Int?) {
    ANY("Any Year", null, null),
    RECENT("2020+", 2020, null),
    MODERN("2000–2019", 2000, 2019),
    CLASSIC("Classic", null, 1999)
}

enum class DiscoverLanguageFilter(val label: String, val apiValue: String?) {
    ANY("All Languages", null),
    ENGLISH("English", "english"),
    SPANISH("Spanish", "spanish"),
    FRENCH("French", "french"),
    GERMAN("German", "german")
}

data class CuratedCollection(
    val id: String,
    val title: String,
    val subtitle: String,
    val searchQuery: String
)

val DefaultCuratedCollections = listOf(
    CuratedCollection("philosophy", "Philosophy & Stoicism", "Meditations, essays, ethics", "philosophy stoicism"),
    CuratedCollection("science", "Science & Systems", "CS, physics, mathematics", "computer science systems"),
    CuratedCollection("classics", "Classic Literature", "Timeless novels & poetry", "classic literature novel"),
    CuratedCollection("history", "History & Biography", "Civilizations & memoirs", "world history biography"),
    CuratedCollection("design", "Design & Typography", "Craft, architecture, print", "typography graphic design"),
    CuratedCollection("scifi", "Speculative Fiction", "Sci-fi, fantasy, futures", "science fiction novel")
)

data class BookDetailModalState(
    val book: CatalogBook,
    val enrichment: OpenLibraryEnrichment? = null,
    val isLoadingDetails: Boolean = false
)

data class DiscoverUiState(
    val query: String = "",
    val activeSectionTitle: String? = null,
    val isSearchActive: Boolean = false,
    val isGridView: Boolean = false,
    val formatFilter: DiscoverFormatFilter = DiscoverFormatFilter.ALL,
    val eraFilter: DiscoverEraFilter = DiscoverEraFilter.ANY,
    val languageFilter: DiscoverLanguageFilter = DiscoverLanguageFilter.ANY,
    // Storefront shelves
    val isLoadingStorefront: Boolean = false,
    val storefrontError: String? = null,
    val featuredBook: CatalogBook? = null,
    val trendingBooks: List<CatalogBook> = emptyList(),
    val recentBooks: List<CatalogBook> = emptyList(),
    // Search & pagination
    val isSearching: Boolean = false,
    val isLoadingMore: Boolean = false,
    val searchResults: List<CatalogBook> = emptyList(),
    val currentPage: Int = 1,
    val hasMoreResults: Boolean = false,
    val errorMessage: String? = null,
    // Hybrid Open Library enrichment map keyed by book.sourceKey
    val enrichments: Map<String, OpenLibraryEnrichment> = emptyMap(),
    // Downloads & Library deduplication
    val downloadProgressByKey: Map<String, Float> = emptyMap(),
    val downloadedSourceKeys: Set<String> = emptySet(),
    // Detail modal & Auth modal
    val activeDetail: BookDetailModalState? = null,
    val authBusy: Boolean = false,
    val authError: String? = null,
    val toastMessage: String? = null
) {
    val visibleSearchResults: List<CatalogBook>
        get() = searchResults.filter { item ->
            when (formatFilter) {
                DiscoverFormatFilter.ALL -> true
                DiscoverFormatFilter.EPUB -> item.normalizedFormat == "epub"
                DiscoverFormatFilter.PDF -> item.normalizedFormat == "pdf"
            }
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverViewModel(
    private val zLibRepo: ZLibraryRepository,
    private val openLibRepo: OpenLibraryRepository,
    private val libraryRepo: LibraryRepository,
    private val prefsRepo: PreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DiscoverUiState())
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    private var storefrontLoadedForSignedInState: Boolean? = null

    init {
        viewModelScope.launch {
            prefsRepo.activeProfileIdFlow
                .distinctUntilChanged()
                .flatMapLatest { profileId ->
                    libraryRepo.observeDownloadedMd5s(profileId)
                }
                .collect { keys ->
                    _uiState.update { it.copy(downloadedSourceKeys = keys.toSet()) }
                }
        }
        viewModelScope.launch {
            var lastProfileId: Long? = null
            prefsRepo.activeProfileIdFlow.distinctUntilChanged().collect { pid ->
                if (lastProfileId != null && lastProfileId != pid) {
                    _uiState.update {
                        it.copy(
                            query = "",
                            activeSectionTitle = null,
                            isSearchActive = false,
                            isGridView = false,
                            formatFilter = DiscoverFormatFilter.ALL,
                            eraFilter = DiscoverEraFilter.ANY,
                            languageFilter = DiscoverLanguageFilter.ANY,
                            searchResults = emptyList(),
                            currentPage = 1,
                            hasMoreResults = false,
                            errorMessage = null,
                            activeDetail = null,
                            toastMessage = null
                        )
                    }
                }
                lastProfileId = pid
            }
        }
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                val signedIn = prefs.zlibrary.isSignedIn
                if (storefrontLoadedForSignedInState != signedIn) {
                    storefrontLoadedForSignedInState = signedIn
                    loadStorefront(prefs.zlibrary)
                }
            }
        }
    }

    fun updateQuery(q: String) {
        _uiState.update { it.copy(query = q) }
    }

    fun toggleGridView() {
        _uiState.update { it.copy(isGridView = !it.isGridView) }
    }

    fun setFormatFilter(filter: DiscoverFormatFilter) {
        _uiState.update { it.copy(formatFilter = filter) }
        if (_uiState.value.isSearchActive && _uiState.value.query.isNotBlank()) {
            search(_uiState.value.query)
        }
    }

    fun setEraFilter(filter: DiscoverEraFilter) {
        _uiState.update { it.copy(eraFilter = filter) }
        if (_uiState.value.isSearchActive && _uiState.value.query.isNotBlank()) {
            search(_uiState.value.query)
        }
    }

    fun setLanguageFilter(filter: DiscoverLanguageFilter) {
        _uiState.update { it.copy(languageFilter = filter) }
        if (_uiState.value.isSearchActive && _uiState.value.query.isNotBlank()) {
            search(_uiState.value.query)
        }
    }

    fun returnToStorefront() {
        _uiState.update {
            it.copy(
                isSearchActive = false,
                activeSectionTitle = null,
                errorMessage = null
            )
        }
    }

    fun openSeeAllShelf(title: String, books: List<CatalogBook>) {
        _uiState.update {
            it.copy(
                isSearchActive = true,
                activeSectionTitle = title,
                searchResults = books,
                hasMoreResults = false,
                errorMessage = null
            )
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun refreshStorefront() {
        viewModelScope.launch {
            val zSettings = prefsRepo.preferencesFlow.first().zlibrary
            loadStorefront(zSettings)
        }
    }

    private fun loadStorefront(zSettings: ZLibrarySettings) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingStorefront = true, storefrontError = null) }
            if (zSettings.isSignedIn) {
                val profileJob = async { zLibRepo.fetchProfile(zSettings) }
                val popularJob = async { zLibRepo.getMostPopular(zSettings) }
                val recentJob = async { zLibRepo.getRecentlyAdded(zSettings) }

                val profileRes = profileJob.await()
                if (profileRes is ApiResult.Success) {
                    val p = profileRes.data
                    prefsRepo.updateZLibrary {
                        it.copy(
                            accountName = p.name,
                            accountEmail = p.email,
                            downloadsToday = p.downloadsToday,
                            downloadsLimit = p.downloadsLimit
                        )
                    }
                }

                val popRes = popularJob.await()
                val recRes = recentJob.await()
                val popular = (popRes as? ApiResult.Success)?.data.orEmpty()
                val recent = (recRes as? ApiResult.Success)?.data.orEmpty()
                val err = if (popular.isEmpty() && recent.isEmpty()) {
                    (popRes as? ApiResult.Error)?.message ?: (recRes as? ApiResult.Error)?.message
                } else null

                val featured = popular.firstOrNull() ?: recent.firstOrNull()
                _uiState.update {
                    it.copy(
                        isLoadingStorefront = false,
                        storefrontError = err,
                        featuredBook = featured,
                        trendingBooks = popular,
                        recentBooks = recent
                    )
                }

                if (zSettings.openLibraryEnrichmentEnabled) {
                    featured?.let { hydrateBookInBackground(it, fetchDescription = true) }
                    hydrateMissingCovers((popular.take(6) + recent.take(6)).distinctBy { it.sourceKey })
                }
            } else {
                // Free keyless Open Library preview storefront so Discover looks rich before sign-in
                val classicsJob = async { openLibRepo.fetchPreviewShelf("meditations philosophy classics", 10) }
                val modernJob = async { openLibRepo.fetchPreviewShelf("design architecture systems science", 10) }
                val classics = classicsJob.await()
                val modern = modernJob.await()
                val featured = classics.firstOrNull() ?: modern.firstOrNull()

                val seedEnrichments = mutableMapOf<String, OpenLibraryEnrichment>()
                (classics + modern).forEach { b ->
                    openLibRepo.getCachedEnrichment(b)?.let { seedEnrichments[b.sourceKey] = it }
                }

                _uiState.update {
                    it.copy(
                        isLoadingStorefront = false,
                        storefrontError = null,
                        featuredBook = featured,
                        trendingBooks = classics,
                        recentBooks = modern,
                        enrichments = it.enrichments + seedEnrichments
                    )
                }
                featured?.let { hydrateBookInBackground(it, fetchDescription = true) }
            }
        }
    }

    fun search(explicitQuery: String? = null, sectionLabel: String? = null) {
        val targetQuery = (explicitQuery ?: _uiState.value.query).trim()
        if (targetQuery.isEmpty()) return

        viewModelScope.launch {
            val zSettings = prefsRepo.preferencesFlow.first().zlibrary
            prefsRepo.recordRecentSearch(targetQuery)

            _uiState.update {
                it.copy(
                    query = targetQuery,
                    activeSectionTitle = sectionLabel,
                    isSearchActive = true,
                    isSearching = true,
                    currentPage = 1,
                    errorMessage = null
                )
            }

            if (zSettings.isSignedIn) {
                val st = _uiState.value
                when (
                    val res = zLibRepo.searchBooks(
                        query = targetQuery,
                        settings = zSettings,
                        extensionFilter = st.formatFilter.apiValue,
                        languageFilter = st.languageFilter.apiValue,
                        yearFrom = st.eraFilter.yearFrom,
                        yearTo = st.eraFilter.yearTo,
                        page = 1
                    )
                ) {
                    is ApiResult.Success -> {
                        val books = res.data.books
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                searchResults = books,
                                currentPage = res.data.currentPage,
                                hasMoreResults = res.data.hasMore,
                                errorMessage = if (books.isEmpty()) {
                                    "No Z-Library editions matched \"$targetQuery\". Try widening your filters."
                                } else null
                            )
                        }
                        if (zSettings.openLibraryEnrichmentEnabled) {
                            hydrateMissingCovers(books.take(10))
                        }
                    }
                    is ApiResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                searchResults = emptyList(),
                                hasMoreResults = false,
                                errorMessage = res.message
                            )
                        }
                    }
                }
            } else {
                // Keyless Open Library search preview when not signed into Z-Library
                val previewHits = openLibRepo.fetchPreviewShelf(targetQuery, 18)
                val seedEnrichments = mutableMapOf<String, OpenLibraryEnrichment>()
                previewHits.forEach { b ->
                    openLibRepo.getCachedEnrichment(b)?.let { seedEnrichments[b.sourceKey] = it }
                }
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchResults = previewHits,
                        hasMoreResults = false,
                        enrichments = it.enrichments + seedEnrichments,
                        errorMessage = if (previewHits.isEmpty()) {
                            "No Open Library preview matches for \"$targetQuery\"."
                        } else null
                    )
                }
            }
        }
    }

    fun loadMoreResults() {
        val st = _uiState.value
        if (!st.hasMoreResults || st.isLoadingMore || st.query.isBlank()) return

        viewModelScope.launch {
            val zSettings = prefsRepo.preferencesFlow.first().zlibrary
            if (!zSettings.isSignedIn) return@launch

            val nextPage = st.currentPage + 1
            _uiState.update { it.copy(isLoadingMore = true) }

            when (
                val res = zLibRepo.searchBooks(
                    query = st.query,
                    settings = zSettings,
                    extensionFilter = st.formatFilter.apiValue,
                    languageFilter = st.languageFilter.apiValue,
                    yearFrom = st.eraFilter.yearFrom,
                    yearTo = st.eraFilter.yearTo,
                    page = nextPage
                )
            ) {
                is ApiResult.Success -> {
                    val combined = (st.searchResults + res.data.books).distinctBy { it.sourceKey }
                    _uiState.update {
                        it.copy(
                            isLoadingMore = false,
                            searchResults = combined,
                            currentPage = res.data.currentPage,
                            hasMoreResults = res.data.hasMore
                        )
                    }
                    if (zSettings.openLibraryEnrichmentEnabled) {
                        hydrateMissingCovers(res.data.books.take(8))
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isLoadingMore = false, toastMessage = res.message)
                    }
                }
            }
        }
    }

    fun openBookDetail(book: CatalogBook) {
        val existingEnrichment = _uiState.value.enrichments[book.sourceKey]
            ?: openLibRepo.getCachedEnrichment(book)
        _uiState.update {
            it.copy(
                activeDetail = BookDetailModalState(
                    book = book,
                    enrichment = existingEnrichment,
                    isLoadingDetails = true
                )
            )
        }

        viewModelScope.launch {
            val zSettings = prefsRepo.preferencesFlow.first().zlibrary
            val zDetailJob = async {
                if (!book.isPreviewOnly && zSettings.isSignedIn && book.hash.isNotBlank()) {
                    (zLibRepo.getBookDetails(book.id, book.hash, zSettings) as? ApiResult.Success)?.data
                } else null
            }
            val olJob = async {
                if (zSettings.openLibraryEnrichmentEnabled || book.isPreviewOnly) {
                    openLibRepo.enrichBook(book, fetchWorkDescription = true)
                } else null
            }

            val detailedBook = zDetailJob.await() ?: book
            val enrichment = olJob.await() ?: existingEnrichment

            _uiState.update { state ->
                val updatedMap = if (enrichment != null) {
                    state.enrichments + (book.sourceKey to enrichment)
                } else state.enrichments

                val currentModal = state.activeDetail
                val updatedModal = if (currentModal?.book?.sourceKey == book.sourceKey) {
                    BookDetailModalState(
                        book = detailedBook,
                        enrichment = enrichment,
                        isLoadingDetails = false
                    )
                } else currentModal

                state.copy(
                    enrichments = updatedMap,
                    activeDetail = updatedModal
                )
            }
        }
    }

    fun closeBookDetail() {
        _uiState.update { it.copy(activeDetail = null) }
    }

    private fun hydrateBookInBackground(book: CatalogBook, fetchDescription: Boolean) {
        viewModelScope.launch {
            val enriched = openLibRepo.enrichBook(book, fetchWorkDescription = fetchDescription) ?: return@launch
            _uiState.update { it.copy(enrichments = it.enrichments + (book.sourceKey to enriched)) }
        }
    }

    private fun hydrateMissingCovers(books: List<CatalogBook>) {
        viewModelScope.launch {
            val candidates = books
                .filter { it.coverUrl.isNullOrBlank() && !_uiState.value.enrichments.containsKey(it.sourceKey) }
                .take(8)
            for (b in candidates) {
                val enriched = openLibRepo.enrichBook(b, fetchWorkDescription = false)
                if (enriched != null) {
                    _uiState.update { it.copy(enrichments = it.enrichments + (b.sourceKey to enriched)) }
                }
            }
        }
    }

    fun downloadAndAdd(book: CatalogBook, onOpenBook: (Long) -> Unit = {}) {
        val key = book.sourceKey
        if (_uiState.value.downloadProgressByKey.containsKey(key)) return

        viewModelScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            val profileId = prefs.activeProfileId
            val existing = libraryRepo.getBookByMd5(profileId, key)
            if (existing != null) {
                onOpenBook(existing.id)
                return@launch
            }

            val zSettings = prefs.zlibrary
            if (!zSettings.isSignedIn || book.isPreviewOnly) {
                _uiState.update {
                    it.copy(toastMessage = "Sign in to Z-Library to download EPUB & PDF editions.")
                }
                return@launch
            }

            _uiState.update {
                it.copy(downloadProgressByKey = it.downloadProgressByKey + (key to 0.05f))
            }

            val preferredCover = _uiState.value.enrichments[key]?.coverLargeUrl
                ?: _uiState.value.enrichments[key]?.coverMediumUrl
                ?: book.coverUrl

            val result = zLibRepo.downloadBook(book, preferredCover, zSettings, profileId) { progress ->
                _uiState.update {
                    it.copy(downloadProgressByKey = it.downloadProgressByKey + (key to progress))
                }
            }

            when (result) {
                is ApiResult.Success -> {
                    val saved = libraryRepo.saveDownloadedZLibraryBook(profileId, book, result.data)
                    _uiState.update {
                        it.copy(
                            downloadProgressByKey = it.downloadProgressByKey - key,
                            toastMessage = "Saved \"${saved.title}\" (${saved.format.uppercase()}) to Library"
                        )
                    }
                    // Refresh live quota counter from /eapi/user/profile (shared EAPI account)
                    val profile = zLibRepo.fetchProfile(zSettings)
                    if (profile is ApiResult.Success) {
                        prefsRepo.updateZLibrary {
                            it.copy(
                                downloadsToday = profile.data.downloadsToday,
                                downloadsLimit = profile.data.downloadsLimit
                            )
                        }
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            downloadProgressByKey = it.downloadProgressByKey - key,
                            toastMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun openDownloadedByKey(sourceKey: String, onOpenBook: (Long) -> Unit) {
        viewModelScope.launch {
            val profileId = prefsRepo.activeProfileIdFlow.first()
            libraryRepo.getBookByMd5(profileId, sourceKey)?.let { onOpenBook(it.id) }
        }
    }

    fun signInWithEmail(domain: String, email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(authBusy = true, authError = null) }
            when (val res = zLibRepo.loginWithEmail(domain, email, password)) {
                is ApiResult.Success -> {
                    val p = res.data
                    val cleanDomain = zLibRepo.normalizeDomain(domain) ?: domain.trim()
                    prefsRepo.updateZLibrary {
                        it.copy(
                            domainUrl = cleanDomain,
                            remixUserId = p.userId,
                            remixUserKey = p.userKey,
                            accountName = p.name,
                            accountEmail = p.email,
                            downloadsToday = p.downloadsToday,
                            downloadsLimit = p.downloadsLimit
                        )
                    }
                    _uiState.update {
                        it.copy(
                            authBusy = false,
                            authError = null,
                            toastMessage = "Signed in as ${p.name} (${p.downloadsLeft}/${p.downloadsLimit} downloads left)"
                        )
                    }
                    onSuccess()
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(authBusy = false, authError = res.message) }
                }
            }
        }
    }

    fun signInWithManualTokens(domain: String, userId: String, userKey: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val cleanDomain = zLibRepo.normalizeDomain(domain)
            if (cleanDomain == null) {
                _uiState.update { it.copy(authError = "Enter a valid Z-Library domain URL.") }
                return@launch
            }
            if (userId.isBlank() || userKey.isBlank()) {
                _uiState.update { it.copy(authError = "Enter both remix_userid and remix_userkey.") }
                return@launch
            }
            _uiState.update { it.copy(authBusy = true, authError = null) }
            val candidate = ZLibrarySettings(
                domainUrl = cleanDomain,
                remixUserId = userId.trim(),
                remixUserKey = userKey.trim()
            )
            when (val res = zLibRepo.fetchProfile(candidate)) {
                is ApiResult.Success -> {
                    val p = res.data
                    prefsRepo.updateZLibrary {
                        it.copy(
                            domainUrl = cleanDomain,
                            remixUserId = p.userId,
                            remixUserKey = p.userKey,
                            accountName = p.name,
                            accountEmail = p.email,
                            downloadsToday = p.downloadsToday,
                            downloadsLimit = p.downloadsLimit
                        )
                    }
                    _uiState.update {
                        it.copy(
                            authBusy = false,
                            authError = null,
                            toastMessage = "Connected (${p.downloadsLeft}/${p.downloadsLimit} downloads left today)"
                        )
                    }
                    onSuccess()
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(authBusy = false, authError = res.message) }
                }
            }
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { prefsRepo.clearRecentSearches() }
    }
}

class SettingsViewModel(
    private val prefsRepo: PreferencesRepository,
    private val zLibRepo: ZLibraryRepository
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    private val _accountStatus = MutableStateFlow<String?>(null)
    val accountStatus: StateFlow<String?> = _accountStatus.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    fun updateDisplay(transform: (ReaderDisplaySettings) -> ReaderDisplaySettings) {
        viewModelScope.launch { prefsRepo.updateDisplay(transform) }
    }

    fun updateButtons(transform: (PalmaButtonSettings) -> PalmaButtonSettings) {
        viewModelScope.launch { prefsRepo.updateButtons(transform) }
    }

    fun updateZLibrary(transform: (ZLibrarySettings) -> ZLibrarySettings) {
        viewModelScope.launch { prefsRepo.updateZLibrary(transform) }
    }

    fun updateGoals(transform: (GoalPreferences) -> GoalPreferences) {
        viewModelScope.launch { prefsRepo.updateGoals(transform) }
    }

    fun signInWithEmail(domain: String, email: String, password: String) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _accountStatus.value = null
            when (val res = zLibRepo.loginWithEmail(domain, email, password)) {
                is ApiResult.Success -> {
                    val p = res.data
                    val cleanDomain = zLibRepo.normalizeDomain(domain) ?: domain.trim()
                    prefsRepo.updateZLibrary {
                        it.copy(
                            domainUrl = cleanDomain,
                            remixUserId = p.userId,
                            remixUserKey = p.userKey,
                            accountName = p.name,
                            accountEmail = p.email,
                            downloadsToday = p.downloadsToday,
                            downloadsLimit = p.downloadsLimit
                        )
                    }
                    _accountStatus.value = "Signed in as ${p.name} • ${p.downloadsLeft}/${p.downloadsLimit} daily downloads left"
                }
                is ApiResult.Error -> _accountStatus.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun verifyAndSaveTokens(domain: String, userId: String, userKey: String) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            _accountStatus.value = null
            val cleanDomain = zLibRepo.normalizeDomain(domain)
            if (cleanDomain == null) {
                _accountStatus.value = "Enter a valid Z-Library domain URL."
                _isAuthBusy.value = false
                return@launch
            }
            val candidate = ZLibrarySettings(
                domainUrl = cleanDomain,
                remixUserId = userId.trim(),
                remixUserKey = userKey.trim()
            )
            when (val res = zLibRepo.fetchProfile(candidate)) {
                is ApiResult.Success -> {
                    val p = res.data
                    prefsRepo.updateZLibrary {
                        it.copy(
                            domainUrl = cleanDomain,
                            remixUserId = p.userId,
                            remixUserKey = p.userKey,
                            accountName = p.name,
                            accountEmail = p.email,
                            downloadsToday = p.downloadsToday,
                            downloadsLimit = p.downloadsLimit
                        )
                    }
                    _accountStatus.value = "Verified • ${p.downloadsLeft}/${p.downloadsLimit} daily downloads remaining"
                }
                is ApiResult.Error -> _accountStatus.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun refreshProfileQuota() {
        viewModelScope.launch {
            _isAuthBusy.value = true
            val current = prefsRepo.preferencesFlow.first().zlibrary
            when (val res = zLibRepo.fetchProfile(current)) {
                is ApiResult.Success -> {
                    val p = res.data
                    prefsRepo.updateZLibrary {
                        it.copy(
                            accountName = p.name,
                            accountEmail = p.email,
                            downloadsToday = p.downloadsToday,
                            downloadsLimit = p.downloadsLimit
                        )
                    }
                    _accountStatus.value = "Quota synced: ${p.downloadsLeft} of ${p.downloadsLimit} downloads left today"
                }
                is ApiResult.Error -> _accountStatus.value = res.message
            }
            _isAuthBusy.value = false
        }
    }

    fun signOut() {
        viewModelScope.launch {
            prefsRepo.signOutZLibrary()
            _accountStatus.value = "Signed out of Z-Library"
        }
    }
}

class InkwellViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(ProfileViewModel::class.java) ->
                ProfileViewModel(container.profileRepository) as T
            modelClass.isAssignableFrom(UpdateViewModel::class.java) ->
                UpdateViewModel(
                    container.gitHubUpdateRepository,
                    container.preferencesRepository
                ) as T
            modelClass.isAssignableFrom(LibraryViewModel::class.java) ->
                LibraryViewModel(
                    container.libraryRepository,
                    container.preferencesRepository
                ) as T
            modelClass.isAssignableFrom(DiscoverViewModel::class.java) ->
                DiscoverViewModel(
                    container.zLibraryRepository,
                    container.openLibraryRepository,
                    container.libraryRepository,
                    container.preferencesRepository
                ) as T
            modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                SettingsViewModel(
                    container.preferencesRepository,
                    container.zLibraryRepository
                ) as T
            modelClass.isAssignableFrom(GoalsViewModel::class.java) ->
                GoalsViewModel(
                    container.readingGoalRepository,
                    container.libraryRepository,
                    container.preferencesRepository
                ) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
