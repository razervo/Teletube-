package com.teletube.app.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.teletube.app.BuildConfig
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.engine.AppUpdateChecker
import com.teletube.app.engine.AppUpdateNotifier
import com.teletube.app.engine.DownloadEngine
import com.teletube.app.engine.DownloadQueueManager
import com.teletube.app.engine.MusicCatalogResolver
import com.teletube.app.engine.TdLibManager
import com.teletube.app.engine.TorrentEngine
import com.teletube.app.model.AppUpdateInfo
import com.teletube.app.model.AppUpdateState
import com.teletube.app.model.BatchMediaTypeFilter
import com.teletube.app.model.CatalogArtist
import com.teletube.app.model.CatalogRelease
import com.teletube.app.model.CatalogSearchResult
import com.teletube.app.model.CatalogTrack
import com.teletube.app.model.CustomPlaylist
import com.teletube.app.model.DeleteScope
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobSource
import com.teletube.app.model.EngineComponentInfo
import com.teletube.app.model.EngineHealthStatus
import com.teletube.app.model.EngineState
import com.teletube.app.model.EngineUpdateState
import com.teletube.app.model.FolderSortMode
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.LibraryMediaFilter
import com.teletube.app.model.LibraryViewMode
import com.teletube.app.model.LocalRetentionPolicy
import com.teletube.app.model.MediaCategory
import com.teletube.app.model.MediaFolder
import com.teletube.app.model.MediaFormatOption
import com.teletube.app.model.MediaPreview
import com.teletube.app.model.MediaSourceType
import com.teletube.app.model.OutputPreset
import com.teletube.app.model.PlaybackUiState
import com.teletube.app.model.SearchFormatFilter
import com.teletube.app.model.SearchResult
import com.teletube.app.model.SpotifyTrack
import com.teletube.app.model.TelegramAccountRecord
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.model.TelegramCloudChannelInfo
import com.teletube.app.model.TelegramIndexRecord
import com.teletube.app.model.TelegramMediaFilter
import com.teletube.app.model.TelegramMediaResult
import com.teletube.app.model.TelegramSearchState
import com.teletube.app.model.ThemePreference
import com.teletube.app.model.TorrentInspectionState
import com.teletube.app.model.TorrentSearchResult
import com.teletube.app.model.TransferTelemetry
import com.teletube.app.model.UnifiedSearchEntry
import com.teletube.app.model.UnifiedSearchFilter
import com.teletube.app.player.TeleTubePlayerController
import com.teletube.app.storage.MediaStorage
import com.teletube.app.storage.PlaybackCacheManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class MainUiState(
    val engineState: EngineState = EngineState.Initializing,
    val engineUpdateState: EngineUpdateState = EngineUpdateState.IDLE,
    val engineUpdateMessage: String? = null,
    val engineOutdatedPrompt: String? = null,
    // Unified Omnibox (Direct search + auto-detect links)
    val query: String = "",
    val searchFilter: UnifiedSearchFilter = UnifiedSearchFilter.ALL,
    val searchFormatFilter: SearchFormatFilter = SearchFormatFilter.ALL,
    val recentSearches: List<String> = emptyList(),
    val isSearching: Boolean = false,
    val savedResults: List<LibraryEntry.MediaFile> = emptyList(),
    val telegramResults: List<TelegramMediaResult> = emptyList(),
    val telegramSearchState: TelegramSearchState = TelegramSearchState(),
    val webResults: List<SearchResult> = emptyList(),
    val torrentResults: List<TorrentSearchResult> = emptyList(),
    val isTorrentSearching: Boolean = false,
    val torrentSearchError: String? = null,
    val torrentInspection: TorrentInspectionState? = null,
    val catalogResult: CatalogSearchResult = CatalogSearchResult(),
    val isCatalogLoading: Boolean = false,
    val rankedResults: List<UnifiedSearchEntry> = emptyList(),
    val selectedTelegramIds: Set<String> = emptySet(),
    val selectedYoutubeIds: Set<String> = emptySet(),
    val selectedCatalogTrackIds: Set<String> = emptySet(),
    // Artist Discography Sheet
    val selectedArtist: CatalogArtist? = null,
    val artistReleases: List<CatalogRelease> = emptyList(),
    val artistReleasesLoading: Boolean = false,
    val artistReleasesError: String? = null,
    val initialExpandedReleaseId: String? = null,
    val albumTracksCache: Map<String, List<CatalogTrack>> = emptyMap(),
    val loadingAlbumIds: Set<String> = emptySet(),
    val authSubmitting: Boolean = false,
    val authSubmittingLabel: String? = null,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    // Preview & File Selection Sheet
    val preview: MediaPreview? = null,
    val previewLoading: Boolean = false,
    val selectedFormat: MediaFormatOption? = null,
    val selectedPlaylistEntryIds: Set<String> = emptySet(),
    val defaultPreset: OutputPreset = OutputPreset.AUDIO_MP3_320,
    // Library Organizer
    val libraryViewMode: LibraryViewMode = LibraryViewMode.FOLDERS,
    val libraryMediaFilter: LibraryMediaFilter = LibraryMediaFilter.ALL,
    val currentFolderId: String? = null,
    val activePlaylistId: String? = null,
    val librarySearchQuery: String = "",
    val allItems: List<LibraryEntry.MediaFile> = emptyList(),
    val folders: List<MediaFolder> = emptyList(),
    val playlists: List<CustomPlaylist> = emptyList(),
    val rootManualOrder: List<String> = emptyList(),
    val rootSortMode: FolderSortMode = FolderSortMode.MANUAL,
    // Settings
    val autoUploadToSavedMessages: Boolean = false,
    val retentionPolicy: LocalRetentionPolicy = LocalRetentionPolicy.KEEP_LOCAL,
    val playbackCacheLimitMb: Int = 500,
    val playbackCacheUsedBytes: Long = 0L,
    val wifiOnlyDownloads: Boolean = false,
    val maxConcurrentDownloads: Int = 2,
    val askBeforeDownload: Boolean = false,
    val autoUpdateEnginesOnWifi: Boolean = true,
    val engineComponents: List<EngineComponentInfo> = emptyList(),
    val lastLibrarySyncAt: Long = 0L,
    val isLibrarySyncing: Boolean = false,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val appUpdateState: AppUpdateState = AppUpdateState.Idle,
    val pendingMandatoryUpdate: AppUpdateInfo? = null,
    val buildSigningKind: AppUpdateChecker.BuildSigningKind = AppUpdateChecker.BuildSigningKind.UNKNOWN
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = TeleTubePreferences(application)
    val playerController = TeleTubePlayerController(application)
    private var searchJob: Job? = null
    private var torrentInspectJob: Job? = null
    private var lastInspectedTorrentSource: TorrentSearchResult? = null
    private var pendingEngineRetry: (() -> Unit)? = null
    private var lastAutoEngineRepairMs: Long = 0L
    private var lastResumeUpdateCheckMs: Long = 0L

    private val _uiState = MutableStateFlow(
        MainUiState(
            recentSearches = prefs.getRecentSearches(),
            libraryMediaFilter = prefs.getLibraryMediaFilter(),
            defaultPreset = prefs.getDefaultPreset(),
            autoUploadToSavedMessages = prefs.getAutoUploadToSavedMessages(),
            retentionPolicy = prefs.getRetentionPolicy(),
            playbackCacheLimitMb = prefs.getPlaybackCacheLimitMb(),
            wifiOnlyDownloads = prefs.getWifiOnlyDownloads(),
            maxConcurrentDownloads = prefs.getMaxConcurrentDownloads(),
            askBeforeDownload = prefs.getAskBeforeDownload(),
            autoUpdateEnginesOnWifi = prefs.getAutoUpdateEnginesOnLaunch(),
            engineComponents = buildDefaultEngineComponents(prefs.getLastEngineVersion()),
            themePreference = prefs.getThemePreference(),
            folders = prefs.getFolders(),
            playlists = prefs.getPlaylists(),
            rootManualOrder = prefs.getRootManualOrder(),
            buildSigningKind = AppUpdateChecker.detectSigningKind(application)
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val telegramAuthState: StateFlow<TelegramAuthState> = TdLibManager.authState
    val telegramAccounts: StateFlow<List<TelegramAccountRecord>> = TdLibManager.accounts
    val activeAccountId: StateFlow<String> = TdLibManager.activeAccountIdFlow
    val isAddingAccount: StateFlow<Boolean> = TdLibManager.isAddingAccount
    val cloudChannel: StateFlow<TelegramCloudChannelInfo?> = TdLibManager.cloudChannel
    val downloadJobs: StateFlow<List<DownloadJob>> = DownloadQueueManager.jobs
    val transferTelemetry: StateFlow<TransferTelemetry> = DownloadQueueManager.telemetry
    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    private var lastPreviewRetry: (() -> Unit)? = null
    private var lastSyncedAuthReady = false

    init {
        DownloadQueueManager.ensureContext(application)
        TdLibManager.initializeAsync(application)
        viewModelScope.launch {
            val state = DownloadEngine.initialize(application)
            _uiState.update { it.copy(engineState = state) }
        }
        viewModelScope.launch {
            DownloadQueueManager.lastEvent.collect { evt ->
                if (!evt.isNullOrBlank()) {
                    _uiState.update { it.copy(toastMessage = evt) }
                    refreshLibrary()
                    DownloadQueueManager.clearEvent()
                }
            }
        }
        viewModelScope.launch {
            TdLibManager.authState.collect { auth ->
                _uiState.update { cur ->
                    if (cur.authSubmitting) cur.copy(authSubmitting = false, authSubmittingLabel = null) else cur
                }
                val isReady = auth is TelegramAuthState.Ready
                if (isReady && !lastSyncedAuthReady) {
                    lastSyncedAuthReady = true
                    syncLibraryAndCloud(silent = true)
                } else if (!isReady) {
                    lastSyncedAuthReady = false
                }
            }
        }
        viewModelScope.launch {
            TdLibManager.cloudChannelUpdated.collect {
                syncLibraryAndCloud(silent = true)
            }
        }
        if (BuildConfig.UPDATE_MANIFEST_URL.isNotBlank()) {
            lastResumeUpdateCheckMs = System.currentTimeMillis()
            checkForAppUpdate(silent = true)
        }
        refreshLibrary()
        refreshPlaybackCacheUsage()
        if (prefs.getAutoUpdateEnginesOnLaunch()) {
            val lastCheck = prefs.getLastEngineCheckAt()
            val sixHoursMs = 6L * 60L * 60L * 1000L
            if (System.currentTimeMillis() - lastCheck > sixHoursMs) {
                updateExtractorEngineInternal(retryPending = false, silent = true)
            }
        }
    }

    private fun triggerAutoEngineRepairIfNeeded(message: String, retryAction: () -> Unit): Boolean {
        pendingEngineRetry = retryAction
        val now = System.currentTimeMillis()
        if (!prefs.getAutoUpdateEnginesOnLaunch() ||
            _uiState.value.engineUpdateState == EngineUpdateState.UPDATING ||
            now - lastAutoEngineRepairMs < 90_000L
        ) {
            return false
        }
        lastAutoEngineRepairMs = now
        _uiState.update {
            it.copy(
                engineOutdatedPrompt = null,
                errorMessage = null,
                toastMessage = "Engine outdated — updating & retrying automatically…"
            )
        }
        updateExtractorEngineInternal(retryPending = true, silent = false)
        return true
    }

    private fun buildDefaultEngineComponents(
        ytdlpVersion: String,
        ytdlpStatus: EngineHealthStatus = EngineHealthStatus.CURRENT
    ): List<EngineComponentInfo> = listOf(
        EngineComponentInfo(
            id = "ytdlp",
            name = "yt-dlp Extractor",
            version = ytdlpVersion.ifBlank { "0.18.1 runtime" },
            status = ytdlpStatus,
            detail = "Multi-client + SponsorBlock"
        ),
        EngineComponentInfo(
            id = "ffmpeg",
            name = "FFmpeg & FFprobe",
            version = "0.18.1 bundle",
            status = EngineHealthStatus.CURRENT,
            detail = "FLAC / Opus / ID3 muxing"
        ),
        EngineComponentInfo(
            id = "aria2c",
            name = "aria2c Accelerator",
            version = "0.18.1 bundle",
            status = EngineHealthStatus.CURRENT,
            detail = "Multi-stream parallel fetch"
        ),
        EngineComponentInfo(
            id = "tdlib",
            name = "TDLib Cloud",
            version = "0.1.7",
            status = EngineHealthStatus.CURRENT,
            detail = "Telegram Drive & sync index"
        ),
        EngineComponentInfo(
            id = "media3",
            name = "Media3 ExoPlayer",
            version = "1.5.1",
            status = EngineHealthStatus.CURRENT,
            detail = "Gapless, DSP & PiP playback"
        )
    )

    fun refreshLibrary() {
        viewModelScope.launch {
            val (items, folders, playlists, rootOrder) = withContext(Dispatchers.IO) {
                LibrarySnapshot(
                    items = MediaStorage.loadAllMediaItems(getApplication()),
                    folders = prefs.getFolders(),
                    playlists = prefs.getPlaylists(),
                    rootOrder = prefs.getRootManualOrder()
                )
            }
            DownloadQueueManager.reconcileWithLibrary(items)
            playerController.updateLibraryPool(items)
            _uiState.update {
                it.copy(
                    allItems = items,
                    folders = folders,
                    playlists = playlists,
                    rootManualOrder = rootOrder,
                    lastLibrarySyncAt = System.currentTimeMillis()
                )
            }
            refreshPlaybackCacheUsage()
        }
    }

    fun syncLibraryAndCloud(silent: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLibrarySyncing = true) }
            val (cloudSyncedCount, snapshot) = withContext(Dispatchers.IO) {
                val synced = if (TdLibManager.authState.value is TelegramAuthState.Ready) {
                    TdLibManager.syncCloudChannelHistory(maxMessages = 500).getOrNull()
                } else {
                    null
                }
                val snap = LibrarySnapshot(
                    items = MediaStorage.loadAllMediaItems(getApplication()),
                    folders = prefs.getFolders(),
                    playlists = prefs.getPlaylists(),
                    rootOrder = prefs.getRootManualOrder()
                )
                synced to snap
            }
            val (items, folders, playlists, rootOrder) = snapshot
            DownloadQueueManager.reconcileWithLibrary(items)
            playerController.updateLibraryPool(items)
            val now = System.currentTimeMillis()
            prefs.setCloudIndexLastSyncAt(now)
            val statusNote = if (!silent) {
                val deviceCount = items.count { !it.isCloudOnly }
                val cloudCount = cloudSyncedCount ?: items.count { it.telegramRecord != null }
                "Synced $deviceCount device · $cloudCount cloud items"
            } else {
                null
            }
            _uiState.update {
                it.copy(
                    allItems = items,
                    folders = folders,
                    playlists = playlists,
                    rootManualOrder = rootOrder,
                    lastLibrarySyncAt = now,
                    isLibrarySyncing = false,
                    toastMessage = statusNote ?: it.toastMessage
                )
            }
            refreshPlaybackCacheUsage()
        }
    }

    fun setAskBeforeDownload(enabled: Boolean) {
        prefs.setAskBeforeDownload(enabled)
        _uiState.update { it.copy(askBeforeDownload = enabled) }
    }

    fun setAutoUpdateEnginesOnWifi(enabled: Boolean) {
        prefs.setAutoUpdateEnginesOnLaunch(enabled)
        _uiState.update { it.copy(autoUpdateEnginesOnWifi = enabled) }
        if (enabled && _uiState.value.engineUpdateState != EngineUpdateState.UPDATING) {
            updateExtractorEngineInternal(retryPending = false, silent = true)
        }
    }

    private data class LibrarySnapshot(
        val items: List<LibraryEntry.MediaFile>,
        val folders: List<MediaFolder>,
        val playlists: List<CustomPlaylist>,
        val rootOrder: List<String>
    )

    // --- Unified Auto-Detect & 4-Tier Music Catalog + Telegram + YouTube + Torrent Search ---

    fun onSearchFilterSelected(filter: UnifiedSearchFilter) {
        _uiState.update { it.copy(searchFilter = filter) }
    }

    fun onSearchFormatFilterSelected(filter: SearchFormatFilter) {
        _uiState.update { it.copy(searchFormatFilter = filter) }
    }

    fun removeRecentSearch(query: String) {
        prefs.removeRecentSearch(query)
        _uiState.update { it.copy(recentSearches = prefs.getRecentSearches()) }
    }

    fun clearRecentSearches() {
        prefs.clearRecentSearches()
        _uiState.update { it.copy(recentSearches = emptyList()) }
    }

    fun submitQueryFromSuggestion(query: String) {
        onQueryChanged(query)
        submitOmnibox()
    }

    fun onQueryChanged(value: String) {
        _uiState.update {
            it.copy(
                query = value,
                errorMessage = null,
                selectedTelegramIds = emptySet(),
                selectedYoutubeIds = emptySet(),
                selectedCatalogTrackIds = emptySet()
            )
        }
        searchJob?.cancel()
        DownloadEngine.cancelActiveSearch()
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
            _uiState.update {
                it.copy(
                    isSearching = false,
                    savedResults = emptyList(),
                    telegramResults = emptyList(),
                    telegramSearchState = TelegramSearchState(),
                    webResults = emptyList(),
                    torrentResults = emptyList(),
                    isTorrentSearching = false,
                    torrentSearchError = null,
                    catalogResult = CatalogSearchResult(),
                    isCatalogLoading = false,
                    rankedResults = emptyList()
                )
            }
            return
        }
        if (TorrentEngine.isMagnetUri(trimmed) || TorrentEngine.isTorrentUrl(trimmed)) {
            searchJob = viewModelScope.launch {
                delay(180L)
                inspectMagnetLink(trimmed)
            }
            return
        }
        if (extractTelegramHandleFromInput(trimmed) != null) {
            searchJob = viewModelScope.launch {
                delay(240L)
                runUnifiedSearch(trimmed)
            }
            return
        }
        val detectedUrl = DownloadEngine.extractWebMediaUrl(trimmed)
        if (detectedUrl != null) {
            searchJob = viewModelScope.launch {
                delay(200L)
                resolveDetectedUrlInSearch(trimmed, detectedUrl)
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(280L)
            runUnifiedSearch(trimmed)
        }
    }

    fun submitOmnibox() {
        val trimmed = _uiState.value.query.trim()
        if (trimmed.isBlank()) return
        searchJob?.cancel()
        if (!TorrentEngine.isMagnetUri(trimmed)) {
            prefs.addRecentSearch(trimmed)
            _uiState.update { it.copy(recentSearches = prefs.getRecentSearches()) }
        }
        if (TorrentEngine.isMagnetUri(trimmed) || TorrentEngine.isTorrentUrl(trimmed)) {
            inspectMagnetLink(trimmed)
        } else if (extractTelegramHandleFromInput(trimmed) != null) {
            viewModelScope.launch { runUnifiedSearch(trimmed) }
        } else {
            val detectedUrl = DownloadEngine.extractWebMediaUrl(trimmed)
            if (detectedUrl != null) {
                openFormatPreview(detectedUrl)
            } else {
                viewModelScope.launch { runUnifiedSearch(trimmed) }
            }
        }
    }

    private suspend fun resolveDetectedUrlInSearch(rawQuery: String, normalizedUrl: String) {
        _uiState.update {
            it.copy(
                isSearching = true,
                isCatalogLoading = false,
                isTorrentSearching = false,
                savedResults = emptyList(),
                catalogResult = CatalogSearchResult(),
                telegramResults = emptyList(),
                telegramSearchState = TelegramSearchState(),
                torrentResults = emptyList(),
                torrentSearchError = null,
                errorMessage = null,
                engineOutdatedPrompt = null
            )
        }
        DownloadEngine.analyzeUrl(normalizedUrl)
            .onSuccess { preview ->
                if (!_uiState.value.query.trim().equals(rawQuery, ignoreCase = true)) return@onSuccess
                val item = SearchResult(
                    id = "url_${normalizedUrl.hashCode()}",
                    title = preview.title,
                    channel = preview.uploader,
                    durationSeconds = preview.durationSeconds,
                    thumbnailUrl = preview.thumbnailUrl,
                    url = normalizedUrl
                )
                val ytEntry = UnifiedSearchEntry.YoutubeItem("web_${item.id}", 500, item)
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        webResults = listOf(item),
                        rankedResults = listOf(ytEntry),
                        errorMessage = null
                    )
                }
            }
            .onFailure { err ->
                if (!_uiState.value.query.trim().equals(rawQuery, ignoreCase = true)) return@onFailure
                if (DownloadEngine.isCancelledOrDestroyedError(err)) {
                    _uiState.update { it.copy(isSearching = false) }
                    return@onFailure
                }
                val fallbackItem = SearchResult(
                    id = "url_${normalizedUrl.hashCode()}",
                    title = if (DownloadEngine.isYoutubeUrl(normalizedUrl)) "YouTube Media Link" else "Web Media Link",
                    channel = normalizedUrl,
                    durationSeconds = null,
                    thumbnailUrl = null,
                    url = normalizedUrl
                )
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        webResults = listOf(fallbackItem),
                        rankedResults = listOf(UnifiedSearchEntry.YoutubeItem("web_${fallbackItem.id}", 500, fallbackItem)),
                        errorMessage = null
                    )
                }
            }
    }

    fun retryTelegramSearch() {
        val trimmed = _uiState.value.query.trim()
        val tgHandle = extractTelegramHandleFromInput(trimmed)
        if (trimmed.isBlank() || (isUrl(trimmed) && tgHandle == null)) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    telegramSearchState = it.telegramSearchState.copy(isLoading = true, errorMessage = null)
                )
            }
            val resultState = TdLibManager.searchAllSources(
                query = trimmed,
                filter = TelegramMediaFilter.ALL,
                limitPerSource = 30,
                page = 1,
                existingResults = emptyList()
            )
            _uiState.update { cur ->
                cur.copy(
                    telegramSearchState = resultState,
                    telegramResults = resultState.results,
                    rankedResults = buildRankedFeed(trimmed, cur.catalogResult, cur.savedResults, resultState.results, cur.webResults, cur.torrentResults)
                )
            }
            hydrateTelegramThumbnails(trimmed, resultState.results)
        }
    }

    fun loadMoreTelegramSearch() {
        val cur = _uiState.value
        val trimmed = cur.query.trim()
        val tgHandle = extractTelegramHandleFromInput(trimmed)
        if (trimmed.isBlank() || (isUrl(trimmed) && tgHandle == null) || cur.telegramSearchState.isLoadingMore) return
        val nextPage = cur.telegramSearchState.currentPage + 1
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    telegramSearchState = it.telegramSearchState.copy(
                        isLoadingMore = true,
                        errorMessage = null
                    )
                )
            }
            val beforeCount = cur.telegramResults.size
            val resultState = TdLibManager.searchAllSources(
                query = trimmed,
                filter = TelegramMediaFilter.ALL,
                limitPerSource = 30,
                page = nextPage,
                existingResults = cur.telegramResults
            )
            val addedCount = (resultState.results.size - beforeCount).coerceAtLeast(0)
            _uiState.update { st ->
                st.copy(
                    telegramSearchState = resultState,
                    telegramResults = resultState.results,
                    rankedResults = buildRankedFeed(trimmed, st.catalogResult, st.savedResults, resultState.results, st.webResults, st.torrentResults),
                    toastMessage = if (addedCount > 0) "Loaded $addedCount more Telegram match${if (addedCount == 1) "" else "es"}"
                    else "No additional Telegram matches found"
                )
            }
            hydrateTelegramThumbnails(trimmed, resultState.results)
        }
    }

    private suspend fun runUnifiedSearch(query: String) {
        val trimmedQuery = query.trim()
        val tgHandle = extractTelegramHandleFromInput(trimmedQuery)
        val mediaKeywordQuery = tgHandle?.replace('_', ' ') ?: trimmedQuery
        val qLower = mediaKeywordQuery.lowercase()
        val localMatches = _uiState.value.allItems.filter {
            scoreMatch(mediaKeywordQuery, it.name.substringBeforeLast('.'), it.sourceChannelTitle.orEmpty() + " " + it.tags.joinToString(" ")) > 0 ||
                it.name.lowercase().contains(qLower)
        }
        _uiState.update { cur ->
            cur.copy(
                isSearching = true,
                isCatalogLoading = true,
                isTorrentSearching = true,
                torrentSearchError = null,
                torrentResults = emptyList(),
                savedResults = localMatches,
                catalogResult = CatalogSearchResult(),
                rankedResults = buildRankedFeed(mediaKeywordQuery, CatalogSearchResult(), localMatches, emptyList(), emptyList(), emptyList()),
                telegramSearchState = TelegramSearchState(
                    isLoading = true,
                    statusNote = tgHandle?.let { "Opening Telegram channel @$it…" }
                ),
                errorMessage = null,
                engineOutdatedPrompt = null
            )
        }

        val catalogDeferred = viewModelScope.launch {
            val catalogRes = MusicCatalogResolver.searchCatalog(mediaKeywordQuery).getOrDefault(CatalogSearchResult())
            if (_uiState.value.query.trim().equals(trimmedQuery, ignoreCase = true)) {
                _uiState.update { cur ->
                    cur.copy(
                        catalogResult = catalogRes,
                        isCatalogLoading = false,
                        rankedResults = buildRankedFeed(mediaKeywordQuery, catalogRes, cur.savedResults, cur.telegramResults, cur.webResults, cur.torrentResults)
                    )
                }
            }
        }

        val tgDeferred = viewModelScope.launch {
            val resultState = TdLibManager.searchAllSources(
                query = trimmedQuery,
                filter = TelegramMediaFilter.ALL,
                limitPerSource = 30,
                page = 1,
                existingResults = emptyList()
            )
            if (_uiState.value.query.trim().equals(trimmedQuery, ignoreCase = true)) {
                _uiState.update { cur ->
                    cur.copy(
                        telegramSearchState = resultState,
                        telegramResults = resultState.results,
                        rankedResults = buildRankedFeed(mediaKeywordQuery, cur.catalogResult, cur.savedResults, resultState.results, cur.webResults, cur.torrentResults)
                    )
                }
                hydrateTelegramThumbnails(trimmedQuery, resultState.results)
            }
        }

        val webDeferred = viewModelScope.launch {
            DownloadEngine.searchMedia(mediaKeywordQuery, limit = 20)
                .onSuccess { list ->
                    pendingEngineRetry = null
                    if (_uiState.value.query.trim().equals(trimmedQuery, ignoreCase = true)) {
                        _uiState.update { cur ->
                            cur.copy(
                                webResults = list,
                                rankedResults = buildRankedFeed(mediaKeywordQuery, cur.catalogResult, cur.savedResults, cur.telegramResults, list, cur.torrentResults),
                                engineOutdatedPrompt = null,
                                errorMessage = null
                            )
                        }
                    }
                }
                .onFailure { err ->
                    if (DownloadEngine.isCancelledOrDestroyedError(err)) return@onFailure
                    if (!_uiState.value.query.trim().equals(trimmedQuery, ignoreCase = true)) return@onFailure
                    val info = DownloadEngine.classifyError(err)
                    if (info.likelyOutdated) {
                        val autoStarted = triggerAutoEngineRepairIfNeeded(info.message) {
                            viewModelScope.launch { runUnifiedSearch(trimmedQuery) }
                        }
                        if (!autoStarted) {
                            _uiState.update {
                                it.copy(
                                    engineOutdatedPrompt = info.message,
                                    errorMessage = null
                                )
                            }
                        }
                    } else {
                        val cur = _uiState.value
                        val hasOtherResults = cur.savedResults.isNotEmpty() ||
                            cur.telegramResults.isNotEmpty() ||
                            cur.torrentResults.isNotEmpty() ||
                            cur.catalogResult.artists.isNotEmpty() ||
                            cur.catalogResult.albums.isNotEmpty() ||
                            cur.catalogResult.tracks.isNotEmpty()
                        if (!hasOtherResults) {
                            _uiState.update { it.copy(errorMessage = info.message) }
                        }
                    }
                }
        }

        val torrentDeferred = viewModelScope.launch {
            TorrentEngine.searchTorrents(mediaKeywordQuery, limit = 20)
                .onSuccess { torrents ->
                    if (_uiState.value.query.trim().equals(trimmedQuery, ignoreCase = true)) {
                        _uiState.update { cur ->
                            cur.copy(
                                torrentResults = torrents,
                                isTorrentSearching = false,
                                torrentSearchError = null,
                                rankedResults = buildRankedFeed(mediaKeywordQuery, cur.catalogResult, cur.savedResults, cur.telegramResults, cur.webResults, torrents)
                            )
                        }
                    }
                }
                .onFailure { err ->
                    if (_uiState.value.query.trim().equals(trimmedQuery, ignoreCase = true)) {
                        _uiState.update { cur ->
                            cur.copy(
                                isTorrentSearching = false,
                                torrentSearchError = err.message ?: "Torrent index unavailable"
                            )
                        }
                    }
                }
        }

        catalogDeferred.join()
        tgDeferred.join()
        webDeferred.join()
        torrentDeferred.join()
        if (_uiState.value.query.trim().equals(trimmedQuery, ignoreCase = true)) {
            _uiState.update { cur ->
                val hasAny = cur.rankedResults.isNotEmpty() ||
                    cur.catalogResult.artists.isNotEmpty() ||
                    cur.catalogResult.albums.isNotEmpty() ||
                    cur.catalogResult.tracks.isNotEmpty() ||
                    cur.torrentResults.isNotEmpty()
                cur.copy(
                    isSearching = false,
                    isCatalogLoading = false,
                    isTorrentSearching = false,
                    errorMessage = if (hasAny) null else cur.errorMessage
                )
            }
        }
    }

    private fun hydrateTelegramThumbnails(query: String, items: List<TelegramMediaResult>) {
        val missing = items.filter { it.thumbnailLocalPath.isNullOrBlank() && (it.thumbnailFileId ?: 0) > 0 }.take(20)
        if (missing.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            missing.forEach { tg ->
                val fid = tg.thumbnailFileId ?: return@forEach
                val path = TdLibManager.downloadThumbnail(fid) ?: return@forEach
                if (!_uiState.value.query.trim().equals(query, ignoreCase = true)) return@launch
                _uiState.update { cur ->
                    val updatedTg = cur.telegramResults.map {
                        if (it.id == tg.id) it.copy(thumbnailLocalPath = path) else it
                    }
                    cur.copy(
                        telegramResults = updatedTg,
                        rankedResults = buildRankedFeed(query, cur.catalogResult, cur.savedResults, updatedTg, cur.webResults, cur.torrentResults)
                    )
                }
            }
        }
    }

    private fun buildRankedFeed(
        query: String,
        catalog: CatalogSearchResult,
        saved: List<LibraryEntry.MediaFile>,
        telegram: List<TelegramMediaResult>,
        youtube: List<SearchResult>,
        torrents: List<TorrentSearchResult> = emptyList()
    ): List<UnifiedSearchEntry> {
        val merged = mutableListOf<UnifiedSearchEntry>()
        catalog.artists.forEach { artist ->
            val base = scoreMatch(query, artist.name, "artist")
            merged += UnifiedSearchEntry.ArtistItem("art_${artist.source.name}_${artist.id}", base + 34, artist)
        }
        catalog.albums.forEach { album ->
            val base = scoreMatch(query, album.title, album.artistName)
            merged += UnifiedSearchEntry.AlbumItem("alb_${album.source.name}_${album.id}", base + 24, album)
        }
        catalog.tracks.forEach { track ->
            val base = scoreMatch(query, track.title, "${track.artist} ${track.albumTitle}")
            merged += UnifiedSearchEntry.CatalogTrackItem("trk_${track.id}", base + 20, track)
        }
        saved.forEach { item ->
            val base = scoreMatch(query, item.name.substringBeforeLast('.'), "${item.albumName.orEmpty()} ${item.sourceChannelTitle.orEmpty()}")
            merged += UnifiedSearchEntry.SavedItem("saved_${item.id}", base + 12, item)
        }
        telegram.forEach { tg ->
            val base = scoreMatch(query, tg.title, "${tg.performerOrChannel} ${tg.chatTitle}")
            val bonus = if (tg.isInSavedMessages) 12 else if (!tg.isDocumentMedia) 5 else 0
            merged += UnifiedSearchEntry.TelegramItem("tg_${tg.id}", base + bonus, tg)
        }
        youtube.forEach { yt ->
            val base = DownloadEngine.scoreYoutubeCandidate(query, yt)
            merged += UnifiedSearchEntry.YoutubeItem("web_${yt.id}", base, yt)
        }
        torrents.forEach { tor ->
            val base = scoreMatch(query, tor.title, "${tor.categoryHint} ${tor.indexer}")
            val seedBonus = (tor.seeders.coerceAtMost(40)) / 4
            merged += UnifiedSearchEntry.TorrentItem("tor_${tor.id}", base + seedBonus, tor)
        }
        return merged.distinctBy { it.key }.sortedByDescending { it.score }
    }

    // --- Torrent File-List Inspection & Selective aria2c Download ---

    fun inspectTorrentResult(result: TorrentSearchResult) {
        torrentInspectJob?.cancel()
        lastInspectedTorrentSource = result
        _uiState.update {
            it.copy(
                torrentInspection = TorrentInspectionState(
                    title = result.title,
                    infoHash = result.infoHash,
                    magnetOrPath = result.magnetUri,
                    totalSizeBytes = result.totalSizeBytes,
                    files = result.preloadedFiles,
                    isLoading = result.preloadedFiles.isEmpty(),
                    errorMessage = null
                )
            )
        }
        if (result.preloadedFiles.isNotEmpty()) return
        torrentInspectJob = viewModelScope.launch {
            TorrentEngine.inspectSearchResult(getApplication(), result)
                .onSuccess { inspected ->
                    _uiState.update { cur ->
                        if (cur.torrentInspection?.infoHash == result.infoHash || cur.torrentInspection?.magnetOrPath == result.magnetUri) {
                            cur.copy(torrentInspection = inspected.copy(isLoading = false, errorMessage = null))
                        } else cur
                    }
                }
                .onFailure { err ->
                    _uiState.update { cur ->
                        cur.copy(
                            torrentInspection = cur.torrentInspection?.copy(
                                isLoading = false,
                                errorMessage = err.message ?: "Unable to fetch torrent file list."
                            )
                        )
                    }
                }
        }
    }

    fun inspectMagnetLink(magnetOrUrl: String) {
        val clean = magnetOrUrl.trim()
        if (clean.isBlank()) return
        torrentInspectJob?.cancel()
        lastInspectedTorrentSource = null
        val hash = TorrentEngine.extractInfoHash(clean)
        val title = TorrentEngine.extractMagnetTitle(clean)
        _uiState.update {
            it.copy(
                torrentInspection = TorrentInspectionState(
                    title = title,
                    infoHash = hash,
                    magnetOrPath = clean,
                    isLoading = true,
                    errorMessage = null
                )
            )
        }
        torrentInspectJob = viewModelScope.launch {
            TorrentEngine.inspectMagnetWithAria2(getApplication(), clean, fallbackTitle = title)
                .onSuccess { inspected ->
                    _uiState.update { cur ->
                        cur.copy(torrentInspection = inspected.copy(isLoading = false, errorMessage = null))
                    }
                }
                .onFailure { err ->
                    _uiState.update { cur ->
                        cur.copy(
                            torrentInspection = cur.torrentInspection?.copy(
                                isLoading = false,
                                errorMessage = err.message ?: "Failed to inspect magnet link."
                            )
                        )
                    }
                }
        }
    }

    fun openTorrentFromUri(uri: Uri) {
        torrentInspectJob?.cancel()
        lastInspectedTorrentSource = null
        _uiState.update {
            it.copy(
                torrentInspection = TorrentInspectionState(
                    title = "Reading .torrent file…",
                    infoHash = "",
                    magnetOrPath = uri.toString(),
                    isLocalTorrentFile = true,
                    isLoading = true
                )
            )
        }
        torrentInspectJob = viewModelScope.launch {
            TorrentEngine.inspectLocalTorrentUri(getApplication(), uri)
                .onSuccess { inspected ->
                    _uiState.update { cur ->
                        cur.copy(torrentInspection = inspected.copy(isLoading = false, errorMessage = null))
                    }
                }
                .onFailure { err ->
                    _uiState.update { cur ->
                        cur.copy(
                            torrentInspection = cur.torrentInspection?.copy(
                                isLoading = false,
                                errorMessage = err.message ?: "Could not parse .torrent file."
                            )
                        )
                    }
                }
        }
    }

    fun retryTorrentInspection() {
        val src = lastInspectedTorrentSource
        if (src != null) {
            inspectTorrentResult(src)
            return
        }
        val cur = _uiState.value.torrentInspection ?: return
        if (!cur.isLocalTorrentFile) {
            inspectMagnetLink(cur.magnetOrPath)
        }
    }

    fun toggleTorrentFileSelection(fileIndex: Int) {
        _uiState.update { cur ->
            val ins = cur.torrentInspection ?: return@update cur
            val updated = ins.files.map { f ->
                if (f.index == fileIndex) f.copy(selected = !f.selected) else f
            }
            cur.copy(torrentInspection = ins.copy(files = updated))
        }
    }

    fun selectTorrentFilesByFilter(filter: BatchMediaTypeFilter) {
        _uiState.update { cur ->
            val ins = cur.torrentInspection ?: return@update cur
            val videoExts = setOf("mp4", "mkv", "webm", "mov", "avi")
            val audioExts = setOf("mp3", "m4a", "flac", "opus", "ogg", "wav", "aac")
            val updated = when (filter) {
                BatchMediaTypeFilter.ALL -> {
                    val allAlreadySelected = ins.files.all { it.selected }
                    ins.files.map { it.copy(selected = !allAlreadySelected) }
                }
                BatchMediaTypeFilter.AUDIO -> ins.files.map { it.copy(selected = it.extension.lowercase() in audioExts) }
                BatchMediaTypeFilter.VIDEO -> ins.files.map { it.copy(selected = it.extension.lowercase() in videoExts) }
            }
            cur.copy(torrentInspection = ins.copy(files = updated))
        }
    }

    fun dismissTorrentInspection() {
        torrentInspectJob?.cancel()
        lastInspectedTorrentSource = null
        _uiState.update { it.copy(torrentInspection = null) }
    }

    fun confirmTorrentDownload(
        targetFolderId: String? = _uiState.value.currentFolderId,
        uploadToCloud: Boolean = false
    ) {
        val ins = _uiState.value.torrentInspection ?: return
        val chosenFiles = ins.files.filter { it.selected }
        if (ins.files.isNotEmpty() && chosenFiles.isEmpty()) {
            _uiState.update { it.copy(toastMessage = "Select at least one file inside this torrent.") }
            return
        }
        val selectedIndicesCsv = if (ins.files.isNotEmpty() && chosenFiles.size < ins.files.size) {
            chosenFiles.joinToString(",") { it.index.toString() }
        } else null

        val hasVideo = if (chosenFiles.isNotEmpty()) {
            chosenFiles.any { it.extension.lowercase() in setOf("mp4", "mkv", "webm", "mov", "avi") }
        } else false
        val totalSelectedBytes = chosenFiles.sumOf { it.sizeBytes }.takeIf { it > 0L } ?: ins.totalSizeBytes

        val safeTitle = MediaStorage.sanitizeFolderName(ins.title)
        val effectiveFolderId = if (chosenFiles.size > 1) {
            val existing = _uiState.value.folders.firstOrNull {
                it.parentId == targetFolderId && it.name.equals(safeTitle, ignoreCase = true)
            }
            existing?.id ?: createFolder(safeTitle, targetFolderId)
        } else {
            targetFolderId
        }
        val subfolder = if (chosenFiles.size > 1) {
            buildList {
                buildFolderPathTrail(targetFolderId, _uiState.value.folders)?.let(::add)
                add(safeTitle)
            }.joinToString("/")
        } else {
            buildFolderPathTrail(targetFolderId, _uiState.value.folders)
        }

        val job = DownloadJob(
            id = "tor_${UUID.randomUUID()}",
            source = DownloadJobSource.TORRENT_MAGNET,
            title = ins.title,
            urlOrRef = ins.magnetOrPath,
            isVideo = hasVideo,
            preset = _uiState.value.defaultPreset,
            targetFolderId = effectiveFolderId,
            subfolderName = subfolder,
            totalBytes = totalSelectedBytes,
            cloudChannelTitle = if (uploadToCloud) prefs.getCloudChannelTitle() else null,
            selectedFileIndices = selectedIndicesCsv,
            statusLine = "Connecting to torrent peers…"
        )
        DownloadQueueManager.enqueue(getApplication(), job)
        dismissTorrentInspection()
        val countLabel = if (chosenFiles.isNotEmpty()) "${chosenFiles.size} file${if (chosenFiles.size == 1) "" else "s"}" else "torrent"
        _uiState.update { it.copy(toastMessage = "Queued $countLabel via built-in aria2c") }
    }

    // --- Artist Discography & Nested Album/Single Batch Queue ---

    fun openArtistDiscography(artist: CatalogArtist, expandReleaseId: String? = null) {
        _uiState.update {
            it.copy(
                selectedArtist = artist,
                artistReleases = emptyList(),
                artistReleasesLoading = true,
                artistReleasesError = null,
                initialExpandedReleaseId = expandReleaseId
            )
        }
        viewModelScope.launch {
            MusicCatalogResolver.fetchArtistDiscography(artist)
                .onSuccess { releases ->
                    _uiState.update { cur ->
                        if (cur.selectedArtist?.id == artist.id) {
                            cur.copy(
                                artistReleases = releases,
                                artistReleasesLoading = false,
                                artistReleasesError = null
                            )
                        } else cur
                    }
                }
                .onFailure { err ->
                    _uiState.update { cur ->
                        if (cur.selectedArtist?.id == artist.id) {
                            cur.copy(
                                artistReleasesLoading = false,
                                artistReleasesError = err.message ?: "Unable to load discography."
                            )
                        } else cur
                    }
                }
        }
    }

    fun openAlbumInDiscography(album: CatalogRelease) {
        val artist = CatalogArtist(
            id = album.artistId.ifBlank { album.artistName.lowercase() },
            source = album.source,
            name = album.artistName,
            artworkUrl = album.artworkUrl
        )
        openArtistDiscography(artist, expandReleaseId = album.id)
    }

    fun retryArtistDiscography() {
        val artist = _uiState.value.selectedArtist ?: return
        openArtistDiscography(artist, expandReleaseId = _uiState.value.initialExpandedReleaseId)
    }

    fun dismissArtistDiscography() {
        _uiState.update {
            it.copy(
                selectedArtist = null,
                artistReleases = emptyList(),
                artistReleasesLoading = false,
                artistReleasesError = null,
                initialExpandedReleaseId = null
            )
        }
    }

    fun loadReleaseTracks(release: CatalogRelease) {
        val cur = _uiState.value
        if (cur.albumTracksCache.containsKey(release.id) || release.id in cur.loadingAlbumIds) return
        _uiState.update { it.copy(loadingAlbumIds = it.loadingAlbumIds + release.id) }
        viewModelScope.launch {
            MusicCatalogResolver.fetchAlbumTracks(release)
                .onSuccess { tracks ->
                    _uiState.update { st ->
                        st.copy(
                            albumTracksCache = st.albumTracksCache + (release.id to tracks),
                            loadingAlbumIds = st.loadingAlbumIds - release.id
                        )
                    }
                }
                .onFailure {
                    _uiState.update { st ->
                        st.copy(loadingAlbumIds = st.loadingAlbumIds - release.id)
                    }
                }
        }
    }

    fun enqueueSingleCatalogTrack(
        track: CatalogTrack,
        overridePreset: OutputPreset? = null,
        targetPlaylistId: String? = null
    ) {
        val chosenPreset = overridePreset ?: _uiState.value.defaultPreset
        val preset = if (chosenPreset.extension == "mp4") OutputPreset.AUDIO_MP3_320 else chosenPreset
        val artistClean = MediaStorage.sanitizeFolderName(track.artist)
        val albumClean = track.albumTitle.takeIf { it.isNotBlank() }?.let { MediaStorage.sanitizeFolderName(it) }
        val subfolder = if (albumClean != null) "$artistClean/$albumClean" else artistClean
        val padTitle = if (track.trackNumber > 0) "${track.trackNumber.toString().padStart(2, '0')} - ${track.title}" else track.title
        val directOrCatalogRef = track.directStreamUrl?.takeIf { it.startsWith("http", ignoreCase = true) } ?: "catalog:${track.id}"
        val job = DownloadJob(
            id = "cat_${UUID.randomUUID()}",
            source = DownloadJobSource.YOUTUBE_LINK,
            title = padTitle,
            urlOrRef = directOrCatalogRef,
            isVideo = false,
            preset = preset,
            subfolderName = subfolder,
            targetPlaylistId = targetPlaylistId,
            artistName = track.artist,
            albumName = track.albumTitle.ifBlank { null },
            releaseYear = track.releaseYear,
            playlistIndex = track.trackNumber.takeIf { it > 0 },
            thumbnailUrl = track.artworkUrl,
            spotifyTrack = SpotifyTrack(
                title = track.title,
                artist = track.artist,
                album = track.albumTitle,
                coverUrl = track.artworkUrl,
                durationMs = track.durationSeconds.takeIf { it > 0L }?.let { it * 1000L },
                releaseYear = track.releaseYear,
                trackNumber = track.trackNumber.takeIf { it > 0 },
                discNumber = track.discNumber
            )
        )
        DownloadQueueManager.enqueue(getApplication(), job)
        _uiState.update { it.copy(toastMessage = "Queued \"${track.title}\" → $subfolder") }
    }

    fun toggleCatalogTrackSelection(id: String) {
        _uiState.update { cur ->
            val next = cur.selectedCatalogTrackIds.toMutableSet()
            if (!next.add(id)) next.remove(id)
            cur.copy(selectedCatalogTrackIds = next)
        }
    }

    fun downloadSelectedCatalogTracks(overridePreset: OutputPreset? = null) {
        val state = _uiState.value
        val selectedIds = state.selectedCatalogTrackIds
        if (selectedIds.isEmpty()) return
        val rankedTracks = state.rankedResults
            .filterIsInstance<UnifiedSearchEntry.CatalogTrackItem>()
            .map { it.item }
        val pool = if (rankedTracks.isNotEmpty()) rankedTracks else state.catalogResult.tracks
        val chosen = pool.filter { it.id in selectedIds }
        if (chosen.isEmpty()) return
        val chosenPreset = overridePreset ?: state.defaultPreset
        val preset = if (chosenPreset.extension == "mp4") OutputPreset.AUDIO_MP3_320 else chosenPreset
        val jobs = chosen.map { track ->
            val artistClean = MediaStorage.sanitizeFolderName(track.artist)
            val albumClean = track.albumTitle.takeIf { it.isNotBlank() }?.let { MediaStorage.sanitizeFolderName(it) }
            val subfolder = if (albumClean != null) "$artistClean/$albumClean" else artistClean
            val padTitle = if (track.trackNumber > 0) "${track.trackNumber.toString().padStart(2, '0')} - ${track.title}" else track.title
            val directOrCatalogRef = track.directStreamUrl?.takeIf { it.startsWith("http", ignoreCase = true) } ?: "catalog:${track.id}"
            DownloadJob(
                id = "cat_${UUID.randomUUID()}",
                source = DownloadJobSource.YOUTUBE_LINK,
                title = padTitle,
                urlOrRef = directOrCatalogRef,
                isVideo = false,
                preset = preset,
                subfolderName = subfolder,
                artistName = track.artist,
                albumName = track.albumTitle.ifBlank { null },
                releaseYear = track.releaseYear,
                playlistIndex = track.trackNumber.takeIf { it > 0 },
                thumbnailUrl = track.artworkUrl,
                spotifyTrack = SpotifyTrack(
                    title = track.title,
                    artist = track.artist,
                    album = track.albumTitle,
                    coverUrl = track.artworkUrl,
                    durationMs = track.durationSeconds.takeIf { it > 0L }?.let { it * 1000L },
                    releaseYear = track.releaseYear,
                    trackNumber = track.trackNumber.takeIf { it > 0 },
                    discNumber = track.discNumber
                )
            )
        }
        DownloadQueueManager.enqueueAll(getApplication(), jobs)
        _uiState.update {
            it.copy(
                selectedCatalogTrackIds = emptySet(),
                toastMessage = "Queued ${jobs.size} track${if (jobs.size == 1) "" else "s"} (${preset.label})"
            )
        }
    }

    fun retryLastPreview() {
        lastPreviewRetry?.invoke()
    }

    fun previewCatalogTrackOnline(track: CatalogTrack) {
        lastPreviewRetry = { previewCatalogTrackOnline(track) }
        val direct = track.directStreamUrl?.takeIf { it.startsWith("http", ignoreCase = true) }
        if (direct != null) {
            val item = LibraryEntry.MediaFile(
                id = "cat_prev_${track.id}",
                name = "${track.title}.mp3",
                lastModified = System.currentTimeMillis(),
                extension = "mp3",
                sizeBytes = 0L,
                mimeType = "audio/mpeg",
                file = null,
                contentUri = null,
                durationSeconds = track.durationSeconds.takeIf { it > 0L },
                remoteStreamUrl = direct,
                thumbnailUrl = track.artworkUrl,
                albumName = track.albumTitle.ifBlank { null },
                sourceChannelTitle = "${track.artist} · ${track.source.label}",
                isCloudOnly = true
            )
            playerController.playItem(item, listOf(item), isOnlinePreview = true)
            return
        }
        viewModelScope.launch {
            playerController.startResolvingPreview()
            _uiState.update { it.copy(toastMessage = "Finding audio preview…") }
            val queries = listOf(
                "${track.artist} ${track.title} audio".trim(),
                "${track.artist} ${track.title}".trim()
            ).distinct().filter { it.isNotBlank() }

            var resolved = false
            var lastErr: String? = null
            for (q in queries) {
                val searchRes = DownloadEngine.searchMedia(q, limit = 2)
                searchRes.onSuccess { list ->
                    for (candidate in list) {
                        val streamRes = DownloadEngine.resolveDirectStream(candidate.url, audioOnly = true)
                        streamRes.onSuccess { streamUrl ->
                            val item = LibraryEntry.MediaFile(
                                id = "cat_prev_${track.id}",
                                name = "${track.artist} - ${track.title}.m4a",
                                lastModified = System.currentTimeMillis(),
                                extension = "m4a",
                                sizeBytes = 0L,
                                mimeType = "audio/mp4",
                                file = null,
                                contentUri = null,
                                durationSeconds = candidate.durationSeconds ?: track.durationSeconds.takeIf { it > 0L },
                                remoteStreamUrl = streamUrl,
                                thumbnailUrl = track.artworkUrl ?: candidate.thumbnailUrl,
                                albumName = track.albumTitle.ifBlank { null },
                                sourceChannelTitle = "${track.artist} · ${track.source.label}",
                                isCloudOnly = true
                            )
                            playerController.playItem(item, listOf(item), isOnlinePreview = true)
                            resolved = true
                        }.onFailure { err ->
                            lastErr = DownloadEngine.classifyError(err).message
                        }
                        if (resolved) break
                    }
                }.onFailure { err ->
                    lastErr = DownloadEngine.classifyError(err).message
                }
                if (resolved) break
            }
            if (!resolved) {
                val msg = lastErr ?: "No playable preview source found. Tap Retry or download it."
                playerController.showPlaybackError(msg)
                _uiState.update { it.copy(toastMessage = msg) }
            }
        }
    }

    fun enqueueReleaseTracks(
        artistName: String,
        release: CatalogRelease,
        preloadedTracks: List<CatalogTrack>,
        preset: OutputPreset
    ) {
        viewModelScope.launch {
            val tracks = preloadedTracks.ifEmpty {
                MusicCatalogResolver.fetchAlbumTracks(release).getOrDefault(emptyList())
            }
            if (tracks.isEmpty()) {
                _uiState.update { it.copy(toastMessage = "No tracks found for \"${release.title}\".") }
                return@launch
            }
            enqueueBatchFromSelections(artistName, listOf(release to tracks), preset)
            dismissArtistDiscography()
        }
    }

    fun enqueueMultipleReleases(
        artistName: String,
        selections: List<Pair<CatalogRelease, List<CatalogTrack>>>,
        preset: OutputPreset
    ) {
        if (selections.isEmpty()) return
        enqueueBatchFromSelections(artistName, selections, preset)
        dismissArtistDiscography()
    }

    private fun enqueueBatchFromSelections(
        artistName: String,
        selections: List<Pair<CatalogRelease, List<CatalogTrack>>>,
        preset: OutputPreset
    ) {
        val safeArtist = MediaStorage.sanitizeFolderName(artistName)
        val allJobs = mutableListOf<DownloadJob>()
        val rootFolders = prefs.getFolders().toMutableList()
        val artistFolderId = rootFolders.firstOrNull {
            it.parentId == null && it.name.equals(safeArtist, ignoreCase = true)
        }?.id ?: ("fld_${UUID.randomUUID().toString().take(8)}").also { newId ->
            rootFolders += MediaFolder(id = newId, name = safeArtist, parentId = null)
        }

        selections.forEach { (release, tracks) ->
            if (tracks.isEmpty()) return@forEach
            val safeAlbum = MediaStorage.sanitizeFolderName(release.title)
            val relSubpath = "$safeArtist/$safeAlbum"
            val albumFolderId = rootFolders.firstOrNull {
                it.parentId == artistFolderId && it.name.equals(safeAlbum, ignoreCase = true)
            }?.id ?: ("fld_${UUID.randomUUID().toString().take(8)}").also { newId ->
                rootFolders += MediaFolder(id = newId, name = safeAlbum, parentId = artistFolderId)
            }
            val batchId = "batch_${UUID.randomUUID().toString().take(8)}"
            val total = tracks.size
            val pad = if (total >= 100) 3 else 2

            tracks.forEachIndexed { idx, track ->
                val num = track.trackNumber.takeIf { it > 0 } ?: (idx + 1)
                val numbered = "${num.toString().padStart(pad, '0')} - ${track.title}"
                val directOrCatalogRef = track.directStreamUrl?.takeIf { it.startsWith("http", ignoreCase = true) }
                    ?: "catalog:${track.id}"
                allJobs += DownloadJob(
                    id = "cat_${UUID.randomUUID()}",
                    source = DownloadJobSource.YOUTUBE_LINK,
                    title = numbered,
                    urlOrRef = directOrCatalogRef,
                    isVideo = false,
                    preset = preset,
                    targetFolderId = albumFolderId,
                    subfolderName = relSubpath,
                    artistName = artistName,
                    albumName = release.title,
                    releaseYear = release.releaseYear ?: track.releaseYear,
                    batchId = batchId,
                    batchTitle = "$artistName – ${release.title}",
                    playlistIndex = num,
                    playlistTotal = total,
                    thumbnailUrl = release.artworkUrl ?: track.artworkUrl,
                    spotifyTrack = SpotifyTrack(
                        title = track.title,
                        artist = track.artist.ifBlank { artistName },
                        album = release.title,
                        coverUrl = release.artworkUrl ?: track.artworkUrl,
                        durationMs = track.durationSeconds.takeIf { it > 0L }?.let { it * 1000L },
                        releaseYear = release.releaseYear ?: track.releaseYear,
                        trackNumber = num,
                        discNumber = track.discNumber
                    )
                )
            }
        }

        if (allJobs.isEmpty()) return
        prefs.saveFolders(rootFolders)
        DownloadQueueManager.enqueueAll(getApplication(), allJobs)
        _uiState.update {
            it.copy(
                folders = rootFolders,
                toastMessage = "Queued ${allJobs.size} tracks under $safeArtist/"
            )
        }
    }

    private fun scoreMatch(query: String, title: String, secondary: String): Int {
        val q = query.trim().lowercase()
        if (q.isBlank()) return 0
        val t = title.lowercase()
        val s = secondary.lowercase()
        val tokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
        var score = 0
        if (t == q) score += 120
        else if (t.startsWith(q)) score += 90
        else if (t.contains(q)) score += 70
        if (s.contains(q)) score += 20
        if (tokens.isNotEmpty()) {
            val titleHits = tokens.count { t.contains(it) }
            val secHits = tokens.count { s.contains(it) }
            if (titleHits == tokens.size) score += 45
            score += titleHits * 12 + secHits * 5
        }
        return score
    }

    fun openFormatPreview(
        url: String,
        initialTitle: String? = null,
        initialUploader: String? = null,
        initialThumb: String? = null,
        initialDurationSec: Long? = null
    ) {
        val defaultFormats = DownloadEngine.defaultSelectableFormats(initialDurationSec)
        val initialFmt = defaultFormats.firstOrNull { it.preset == _uiState.value.defaultPreset }
            ?: defaultFormats.firstOrNull()
        val optimisticPreview = MediaPreview(
            url = url,
            title = initialTitle?.takeIf { it.isNotBlank() } ?: "Loading media info…",
            uploader = initialUploader?.takeIf { it.isNotBlank() } ?: "YouTube / Web",
            thumbnailUrl = initialThumb,
            sourceType = if (url.contains("list=", true) || url.contains("playlist", true)) {
                MediaSourceType.PLAYLIST
            } else {
                MediaSourceType.VIDEO
            },
            isPlaylist = url.contains("list=", true) || url.contains("playlist", true),
            playlistCount = 0,
            durationSeconds = initialDurationSec,
            selectableFormats = defaultFormats
        )
        _uiState.update {
            it.copy(
                preview = optimisticPreview,
                previewLoading = true,
                selectedFormat = initialFmt,
                selectedPlaylistEntryIds = emptySet(),
                errorMessage = null,
                engineOutdatedPrompt = null
            )
        }

        viewModelScope.launch {
            DownloadEngine.analyzeUrl(url)
                .onSuccess { preview ->
                    pendingEngineRetry = null
                    if (_uiState.value.preview?.url != url) return@onSuccess
                    val curPreset = _uiState.value.selectedFormat?.preset ?: _uiState.value.defaultPreset
                    val matchedFmt = preview.selectableFormats.firstOrNull { it.preset == curPreset }
                        ?: preview.selectableFormats.firstOrNull()
                    _uiState.update {
                        it.copy(
                            preview = preview,
                            previewLoading = false,
                            selectedFormat = matchedFmt,
                            selectedPlaylistEntryIds = preview.playlistEntries.map { e -> e.id }.toSet(),
                            engineOutdatedPrompt = null
                        )
                    }
                }
                .onFailure { err ->
                    val info = DownloadEngine.classifyError(err)
                    if (info.likelyOutdated) {
                        val autoStarted = triggerAutoEngineRepairIfNeeded(info.message) {
                            openFormatPreview(url, initialTitle, initialUploader, initialThumb, initialDurationSec)
                        }
                        if (!autoStarted) {
                            _uiState.update {
                                it.copy(
                                    previewLoading = false,
                                    engineOutdatedPrompt = info.message,
                                    errorMessage = null
                                )
                            }
                        } else {
                            _uiState.update { it.copy(previewLoading = false) }
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                previewLoading = false,
                                // Keep the optimistic preview sheet usable with default presets if card metadata existed
                                errorMessage = if (initialTitle == null) info.message else null,
                                toastMessage = if (initialTitle != null) "Using fast download presets" else it.toastMessage
                            )
                        }
                    }
                }
        }
    }

    fun dismissPreview() {
        _uiState.update {
            it.copy(
                preview = null,
                previewLoading = false,
                selectedFormat = null,
                selectedPlaylistEntryIds = emptySet()
            )
        }
    }

    fun toggleYoutubeSelection(id: String) {
        _uiState.update { cur ->
            val next = cur.selectedYoutubeIds.toMutableSet()
            if (!next.add(id)) next.remove(id)
            cur.copy(selectedYoutubeIds = next)
        }
    }

    fun clearYoutubeSelection() {
        _uiState.update { it.copy(selectedYoutubeIds = emptySet()) }
    }

    fun selectAllSearchResults(
        tgIds: Set<String>,
        ytIds: Set<String>,
        catIds: Set<String> = emptySet()
    ) {
        _uiState.update {
            it.copy(
                selectedTelegramIds = tgIds,
                selectedYoutubeIds = ytIds,
                selectedCatalogTrackIds = catIds
            )
        }
    }

    fun clearAllSearchSelections() {
        _uiState.update {
            it.copy(
                selectedTelegramIds = emptySet(),
                selectedYoutubeIds = emptySet(),
                selectedCatalogTrackIds = emptySet()
            )
        }
    }

    fun quickDownloadYoutubeResult(
        res: SearchResult,
        preset: OutputPreset = _uiState.value.defaultPreset
    ) {
        val job = DownloadJob(
            id = "yt_${UUID.randomUUID()}",
            source = DownloadJobSource.YOUTUBE_LINK,
            title = res.title,
            urlOrRef = res.url,
            isVideo = preset.category == MediaCategory.VIDEO,
            preset = preset,
            targetFolderId = _uiState.value.currentFolderId,
            thumbnailUrl = res.thumbnailUrl
        )
        DownloadQueueManager.enqueueAll(getApplication(), listOf(job))
        _uiState.update {
            it.copy(toastMessage = "Queued ${preset.label} download")
        }
    }

    fun enqueueSingleYoutubeToPlaylist(
        res: SearchResult,
        playlistId: String,
        preset: OutputPreset = _uiState.value.defaultPreset
    ) {
        val job = DownloadJob(
            id = "yt_${UUID.randomUUID()}",
            source = DownloadJobSource.YOUTUBE_LINK,
            title = res.title,
            urlOrRef = res.url,
            isVideo = preset.category == MediaCategory.VIDEO,
            preset = preset,
            targetFolderId = _uiState.value.currentFolderId,
            targetPlaylistId = playlistId,
            thumbnailUrl = res.thumbnailUrl
        )
        DownloadQueueManager.enqueueAll(getApplication(), listOf(job))
        _uiState.update {
            it.copy(toastMessage = "Queued to playlist (${preset.label})")
        }
    }

    fun enqueueSingleTelegramToPlaylist(item: TelegramMediaResult, playlistId: String) {
        downloadTelegramResults(listOf(item), targetPlaylistId = playlistId)
    }

    fun shareSearchLink(title: String, link: String) {
        val ctx = getApplication<Application>()
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, title)
            putExtra(android.content.Intent.EXTRA_TEXT, "$title\n$link")
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            val chooser = android.content.Intent.createChooser(intent, "Share").apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(chooser)
        }.onFailure {
            _uiState.update { cur -> cur.copy(toastMessage = "Unable to open share sheet") }
        }
    }

    fun downloadSelectedYoutube(preset: OutputPreset = _uiState.value.defaultPreset) {
        val chosen = _uiState.value.webResults.filter { it.id in _uiState.value.selectedYoutubeIds }
        if (chosen.isEmpty()) return
        val isVideo = preset.category == MediaCategory.VIDEO
        val jobs = chosen.map { res ->
            DownloadJob(
                id = "yt_${UUID.randomUUID()}",
                source = DownloadJobSource.YOUTUBE_LINK,
                title = res.title,
                urlOrRef = res.url,
                isVideo = isVideo,
                preset = preset,
                targetFolderId = _uiState.value.currentFolderId,
                thumbnailUrl = res.thumbnailUrl
            )
        }
        DownloadQueueManager.enqueueAll(getApplication(), jobs)
        _uiState.update {
            it.copy(
                selectedYoutubeIds = emptySet(),
                toastMessage = "Queued ${jobs.size} YouTube download${if (jobs.size == 1) "" else "s"}"
            )
        }
    }

    fun selectFormat(option: MediaFormatOption) {
        _uiState.update { it.copy(selectedFormat = option) }
    }

    fun togglePlaylistEntrySelection(entryId: String) {
        _uiState.update { cur ->
            val next = cur.selectedPlaylistEntryIds.toMutableSet()
            if (!next.add(entryId)) next.remove(entryId)
            cur.copy(selectedPlaylistEntryIds = next)
        }
    }

    fun selectAllPlaylistEntries(selectAll: Boolean) {
        _uiState.update { cur ->
            cur.copy(
                selectedPlaylistEntryIds = if (selectAll) {
                    cur.preview?.playlistEntries?.map { it.id }?.toSet().orEmpty()
                } else {
                    emptySet()
                }
            )
        }
    }

    fun previewOnlineYoutube(
        url: String,
        title: String,
        audioOnly: Boolean,
        durationSec: Long?,
        thumbnailUrl: String? = null,
        cachedDirectUrl: String? = null
    ) {
        lastPreviewRetry = {
            previewOnlineYoutube(url, title, audioOnly, durationSec, thumbnailUrl, cachedDirectUrl = null)
        }
        viewModelScope.launch {
            val immediateUrl = cachedDirectUrl?.takeIf { it.startsWith("http") }
            if (immediateUrl != null) {
                val item = LibraryEntry.MediaFile(
                    id = "preview_${url.hashCode()}",
                    name = "$title.${if (audioOnly) "m4a" else "mp4"}",
                    lastModified = System.currentTimeMillis(),
                    extension = if (audioOnly) "m4a" else "mp4",
                    sizeBytes = 0L,
                    mimeType = if (audioOnly) "audio/mp4" else "video/mp4",
                    file = null,
                    contentUri = null,
                    durationSeconds = durationSec,
                    remoteStreamUrl = immediateUrl,
                    thumbnailUrl = thumbnailUrl,
                    isCloudOnly = true
                )
                playerController.playItem(item, listOf(item), isOnlinePreview = true)
                return@launch
            }

            playerController.startResolvingPreview()
            _uiState.update { it.copy(toastMessage = "Opening fast preview…") }
            var streamResult = DownloadEngine.resolveDirectStream(url, audioOnly)
            if (streamResult.isFailure && !audioOnly) {
                // Fallback to audio-only direct stream if muxed video preview has no source
                streamResult = DownloadEngine.resolveDirectStream(url, audioOnly = true)
            }
            if (streamResult.isFailure) {
                // One relaxed search fallback by title when URL extractor fails
                val cleanTitle = title.trim()
                if (cleanTitle.isNotBlank()) {
                    val alt = DownloadEngine.searchMedia(cleanTitle, limit = 1).getOrNull()?.firstOrNull()
                    if (alt != null && alt.url != url) {
                        streamResult = DownloadEngine.resolveDirectStream(alt.url, audioOnly = true)
                    }
                }
            }
            streamResult
                .onSuccess { streamUrl ->
                    val item = LibraryEntry.MediaFile(
                        id = "preview_${url.hashCode()}",
                        name = "$title.${if (audioOnly) "m4a" else "mp4"}",
                        lastModified = System.currentTimeMillis(),
                        extension = if (audioOnly) "m4a" else "mp4",
                        sizeBytes = 0L,
                        mimeType = if (audioOnly) "audio/mp4" else "video/mp4",
                        file = null,
                        contentUri = null,
                        durationSeconds = durationSec,
                        remoteStreamUrl = streamUrl,
                        thumbnailUrl = thumbnailUrl,
                        isCloudOnly = true
                    )
                    playerController.playItem(item, listOf(item), isOnlinePreview = true)
                }
                .onFailure { err ->
                    val info = DownloadEngine.classifyError(err)
                    playerController.showPlaybackError(info.message)
                    if (info.likelyOutdated) {
                        val autoStarted = triggerAutoEngineRepairIfNeeded(info.message) {
                            previewOnlineYoutube(url, title, audioOnly, durationSec, thumbnailUrl)
                        }
                        if (!autoStarted) {
                            _uiState.update { it.copy(engineOutdatedPrompt = info.message, errorMessage = null) }
                        }
                    } else {
                        _uiState.update { it.copy(errorMessage = info.message, toastMessage = info.message) }
                    }
                }
        }
    }

    fun enqueueFromPreview(targetFolderId: String? = null, targetPlaylistId: String? = null) {
        val preview = _uiState.value.preview ?: return
        val fmt = _uiState.value.selectedFormat
        val preset = fmt?.preset ?: _uiState.value.defaultPreset
        val isVideo = fmt?.isVideo ?: (preset.extension == "mp4")

        val isCollection = preview.playlistEntries.isNotEmpty() || preview.spotifyTracks.isNotEmpty()
        val sanitizedAlbum = MediaStorage.sanitizeFolderName(preview.title)

        // Confirmed behavior: YouTube playlists & albums auto-create/reuse a folder named after the playlist,
        // tag album = playlist name, and number files sequentially (01 - Title, 02 - Title, ...).
        val effectiveFolderId = if (isCollection) {
            val existing = _uiState.value.folders.firstOrNull {
                it.parentId == targetFolderId && it.name.equals(sanitizedAlbum, ignoreCase = true)
            }
            existing?.id ?: createFolder(sanitizedAlbum, targetFolderId)
        } else {
            targetFolderId
        }

        val jobs = when {
            preview.playlistEntries.isNotEmpty() -> {
                val chosen = preview.playlistEntries
                    .filter { it.id in _uiState.value.selectedPlaylistEntryIds }
                val total = chosen.size
                chosen.mapIndexed { idx, entry ->
                    val trackNum = idx + 1
                    val pad = if (total >= 100) 3 else 2
                    val numberedTitle = "${trackNum.toString().padStart(pad, '0')} - ${entry.title}"
                    DownloadJob(
                        id = "yt_${UUID.randomUUID()}",
                        source = DownloadJobSource.YOUTUBE_LINK,
                        title = numberedTitle,
                        urlOrRef = entry.url,
                        isVideo = isVideo,
                        preset = preset,
                        targetFolderId = effectiveFolderId,
                        targetPlaylistId = targetPlaylistId,
                        subfolderName = sanitizedAlbum,
                        albumName = preview.title.trim(),
                        playlistIndex = trackNum,
                        playlistTotal = total,
                        thumbnailUrl = entry.thumbnailUrl ?: preview.thumbnailUrl
                    )
                }
            }
            preview.spotifyTracks.isNotEmpty() -> {
                val total = preview.spotifyTracks.size
                preview.spotifyTracks.mapIndexed { idx, track ->
                    val trackNum = idx + 1
                    val pad = if (total >= 100) 3 else 2
                    val albumLabel = track.album.ifBlank { preview.title }
                    DownloadJob(
                        id = "sp_${UUID.randomUUID()}",
                        source = DownloadJobSource.YOUTUBE_LINK,
                        title = "${trackNum.toString().padStart(pad, '0')} - ${track.artist} - ${track.title}",
                        urlOrRef = preview.url,
                        isVideo = isVideo,
                        preset = preset,
                        targetFolderId = effectiveFolderId,
                        targetPlaylistId = targetPlaylistId,
                        subfolderName = MediaStorage.sanitizeFolderName(albumLabel),
                        albumName = albumLabel,
                        playlistIndex = trackNum,
                        playlistTotal = total,
                        thumbnailUrl = track.coverUrl ?: preview.thumbnailUrl,
                        spotifyTrack = track
                    )
                }
            }
            else -> listOf(
                DownloadJob(
                    id = "yt_${UUID.randomUUID()}",
                    source = DownloadJobSource.YOUTUBE_LINK,
                    title = preview.title,
                    urlOrRef = preview.url,
                    isVideo = isVideo,
                    preset = preset,
                    customFormatId = fmt?.formatId?.takeUnless { it.startsWith("preset_") },
                    targetFolderId = effectiveFolderId,
                    targetPlaylistId = targetPlaylistId,
                    thumbnailUrl = preview.thumbnailUrl
                )
            )
        }

        if (jobs.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Select at least one file to download.") }
            return
        }
        DownloadQueueManager.enqueueAll(getApplication(), jobs)
        _uiState.update {
            it.copy(
                preview = null,
                selectedFormat = null,
                selectedPlaylistEntryIds = emptySet(),
                toastMessage = if (isCollection) {
                    "Queued ${jobs.size} tracks in folder \"$sanitizedAlbum\""
                } else {
                    "Added to Downloads"
                }
            )
        }
    }

    // --- Telegram Multi-Account OTP Auth & Direct Actions ---

    fun submitPhone(phone: String) = viewModelScope.launch {
        _uiState.update { it.copy(authSubmitting = true, authSubmittingLabel = "Sending code…") }
        val res = TdLibManager.submitPhoneNumber(phone)
        if (res.isFailure) _uiState.update { it.copy(authSubmitting = false, authSubmittingLabel = null) }
    }
    fun submitOtp(code: String) = viewModelScope.launch {
        _uiState.update { it.copy(authSubmitting = true, authSubmittingLabel = "Verifying code…") }
        val res = TdLibManager.submitOtpCode(code)
        if (res.isFailure) _uiState.update { it.copy(authSubmitting = false, authSubmittingLabel = null) }
    }
    fun resendOtp() = viewModelScope.launch { TdLibManager.resendCode() }
    fun submitTwoFactor(password: String) = viewModelScope.launch {
        _uiState.update { it.copy(authSubmitting = true, authSubmittingLabel = "Unlocking…") }
        val res = TdLibManager.submitTwoFactorPassword(password)
        if (res.isFailure) _uiState.update { it.copy(authSubmitting = false, authSubmittingLabel = null) }
    }
    fun editPhone() = TdLibManager.editPhoneNumber()
    fun startAddAccount() = TdLibManager.startAddAccount()
    fun cancelAddAccount() = TdLibManager.cancelAddAccount()
    fun switchAccount(accountId: String) {
        TdLibManager.switchAccount(accountId)
        _uiState.update {
            it.copy(
                telegramResults = emptyList(),
                telegramSearchState = TelegramSearchState(),
                toastMessage = "Switched Telegram account"
            )
        }
    }
    fun signOutAccount(accountId: String) = viewModelScope.launch {
        TdLibManager.logOut(accountId)
        _uiState.update { it.copy(toastMessage = "Signed out of account") }
    }

    fun toggleTelegramSelection(id: String) {
        _uiState.update { cur ->
            val next = cur.selectedTelegramIds.toMutableSet()
            if (!next.add(id)) next.remove(id)
            cur.copy(selectedTelegramIds = next)
        }
    }

    fun streamTelegramResult(item: TelegramMediaResult) {
        val media = LibraryEntry.MediaFile(
            id = item.id,
            name = item.fileName,
            lastModified = item.dateEpochSeconds * 1000L,
            extension = item.extension,
            sizeBytes = item.sizeBytes,
            mimeType = item.mimeType,
            file = null,
            contentUri = null,
            durationSeconds = item.durationSeconds,
            thumbnailUrl = item.thumbnailLocalPath,
            miniThumbnailBase64 = item.miniThumbnailBase64,
            sourceChannelTitle = item.chatTitle,
            isCloudOnly = true,
            telegramRecord = TelegramIndexRecord(
                id = item.id,
                fileName = item.fileName,
                extension = item.extension,
                sizeBytes = item.sizeBytes,
                mimeType = item.mimeType,
                fileId = item.fileId,
                remoteFileId = item.remoteFileId,
                messageId = item.messageId,
                chatId = item.chatId,
                uploadedAt = item.dateEpochSeconds * 1000L,
                verified = true,
                durationSeconds = item.durationSeconds
            )
        )
        playerController.playItem(media, listOf(media), isOnlinePreview = true)
    }

    fun downloadTelegramResults(
        results: List<TelegramMediaResult>,
        targetFolderId: String? = _uiState.value.currentFolderId,
        targetPlaylistId: String? = null
    ) {
        val jobs = results.map { item ->
            DownloadJob(
                id = "tgd_${UUID.randomUUID()}",
                source = DownloadJobSource.TELEGRAM_MEDIA,
                title = item.title,
                urlOrRef = "tg:${item.chatId}:${item.messageId}",
                isVideo = item.isVideo,
                targetFolderId = targetFolderId,
                targetPlaylistId = targetPlaylistId,
                telegramChatId = item.chatId,
                telegramMessageId = item.messageId,
                telegramFileId = item.fileId,
                totalBytes = item.sizeBytes,
                fileName = item.fileName,
                mimeType = item.mimeType
            )
        }
        DownloadQueueManager.enqueueAll(getApplication(), jobs)
        _uiState.update {
            it.copy(
                selectedTelegramIds = emptySet(),
                toastMessage = if (jobs.size == 1) "Downloading from Telegram" else "Queued ${jobs.size} Telegram files"
            )
        }
    }

    // --- Downloads Tab Controls & Storage Links ---

    fun pauseJob(jobId: String) = DownloadQueueManager.pause(jobId)
    fun resumeJob(jobId: String) = DownloadQueueManager.resume(getApplication(), jobId)
    fun cancelJob(jobId: String) = DownloadQueueManager.cancel(jobId)
    fun retryJob(jobId: String) = DownloadQueueManager.retry(getApplication(), jobId)
    fun retryAllFailedJobs() = DownloadQueueManager.retryAllFailed(getApplication())
    fun removeDownloadJob(jobId: String) = DownloadQueueManager.removeJob(jobId)
    fun clearCompletedJobs() = DownloadQueueManager.clearCompleted()

    fun playDownloadedJob(job: DownloadJob) {
        val ext = (job.fileName ?: job.title).substringAfterLast('.', if (job.isVideo) "mp4" else "mp3").lowercase()
        val existingFile = job.localFilePath?.let { File(it) }?.takeIf { it.exists() }
        val existingUri = job.contentUri?.let { raw ->
            runCatching {
                val parsed = Uri.parse(raw)
                when (parsed.scheme) {
                    "content" -> {
                        val exists = runCatching {
                            getApplication<Application>().contentResolver.openAssetFileDescriptor(parsed, "r")?.use { true } ?: false
                        }.getOrDefault(false)
                        if (exists) parsed else null
                    }
                    "file" -> parsed.path?.let { File(it) }?.takeIf { it.exists() }?.let { parsed }
                    else -> null
                }
            }.getOrNull()
        }
        val hasLocal = existingFile != null || existingUri != null
        val cloudRec = if (job.telegramChatId != null && job.telegramMessageId != null) {
            prefs.getTelegramIndex().firstOrNull {
                it.chatId == job.telegramChatId && it.messageId == job.telegramMessageId
            }
        } else null

        if (!hasLocal && cloudRec == null) {
            _uiState.update { it.copy(toastMessage = "Local file was deleted. Re-download or open in Telegram.") }
            return
        }

        val media = LibraryEntry.MediaFile(
            id = if (!hasLocal && cloudRec != null) cloudRec.id else "dl_${job.id}",
            name = job.fileName ?: "${job.title}.$ext",
            lastModified = job.completedAt ?: job.createdAt,
            extension = ext,
            sizeBytes = job.totalBytes.takeIf { it > 0L } ?: cloudRec?.sizeBytes ?: 0L,
            mimeType = job.mimeType ?: cloudRec?.mimeType ?: MediaStorage.mimeTypeFor(ext),
            file = existingFile,
            contentUri = existingUri,
            telegramRecord = cloudRec,
            thumbnailUrl = job.thumbnailUrl,
            albumName = job.albumName,
            displayPath = if (hasLocal) job.displayPath else "TeleTube Cloud",
            sourceChannelTitle = job.cloudChannelTitle ?: "TeleTube Cloud",
            isCloudOnly = !hasLocal && cloudRec != null,
            isCachedLocally = hasLocal
        )
        playerController.playItem(media, listOf(media))
    }

    fun openDownloadedFile(job: DownloadJob) {
        val opened = MediaStorage.openFile(getApplication(), job.contentUri, job.mimeType, job.localFilePath)
        if (!opened) {
            _uiState.update { it.copy(toastMessage = "No app found to open this file.") }
        }
    }

    fun openDownloadsFolder() {
        val opened = MediaStorage.openDownloadsFolder(getApplication())
        if (!opened) {
            _uiState.update { it.copy(toastMessage = "Open your Files app → Downloads/TeleTube") }
        }
    }

    fun openFolderInSystemFiles(folderId: String?) {
        val trail = buildFolderPathTrail(folderId, _uiState.value.folders)
        val opened = MediaStorage.openFolder(getApplication(), trail)
        if (!opened) {
            val hint = trail?.let { "Downloads/TeleTube/$it" } ?: "Downloads/TeleTube"
            _uiState.update { it.copy(toastMessage = "Files stored in $hint") }
        }
    }

    fun openContainingFolder(item: LibraryEntry.MediaFile) {
        val dp = item.displayPath.orEmpty()
        val marker = "${MediaStorage.PUBLIC_FOLDER_NAME}/"
        val subFromDisplay = if (dp.contains(marker)) {
            dp.substringAfter(marker).substringBeforeLast('/', "").takeIf { it.isNotBlank() }
        } else {
            null
        }
        val folderTrail = subFromDisplay ?: buildFolderPathTrail(item.folderId, _uiState.value.folders)
        val opened = MediaStorage.openFolder(getApplication(), folderTrail)
        if (!opened) {
            val hint = folderTrail?.let { "Downloads/TeleTube/$it" } ?: "Downloads/TeleTube"
            _uiState.update { it.copy(toastMessage = "Files stored in $hint") }
        }
    }

    private fun buildFolderPathTrail(folderId: String?, folders: List<MediaFolder>): String? {
        if (folderId == null) return null
        val byId = folders.associateBy { it.id }
        val names = mutableListOf<String>()
        var cursor = folderId
        val visited = HashSet<String>()
        while (cursor != null && visited.add(cursor)) {
            val f = byId[cursor] ?: break
            names.add(0, MediaStorage.sanitizeFolderName(f.name))
            cursor = f.parentId
        }
        return names.takeIf { it.isNotEmpty() }?.joinToString("/")
    }

    fun renameFolder(folderId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        val updated = prefs.getFolders().map {
            if (it.id == folderId) it.copy(name = trimmed) else it
        }
        prefs.saveFolders(updated)
        _uiState.update { it.copy(folders = updated, toastMessage = "Folder renamed to \"$trimmed\"") }
    }

    fun uploadFolderToCloud(folderId: String) {
        val items = _uiState.value.allItems.filter {
            it.folderId == folderId && (!it.isCloudOnly || it.file != null || it.contentUri != null)
        }
        if (items.isEmpty()) {
            _uiState.update { it.copy(toastMessage = "No local files in this folder to sync.") }
            return
        }
        uploadItemsToCloud(items.map { it.id }.toSet())
    }

    fun moveItemsToFolder(itemIds: Set<String>, targetFolderId: String?) {
        if (itemIds.isEmpty()) return
        itemIds.forEach { prefs.setItemFolder(it, targetFolderId) }
        refreshLibrary()
        val label = _uiState.value.folders.firstOrNull { it.id == targetFolderId }?.name ?: "Root"
        _uiState.update { it.copy(toastMessage = "Moved ${itemIds.size} item${if (itemIds.size == 1) "" else "s"} to $label") }
    }

    fun addTracksToPlaylist(playlistId: String, itemIds: Set<String>) {
        if (itemIds.isEmpty()) return
        val updated = prefs.getPlaylists().map { p ->
            if (p.id == playlistId) {
                val merged = (p.trackIds + itemIds.filterNot { p.trackIds.contains(it) })
                p.copy(trackIds = merged, updatedAt = System.currentTimeMillis())
            } else {
                p
            }
        }
        prefs.savePlaylists(updated)
        val plName = updated.firstOrNull { it.id == playlistId }?.name ?: "playlist"
        _uiState.update { it.copy(playlists = updated, toastMessage = "Added ${itemIds.size} track${if (itemIds.size == 1) "" else "s"} to $plName") }
    }

    fun uploadItemsToCloud(itemIds: Set<String>) {
        val items = _uiState.value.allItems.filter { it.id in itemIds }
        var queued = 0
        items.forEach { item ->
            if (item.file != null || item.contentUri != null || item.telegramRecord != null) {
                uploadItemToSavedMessages(item)
                queued++
            }
        }
        if (queued > 0) {
            val channelTitle = prefs.getCloudChannelTitle()
            _uiState.update { it.copy(toastMessage = "Queued $queued file${if (queued == 1) "" else "s"} for $channelTitle") }
        }
    }

    fun shareMediaItems(itemIds: Set<String>) {
        val items = _uiState.value.allItems.filter { it.id in itemIds }
        val sharedCount = MediaStorage.shareItems(getApplication(), items)
        if (sharedCount == 0) {
            _uiState.update { it.copy(toastMessage = "Selected items are Cloud-only. Download or play to cache first.") }
        }
    }

    fun deleteMediaItemsWithScope(itemIds: Set<String>, scope: DeleteScope) {
        val targets = _uiState.value.allItems.filter { it.id in itemIds }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                targets.forEach { item ->
                    val tgRec = item.telegramRecord
                    when (scope) {
                        DeleteScope.LOCAL -> MediaStorage.deleteLocalOnly(getApplication(), item)
                        DeleteScope.CLOUD -> {
                            if (tgRec != null && tgRec.messageId != 0L) {
                                TdLibManager.deleteCloudMessage(tgRec.chatId, tgRec.messageId)
                            }
                            MediaStorage.deleteCloudIndexOnly(getApplication(), item)
                        }
                        DeleteScope.BOTH -> {
                            MediaStorage.deleteLocalOnly(getApplication(), item)
                            if (tgRec != null && tgRec.messageId != 0L) {
                                TdLibManager.deleteCloudMessage(tgRec.chatId, tgRec.messageId)
                            }
                            MediaStorage.deleteCloudIndexOnly(getApplication(), item)
                            prefs.deleteItemMeta(item.id)
                        }
                    }
                }
            }
            targets.forEach { item ->
                val tgRec = item.telegramRecord
                if (scope == DeleteScope.BOTH || (scope == DeleteScope.LOCAL && tgRec == null) || (scope == DeleteScope.CLOUD && item.isCloudOnly)) {
                    playerController.removeItemFromState(item.id)
                }
            }
            refreshLibrary()
            _uiState.update { it.copy(toastMessage = "Deleted ${targets.size} item${if (targets.size == 1) "" else "s"}") }
        }
    }

    fun copyJobPath(job: DownloadJob) {
        val path = job.displayPath ?: job.localFilePath ?: job.fileName ?: "Downloads/TeleTube"
        MediaStorage.copyStoragePath(getApplication(), path)
        _uiState.update { it.copy(toastMessage = "Copied path: $path") }
    }

    fun shareDownloadedFile(job: DownloadJob) {
        MediaStorage.shareUri(getApplication(), job.contentUri, job.mimeType, job.title, job.localFilePath)
    }

    // --- Video Fullscreen / PiP ---

    fun setVideoFullscreen(fullscreen: Boolean) = playerController.setFullscreen(fullscreen)
    fun setInPipMode(inPip: Boolean) = playerController.setInPipMode(inPip)

    // --- Library Organizer ---

    fun setLibraryViewMode(mode: LibraryViewMode) {
        _uiState.update { it.copy(libraryViewMode = mode) }
    }

    fun setLibraryMediaFilter(filter: LibraryMediaFilter) {
        prefs.setLibraryMediaFilter(filter)
        _uiState.update { it.copy(libraryMediaFilter = filter) }
    }

    fun openFolder(folderId: String?) {
        _uiState.update { it.copy(currentFolderId = folderId) }
    }

    fun openPlaylist(playlistId: String?) {
        _uiState.update { it.copy(activePlaylistId = playlistId) }
    }

    fun navigateBackInLibrary(): Boolean {
        val state = _uiState.value
        if (state.libraryViewMode == LibraryViewMode.PLAYLISTS && state.activePlaylistId != null) {
            _uiState.update { it.copy(activePlaylistId = null) }
            return true
        }
        if (state.libraryViewMode == LibraryViewMode.FOLDERS && state.currentFolderId != null) {
            val current = state.folders.firstOrNull { it.id == state.currentFolderId }
            _uiState.update { it.copy(currentFolderId = current?.parentId) }
            return true
        }
        return false
    }

    fun onLibrarySearchChanged(query: String) {
        _uiState.update { it.copy(librarySearchQuery = query) }
    }

    fun setFolderSortMode(folderId: String?, mode: FolderSortMode) {
        if (folderId == null) {
            _uiState.update { it.copy(rootSortMode = mode) }
        } else {
            val updated = prefs.getFolders().map {
                if (it.id == folderId) it.copy(sortMode = mode) else it
            }
            prefs.saveFolders(updated)
            _uiState.update { it.copy(folders = updated) }
        }
    }

    fun createFolder(name: String, parentId: String? = _uiState.value.currentFolderId): String? {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return null
        val id = "fld_${UUID.randomUUID().toString().take(8)}"
        val folder = MediaFolder(id = id, name = trimmed, parentId = parentId)
        val updated = prefs.getFolders() + folder
        prefs.saveFolders(updated)
        _uiState.update { it.copy(folders = updated, toastMessage = "Folder \"$trimmed\" created") }
        return id
    }

    fun deleteFolder(folderId: String) {
        val folders = prefs.getFolders()
        val target = folders.firstOrNull { it.id == folderId } ?: return
        val updatedFolders = folders
            .filterNot { it.id == folderId }
            .map { if (it.parentId == folderId) it.copy(parentId = target.parentId) else it }
        prefs.saveFolders(updatedFolders)
        _uiState.value.allItems.filter { it.folderId == folderId }.forEach {
            prefs.setItemFolder(it.id, target.parentId)
        }
        refreshLibrary()
        _uiState.update {
            it.copy(
                currentFolderId = if (it.currentFolderId == folderId) target.parentId else it.currentFolderId,
                toastMessage = "Folder removed"
            )
        }
    }

    fun moveItemToFolder(itemId: String, targetFolderId: String?) {
        prefs.setItemFolder(itemId, targetFolderId)
        refreshLibrary()
        val label = _uiState.value.folders.firstOrNull { it.id == targetFolderId }?.name ?: "Root"
        _uiState.update { it.copy(toastMessage = "Moved to $label") }
    }

    fun reorderItemsInFolder(folderId: String?, orderedIds: List<String>) {
        if (folderId == null) {
            prefs.setRootManualOrder(orderedIds)
            _uiState.update { it.copy(rootManualOrder = orderedIds, rootSortMode = FolderSortMode.MANUAL) }
        } else {
            val updated = prefs.getFolders().map {
                if (it.id == folderId) it.copy(manualItemOrder = orderedIds, sortMode = FolderSortMode.MANUAL) else it
            }
            prefs.saveFolders(updated)
            _uiState.update { it.copy(folders = updated) }
        }
    }

    fun createPlaylist(name: String): String? {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return null
        val id = "pl_${UUID.randomUUID().toString().take(8)}"
        val playlist = CustomPlaylist(id = id, name = trimmed)
        val updated = listOf(playlist) + prefs.getPlaylists()
        prefs.savePlaylists(updated)
        _uiState.update { it.copy(playlists = updated, toastMessage = "Playlist \"$trimmed\" created") }
        return id
    }

    fun deletePlaylist(playlistId: String) {
        val updated = prefs.getPlaylists().filterNot { it.id == playlistId }
        prefs.savePlaylists(updated)
        _uiState.update {
            it.copy(
                playlists = updated,
                activePlaylistId = if (it.activePlaylistId == playlistId) null else it.activePlaylistId
            )
        }
    }

    fun addTrackToPlaylist(playlistId: String, itemId: String) {
        val updated = prefs.getPlaylists().map { p ->
            if (p.id == playlistId && !p.trackIds.contains(itemId)) {
                p.copy(trackIds = p.trackIds + itemId, updatedAt = System.currentTimeMillis())
            } else {
                p
            }
        }
        prefs.savePlaylists(updated)
        val plName = updated.firstOrNull { it.id == playlistId }?.name ?: "playlist"
        _uiState.update { it.copy(playlists = updated, toastMessage = "Added to $plName") }
    }

    fun removeTrackFromPlaylist(playlistId: String, itemId: String) {
        val updated = prefs.getPlaylists().map { p ->
            if (p.id == playlistId) {
                p.copy(trackIds = p.trackIds.filterNot { id -> id == itemId }, updatedAt = System.currentTimeMillis())
            } else {
                p
            }
        }
        prefs.savePlaylists(updated)
        _uiState.update { it.copy(playlists = updated) }
    }

    fun reorderPlaylistTracks(playlistId: String, fromIndex: Int, toIndex: Int) {
        val updated = prefs.getPlaylists().map { p ->
            if (p.id == playlistId && fromIndex in p.trackIds.indices && toIndex in p.trackIds.indices) {
                val mutable = p.trackIds.toMutableList()
                val moved = mutable.removeAt(fromIndex)
                mutable.add(toIndex, moved)
                p.copy(trackIds = mutable, updatedAt = System.currentTimeMillis())
            } else {
                p
            }
        }
        prefs.savePlaylists(updated)
        _uiState.update { it.copy(playlists = updated) }
    }

    fun openCloudChannel() {
        viewModelScope.launch {
            val info = TdLibManager.cloudChannel.value ?: TdLibManager.ensureCloudChannel()
            if (info == null) {
                _uiState.update { it.copy(toastMessage = "Sign in to Telegram to open TeleTube Cloud.") }
                return@launch
            }
            val opened = TdLibManager.openTelegramMessage(getApplication(), info.chatId, 0L)
            if (!opened) {
                _uiState.update { it.copy(toastMessage = "Install Telegram to open ${info.title}.") }
            }
        }
    }

    fun reconnectCloudChannel() {
        viewModelScope.launch {
            val info = TdLibManager.ensureCloudChannel(forceRefresh = true)
            _uiState.update {
                it.copy(
                    toastMessage = if (info != null) "Connected to ${info.title}"
                    else "Unable to connect TeleTube Cloud. Check Telegram login."
                )
            }
        }
    }

    fun openJobInTelegram(job: DownloadJob) {
        val chatId = job.telegramChatId ?: return
        val msgId = job.telegramMessageId ?: 0L
        val opened = TdLibManager.openTelegramMessage(getApplication(), chatId, msgId)
        if (!opened) {
            _uiState.update { it.copy(toastMessage = "Install Telegram to open this post.") }
        }
    }

    fun openItemInTelegram(item: LibraryEntry.MediaFile) {
        val rec = item.telegramRecord ?: return
        val opened = TdLibManager.openTelegramMessage(getApplication(), rec.chatId, rec.messageId)
        if (!opened) {
            _uiState.update { it.copy(toastMessage = "Install Telegram to open this post.") }
        }
    }

    fun uploadItemToSavedMessages(item: LibraryEntry.MediaFile) {
        val local = item.file ?: item.contentUri?.let { uri ->
            MediaStorage.materializeToTempFile(
                getApplication(),
                MediaStorage.ExportedMedia(
                    fileName = item.name,
                    displayPath = item.displayPath ?: item.name,
                    mimeType = item.mimeType,
                    sizeBytes = item.sizeBytes,
                    contentUri = uri,
                    localFile = null
                )
            )
        }
        val tgRec = item.telegramRecord
        if (local == null && tgRec == null) return

        val channelTitle = prefs.getCloudChannelTitle()
        val job = DownloadJob(
            id = "up_${UUID.randomUUID()}",
            source = DownloadJobSource.TELEGRAM_UPLOAD,
            title = item.name.substringBeforeLast('.'),
            urlOrRef = item.displayPath ?: local?.absolutePath ?: "tg:${tgRec?.chatId}:${tgRec?.messageId}",
            isVideo = item.isVideo,
            targetFolderId = item.folderId,
            telegramChatId = tgRec?.chatId,
            telegramMessageId = tgRec?.messageId,
            cloudChannelTitle = channelTitle,
            localFilePath = local?.absolutePath,
            contentUri = item.contentUri?.toString(),
            displayPath = item.displayPath,
            mimeType = item.mimeType,
            fileName = item.name,
            totalBytes = item.sizeBytes,
            statusLine = "Queued for $channelTitle…"
        )
        DownloadQueueManager.enqueue(getApplication(), job)
        _uiState.update { it.copy(toastMessage = "Queued for $channelTitle…") }
    }

    fun importLocalFileToLibrary(uri: Uri, uploadToCloud: Boolean) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val imported = withContext(Dispatchers.IO) {
                val resolver = app.contentResolver
                val mime = resolver.getType(uri) ?: "audio/mpeg"
                var displayName: String? = null
                runCatching {
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) displayName = cursor.getString(idx)
                        }
                    }
                }
                val fallbackExt = when {
                    mime.contains("video", ignoreCase = true) -> "mp4"
                    mime.contains("flac", ignoreCase = true) -> "flac"
                    mime.contains("ogg", ignoreCase = true) || mime.contains("opus", ignoreCase = true) -> "opus"
                    mime.contains("wav", ignoreCase = true) -> "wav"
                    mime.contains("m4a", ignoreCase = true) || mime.contains("mp4", ignoreCase = true) -> "m4a"
                    else -> "mp3"
                }
                val rawName = displayName?.takeIf { it.isNotBlank() }
                    ?: "Imported_${System.currentTimeMillis()}.$fallbackExt"
                val safeName = rawName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
                val finalName = if (safeName.contains('.')) safeName else "$safeName.$fallbackExt"

                val staging = MediaStorage.createStagingDir(app)
                val temp = File(staging, finalName)
                val copied = runCatching {
                    resolver.openInputStream(uri)?.use { inp ->
                        temp.outputStream().use { out -> inp.copyTo(out, bufferSize = 256 * 1024) }
                    } != null && temp.exists() && temp.length() > 0L
                }.getOrDefault(false)
                if (!copied) {
                    runCatching { staging.deleteRecursively() }
                    return@withContext null
                }

                val currentFolderName = _uiState.value.currentFolderId?.let { id ->
                    _uiState.value.folders.firstOrNull { it.id == id }?.name
                }
                val exported = MediaStorage.exportStagingFiles(app, staging, currentFolderName).firstOrNull()
                val uploadStage = if (uploadToCloud) {
                    MediaStorage.stageFileForUpload(app, temp, exported?.fileName ?: finalName)
                } else {
                    null
                }
                runCatching { staging.deleteRecursively() }
                exported?.let { Triple(it, uploadStage, mime) }
            }

            if (imported == null) {
                _uiState.update { it.copy(toastMessage = "Couldn't read that file. Pick an audio or video file.") }
                return@launch
            }

            val (exported, uploadStage, mime) = imported
            val targetFolderId = _uiState.value.currentFolderId
            if (targetFolderId != null) {
                prefs.setItemFolder("local_${exported.fileName}", targetFolderId)
            }

            if (uploadToCloud && uploadStage != null) {
                val channelTitle = prefs.getCloudChannelTitle()
                val isVideo = exported.mimeType.startsWith("video/") || mime.startsWith("video/")
                val job = DownloadJob(
                    id = "up_${UUID.randomUUID()}",
                    source = DownloadJobSource.TELEGRAM_UPLOAD,
                    title = exported.fileName.substringBeforeLast('.'),
                    urlOrRef = exported.displayPath,
                    isVideo = isVideo,
                    targetFolderId = targetFolderId,
                    cloudChannelTitle = channelTitle,
                    localFilePath = uploadStage.absolutePath,
                    contentUri = exported.contentUri.toString(),
                    displayPath = exported.displayPath,
                    mimeType = exported.mimeType,
                    fileName = exported.fileName,
                    totalBytes = exported.sizeBytes,
                    statusLine = "Queued for $channelTitle…"
                )
                DownloadQueueManager.enqueue(app, job)
                _uiState.update { it.copy(toastMessage = "Added ${exported.fileName} & queued for $channelTitle") }
            } else {
                _uiState.update { it.copy(toastMessage = "Added ${exported.fileName} to Library") }
            }
            refreshLibrary()
        }
    }

    fun importLocalFolderToLibrary(treeUri: Uri, uploadToCloud: Boolean = false) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            _uiState.update { it.copy(toastMessage = "Scanning folder…") }
            val currentParentId = _uiState.value.currentFolderId
            val outcome = withContext(Dispatchers.IO) {
                val scan = MediaStorage.scanDocumentTreeMedia(app, treeUri)
                if (scan.files.isEmpty()) {
                    return@withContext scan.rootFolderName to 0
                }
                val foldersMutable = prefs.getFolders().toMutableList()
                fun ensureLinkedFolder(name: String, parentId: String?): String {
                    val existing = foldersMutable.firstOrNull {
                        it.parentId == parentId && it.name.equals(name, ignoreCase = true)
                    }
                    if (existing != null) return existing.id
                    val created = MediaFolder(
                        id = "fld_${UUID.randomUUID().toString().take(8)}",
                        name = name,
                        parentId = parentId
                    )
                    foldersMutable += created
                    return created.id
                }

                val rootFolderId = ensureLinkedFolder(scan.rootFolderName, currentParentId)
                val parentChain = buildFolderPathTrail(currentParentId, foldersMutable)
                val rootSubpath = listOfNotNull(parentChain, scan.rootFolderName).joinToString("/")

                var importedCount = 0
                scan.files.forEach { entry ->
                    val ext = entry.name.substringAfterLast('.', "").lowercase()
                        .ifBlank { if (entry.mimeType.startsWith("video/")) "mp4" else "mp3" }
                    val safeName = entry.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
                    val finalName = if (safeName.contains('.')) safeName else "$safeName.$ext"

                    var targetFolderId = rootFolderId
                    if (entry.relativeSubpath.isNotBlank()) {
                        entry.relativeSubpath.split('/').filter { it.isNotBlank() }.forEach { seg ->
                            targetFolderId = ensureLinkedFolder(seg, targetFolderId)
                        }
                    }
                    val targetSubpath = if (entry.relativeSubpath.isNotBlank()) {
                        "$rootSubpath/${entry.relativeSubpath}"
                    } else {
                        rootSubpath
                    }

                    val staging = MediaStorage.createStagingDir(app)
                    val temp = File(staging, finalName)
                    val copied = runCatching {
                        app.contentResolver.openInputStream(entry.uri)?.use { inp ->
                            temp.outputStream().use { out -> inp.copyTo(out, bufferSize = 256 * 1024) }
                        } != null && temp.exists() && temp.length() > 0L
                    }.getOrDefault(false)

                    if (copied) {
                        val exported = MediaStorage.exportStagingFiles(app, staging, targetSubpath).firstOrNull()
                        if (exported != null) {
                            prefs.setItemFolder("local_${exported.fileName}", targetFolderId)
                            importedCount++
                            if (uploadToCloud) {
                                val uploadStage = MediaStorage.stageFileForUpload(app, temp, exported.fileName)
                                if (uploadStage != null) {
                                    val channelTitle = prefs.getCloudChannelTitle()
                                    val job = DownloadJob(
                                        id = "up_${UUID.randomUUID()}",
                                        source = DownloadJobSource.TELEGRAM_UPLOAD,
                                        title = exported.fileName.substringBeforeLast('.'),
                                        urlOrRef = exported.displayPath,
                                        isVideo = exported.mimeType.startsWith("video/"),
                                        targetFolderId = targetFolderId,
                                        cloudChannelTitle = channelTitle,
                                        localFilePath = uploadStage.absolutePath,
                                        contentUri = exported.contentUri.toString(),
                                        displayPath = exported.displayPath,
                                        mimeType = exported.mimeType,
                                        fileName = exported.fileName,
                                        totalBytes = exported.sizeBytes,
                                        statusLine = "Queued for $channelTitle…"
                                    )
                                    DownloadQueueManager.enqueue(app, job)
                                }
                            }
                        }
                    }
                    runCatching { staging.deleteRecursively() }
                }

                prefs.saveFolders(foldersMutable)
                scan.rootFolderName to importedCount
            }

            val (folderName, count) = outcome
            refreshLibrary()
            _uiState.update {
                it.copy(
                    toastMessage = if (count > 0) {
                        "Imported $count file${if (count == 1) "" else "s"} into \"$folderName\""
                    } else {
                        "No supported audio or video files found in \"$folderName\""
                    }
                )
            }
        }
    }

    fun openMediaFile(item: LibraryEntry.MediaFile) {
        if (item.file == null && item.contentUri == null && item.isCloudOnly) {
            playerController.playItem(item, listOf(item))
            _uiState.update { it.copy(toastMessage = "Opening Cloud file in TeleTube Player…") }
            return
        }
        val opened = MediaStorage.openFile(
            getApplication(),
            item.contentUri?.toString(),
            item.mimeType,
            item.file?.absolutePath
        )
        if (!opened) {
            playerController.playItem(item, listOf(item))
            _uiState.update { it.copy(toastMessage = "No external app found — opened in TeleTube Player") }
        }
    }

    fun copyMediaPath(item: LibraryEntry.MediaFile) {
        val path = item.displayPath ?: item.file?.absolutePath ?: item.name
        MediaStorage.copyStoragePath(getApplication(), path)
        _uiState.update { it.copy(toastMessage = "Copied path: $path") }
    }

    fun renameMediaItem(item: LibraryEntry.MediaFile, newBaseName: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                MediaStorage.renameItem(getApplication(), item, newBaseName)
            }
            result.onSuccess { updated ->
                DownloadQueueManager.updateItemRenameInHistory(
                    oldFileName = item.name,
                    newFileName = updated.name,
                    newDisplayPath = updated.displayPath ?: updated.name
                )
                playerController.updateItemAfterRename(item.id, updated)
                refreshLibrary()
                _uiState.update { it.copy(toastMessage = "Renamed to ${updated.name}") }
            }.onFailure { err ->
                _uiState.update { it.copy(toastMessage = err.message ?: "Unable to rename file.") }
            }
        }
    }

    fun deleteMediaItemWithScope(item: LibraryEntry.MediaFile, scope: DeleteScope) {
        viewModelScope.launch {
            val tgRec = item.telegramRecord
            var message = "Deleted ${item.name}"
            withContext(Dispatchers.IO) {
                when (scope) {
                    DeleteScope.LOCAL -> {
                        MediaStorage.deleteLocalOnly(getApplication(), item)
                        message = "Deleted local copy of ${item.name}"
                    }
                    DeleteScope.CLOUD -> {
                        if (tgRec != null && tgRec.messageId != 0L) {
                            TdLibManager.deleteCloudMessage(tgRec.chatId, tgRec.messageId)
                        }
                        MediaStorage.deleteCloudIndexOnly(getApplication(), item)
                        message = "Deleted ${item.name} from Telegram Cloud"
                    }
                    DeleteScope.BOTH -> {
                        MediaStorage.deleteLocalOnly(getApplication(), item)
                        if (tgRec != null && tgRec.messageId != 0L) {
                            TdLibManager.deleteCloudMessage(tgRec.chatId, tgRec.messageId)
                        }
                        MediaStorage.deleteCloudIndexOnly(getApplication(), item)
                        prefs.deleteItemMeta(item.id)
                        message = "Deleted ${item.name} from device and Telegram Cloud"
                    }
                }
            }
            if (scope == DeleteScope.BOTH || (scope == DeleteScope.LOCAL && tgRec == null) || (scope == DeleteScope.CLOUD && item.isCloudOnly)) {
                playerController.removeItemFromState(item.id)
            }
            refreshLibrary()
            _uiState.update { it.copy(toastMessage = message) }
        }
    }

    fun deleteMediaItem(item: LibraryEntry.MediaFile) {
        deleteMediaItemWithScope(item, DeleteScope.BOTH)
    }

    fun shareMediaItem(item: LibraryEntry.MediaFile) {
        MediaStorage.shareItem(getApplication(), item)
    }

    // --- Settings ---

    fun setDefaultPreset(preset: OutputPreset) {
        prefs.setDefaultPreset(preset)
        _uiState.update { it.copy(defaultPreset = preset) }
    }

    fun setAutoUploadToSavedMessages(enabled: Boolean) {
        prefs.setAutoUploadToSavedMessages(enabled)
        _uiState.update { it.copy(autoUploadToSavedMessages = enabled) }
    }

    fun setRetentionPolicy(policy: LocalRetentionPolicy) {
        prefs.setRetentionPolicy(policy)
        _uiState.update { it.copy(retentionPolicy = policy) }
    }

    fun refreshPlaybackCacheUsage() {
        viewModelScope.launch {
            val used = PlaybackCacheManager.getCacheUsageBytes(getApplication())
            _uiState.update { it.copy(playbackCacheUsedBytes = used) }
        }
    }

    fun setPlaybackCacheLimitMb(limitMb: Int) {
        prefs.setPlaybackCacheLimitMb(limitMb)
        _uiState.update { it.copy(playbackCacheLimitMb = limitMb) }
        viewModelScope.launch {
            val protected = buildSet {
                val cur = playerController.state.value.currentItem
                cur?.file?.absolutePath?.let(::add)
                cur?.telegramRecord?.cachedLocalPath?.let(::add)
            }
            val remaining = PlaybackCacheManager.enforceLimit(getApplication(), limitMb, protected)
            val label = if (limitMb >= 1024) "${limitMb / 1024} GB" else "$limitMb MB"
            _uiState.update {
                it.copy(
                    playbackCacheUsedBytes = remaining,
                    toastMessage = "Playback cache limit set to $label"
                )
            }
        }
    }

    fun clearPlaybackCache() {
        viewModelScope.launch {
            val protected = buildSet {
                val cur = playerController.state.value.currentItem
                cur?.file?.absolutePath?.let(::add)
                cur?.telegramRecord?.cachedLocalPath?.let(::add)
            }
            val remaining = PlaybackCacheManager.clearAll(getApplication(), protected)
            _uiState.update {
                it.copy(
                    playbackCacheUsedBytes = remaining,
                    toastMessage = "Cleared temporary playback cache"
                )
            }
        }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        prefs.setWifiOnlyDownloads(enabled)
        _uiState.update { it.copy(wifiOnlyDownloads = enabled) }
    }

    fun setMaxConcurrentDownloads(count: Int) {
        prefs.setMaxConcurrentDownloads(count)
        _uiState.update { it.copy(maxConcurrentDownloads = count) }
    }

    fun setThemePreference(theme: ThemePreference) {
        prefs.setThemePreference(theme)
        _uiState.update { it.copy(themePreference = theme) }
    }

    fun updateExtractorEngine() {
        updateExtractorEngineInternal(retryPending = false, silent = false)
    }

    fun updateExtractorEngineAndRetry() {
        updateExtractorEngineInternal(retryPending = true, silent = false)
    }

    private fun updateExtractorEngineInternal(retryPending: Boolean, silent: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    engineUpdateState = EngineUpdateState.UPDATING,
                    engineUpdateMessage = "Checking & repairing extraction engines…",
                    engineComponents = buildDefaultEngineComponents(
                        prefs.getLastEngineVersion(),
                        EngineHealthStatus.UPDATING
                    )
                )
            }
            val (status, msg) = DownloadEngine.updateEngine(getApplication())
            val refreshedState = DownloadEngine.initialize(getApplication())
            val succeeded = status == EngineUpdateState.UPDATED ||
                status == EngineUpdateState.ALREADY_UP_TO_DATE
            val liveVer = (refreshedState as? EngineState.Ready)?.ytdlpVersion ?: prefs.getLastEngineVersion()
            if (succeeded) {
                prefs.setLastEngineCheckAt(System.currentTimeMillis())
                if (liveVer.isNotBlank()) prefs.setLastEngineVersion(liveVer)
            }
            val healthStatus = when (status) {
                EngineUpdateState.UPDATED -> EngineHealthStatus.UPDATED
                EngineUpdateState.ALREADY_UP_TO_DATE -> EngineHealthStatus.CURRENT
                else -> EngineHealthStatus.REPAIRING
            }
            _uiState.update {
                it.copy(
                    engineState = refreshedState,
                    engineUpdateState = status,
                    engineUpdateMessage = msg,
                    engineComponents = buildDefaultEngineComponents(liveVer, healthStatus),
                    engineOutdatedPrompt = if (succeeded) null else it.engineOutdatedPrompt,
                    toastMessage = if (silent && succeeded) it.toastMessage else msg
                )
            }
            if (retryPending && succeeded) {
                val action = pendingEngineRetry
                pendingEngineRetry = null
                action?.invoke()
            }
        }
    }

    fun checkForAppUpdateOnResume() {
        if (BuildConfig.UPDATE_MANIFEST_URL.isBlank()) return
        val cur = _uiState.value.appUpdateState
        if (cur is AppUpdateState.Downloading || cur is AppUpdateState.Verifying || cur is AppUpdateState.Checking) {
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastResumeUpdateCheckMs < 5 * 60 * 1000L) return
        lastResumeUpdateCheckMs = now
        checkForAppUpdate(silent = true)
    }

    fun checkForAppUpdate(silent: Boolean = false) {
        val cur = _uiState.value.appUpdateState
        if (cur is AppUpdateState.Downloading || cur is AppUpdateState.Verifying) {
            return
        }
        viewModelScope.launch {
            if (!silent) {
                lastResumeUpdateCheckMs = System.currentTimeMillis()
                _uiState.update { it.copy(appUpdateState = AppUpdateState.Checking) }
            }
            val result = AppUpdateChecker.checkForUpdate()
            if (result is AppUpdateState.UpdateAvailable) {
                val info = result.info
                if (info.versionCode > prefs.getLastNotifiedUpdateCode()) {
                    AppUpdateNotifier.notifyUpdateAvailable(getApplication(), info)
                    prefs.setLastNotifiedUpdateCode(info.versionCode)
                }
                _uiState.update {
                    it.copy(
                        appUpdateState = result,
                        pendingMandatoryUpdate = info
                    )
                }
                return@launch
            }
            if (result is AppUpdateState.UpToDate) {
                AppUpdateNotifier.clearUpdateNotification(getApplication())
                _uiState.update {
                    it.copy(
                        appUpdateState = if (silent) it.appUpdateState else result,
                        pendingMandatoryUpdate = null
                    )
                }
                return@launch
            }
            if (silent) return@launch
            _uiState.update { it.copy(appUpdateState = result) }
        }
    }

    fun downloadAndInstallAppUpdate() {
        val info = when (val cur = _uiState.value.appUpdateState) {
            is AppUpdateState.UpdateAvailable -> cur.info
            is AppUpdateState.ReadyToInstall -> cur.info
            is AppUpdateState.PermissionRequired -> cur.info
            is AppUpdateState.Error -> _uiState.value.pendingMandatoryUpdate
            else -> _uiState.value.pendingMandatoryUpdate
        } ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    pendingMandatoryUpdate = info,
                    appUpdateState = AppUpdateState.Downloading(
                        info = info,
                        progressPercent = 0f,
                        bytesDownloaded = 0L,
                        totalBytes = info.sizeBytes
                    )
                )
            }
            val result = AppUpdateChecker.downloadAndVerifyApk(getApplication(), info) { pct, downloaded, total ->
                _uiState.update {
                    it.copy(
                        appUpdateState = if (pct >= 100f && total > 0L) {
                            AppUpdateState.Verifying(info)
                        } else {
                            AppUpdateState.Downloading(info, pct, downloaded, total)
                        }
                    )
                }
            }
            result.onSuccess { apkFile ->
                when (AppUpdateChecker.installApk(getApplication(), apkFile)) {
                    AppUpdateChecker.InstallResult.LAUNCHED -> {
                        _uiState.update {
                            it.copy(
                                pendingMandatoryUpdate = info,
                                appUpdateState = AppUpdateState.ReadyToInstall(info, apkFile.absolutePath),
                                toastMessage = "Opening installer for v${info.versionName}…"
                            )
                        }
                    }
                    AppUpdateChecker.InstallResult.ALREADY_INSTALLED -> {
                        AppUpdateNotifier.clearUpdateNotification(getApplication())
                        _uiState.update {
                            it.copy(
                                pendingMandatoryUpdate = null,
                                appUpdateState = AppUpdateState.UpToDate(BuildConfig.VERSION_NAME),
                                toastMessage = "TeleTube is already up to date."
                            )
                        }
                    }
                    AppUpdateChecker.InstallResult.PERMISSION_REQUIRED -> {
                        _uiState.update {
                            it.copy(
                                pendingMandatoryUpdate = info,
                                appUpdateState = AppUpdateState.PermissionRequired(info, apkFile.absolutePath),
                                toastMessage = "Allow \"Install unknown apps\" for TeleTube."
                            )
                        }
                    }
                    AppUpdateChecker.InstallResult.FAILED -> {
                        _uiState.update {
                            it.copy(
                                pendingMandatoryUpdate = info,
                                appUpdateState = AppUpdateState.Error("Failed to launch APK installer.")
                            )
                        }
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        pendingMandatoryUpdate = info,
                        appUpdateState = AppUpdateState.Error(err.message ?: "Update download failed.")
                    )
                }
            }
        }
    }

    fun installPendingApk() {
        val (info, apkPath) = when (val cur = _uiState.value.appUpdateState) {
            is AppUpdateState.ReadyToInstall -> cur.info to cur.apkPath
            is AppUpdateState.PermissionRequired -> cur.info to cur.apkPath
            else -> return
        }
        when (AppUpdateChecker.installApk(getApplication(), File(apkPath))) {
            AppUpdateChecker.InstallResult.LAUNCHED -> {
                _uiState.update {
                    it.copy(
                        pendingMandatoryUpdate = info,
                        appUpdateState = AppUpdateState.ReadyToInstall(info, apkPath),
                        toastMessage = "Opening installer for v${info.versionName}…"
                    )
                }
            }
            AppUpdateChecker.InstallResult.ALREADY_INSTALLED -> {
                AppUpdateNotifier.clearUpdateNotification(getApplication())
                _uiState.update {
                    it.copy(
                        pendingMandatoryUpdate = null,
                        appUpdateState = AppUpdateState.UpToDate(BuildConfig.VERSION_NAME),
                        toastMessage = "TeleTube is already up to date."
                    )
                }
            }
            AppUpdateChecker.InstallResult.PERMISSION_REQUIRED -> {
                _uiState.update {
                    it.copy(
                        pendingMandatoryUpdate = info,
                        appUpdateState = AppUpdateState.PermissionRequired(info, apkPath),
                        toastMessage = "Enable \"Install unknown apps\" first."
                    )
                }
            }
            AppUpdateChecker.InstallResult.FAILED -> {
                _uiState.update {
                    it.copy(
                        pendingMandatoryUpdate = info,
                        appUpdateState = AppUpdateState.Error("Downloaded APK is missing. Tap Retry Update to download again.")
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, toastMessage = null) }
    }

    private fun isUrl(text: String): Boolean =
        DownloadEngine.extractWebMediaUrl(text) != null

    private fun extractTelegramHandleFromInput(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("@") && !trimmed.contains(' ')) {
            return trimmed.removePrefix("@").trim().takeIf { it.length >= 3 }
        }
        val match = Regex(
            "(?:https?://)?(?:www\\.)?(?:t\\.me|telegram\\.me)/(?:s/)?([A-Za-z0-9_]{3,})(?:[/?#].*)?",
            RegexOption.IGNORE_CASE
        ).find(trimmed) ?: return null
        val handle = match.groupValues[1]
        if (handle.equals("c", ignoreCase = true) ||
            handle.equals("joinchat", ignoreCase = true) ||
            handle.startsWith("+")
        ) {
            return null
        }
        return handle
    }

    override fun onCleared() {
        playerController.release()
        super.onCleared()
    }
}
