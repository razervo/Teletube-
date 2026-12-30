package com.teletube.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.teletube.app.BuildConfig
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.engine.AppUpdateChecker
import com.teletube.app.engine.AppUpdateNotifier
import com.teletube.app.engine.DownloadEngine
import com.teletube.app.engine.DownloadQueueManager
import com.teletube.app.engine.TdLibManager
import com.teletube.app.model.AppUpdateInfo
import com.teletube.app.model.AppUpdateState
import com.teletube.app.model.CustomPlaylist
import com.teletube.app.model.DeleteScope
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobSource
import com.teletube.app.model.EngineState
import com.teletube.app.model.EngineUpdateState
import com.teletube.app.model.FolderSortMode
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.LibraryViewMode
import com.teletube.app.model.LocalRetentionPolicy
import com.teletube.app.model.MediaFolder
import com.teletube.app.model.MediaFormatOption
import com.teletube.app.model.MediaPreview
import com.teletube.app.model.OutputPreset
import com.teletube.app.model.PlaybackUiState
import com.teletube.app.model.SearchResult
import com.teletube.app.model.TelegramAccountRecord
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.model.TelegramCloudChannelInfo
import com.teletube.app.model.TelegramIndexRecord
import com.teletube.app.model.TelegramMediaFilter
import com.teletube.app.model.TelegramMediaResult
import com.teletube.app.model.TelegramSearchState
import com.teletube.app.model.ThemePreference
import com.teletube.app.model.UnifiedSearchEntry
import com.teletube.app.model.UnifiedSearchFilter
import com.teletube.app.player.TeleTubePlayerController
import com.teletube.app.storage.MediaStorage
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
    val isSearching: Boolean = false,
    val savedResults: List<LibraryEntry.MediaFile> = emptyList(),
    val telegramResults: List<TelegramMediaResult> = emptyList(),
    val telegramSearchState: TelegramSearchState = TelegramSearchState(),
    val webResults: List<SearchResult> = emptyList(),
    val rankedResults: List<UnifiedSearchEntry> = emptyList(),
    val selectedTelegramIds: Set<String> = emptySet(),
    val authSubmitting: Boolean = false,
    val authSubmittingLabel: String? = null,
    val errorMessage: String? = null,
    val toastMessage: String? = null,
    // Preview & File Selection Sheet
    val preview: MediaPreview? = null,
    val selectedFormat: MediaFormatOption? = null,
    val selectedPlaylistEntryIds: Set<String> = emptySet(),
    val defaultPreset: OutputPreset = OutputPreset.AUDIO_MP3_320,
    // Library Organizer
    val libraryViewMode: LibraryViewMode = LibraryViewMode.FOLDERS,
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
    val wifiOnlyDownloads: Boolean = false,
    val maxConcurrentDownloads: Int = 2,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val appUpdateState: AppUpdateState = AppUpdateState.Idle,
    val pendingMandatoryUpdate: AppUpdateInfo? = null,
    val buildSigningKind: AppUpdateChecker.BuildSigningKind = AppUpdateChecker.BuildSigningKind.UNKNOWN
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = TeleTubePreferences(application)
    val playerController = TeleTubePlayerController(application)
    private var searchJob: Job? = null
    private var pendingEngineRetry: (() -> Unit)? = null
    private var lastResumeUpdateCheckMs: Long = 0L

    private val _uiState = MutableStateFlow(
        MainUiState(
            defaultPreset = prefs.getDefaultPreset(),
            autoUploadToSavedMessages = prefs.getAutoUploadToSavedMessages(),
            retentionPolicy = prefs.getRetentionPolicy(),
            wifiOnlyDownloads = prefs.getWifiOnlyDownloads(),
            maxConcurrentDownloads = prefs.getMaxConcurrentDownloads(),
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
    val playbackState: StateFlow<PlaybackUiState> = playerController.state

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
            TdLibManager.authState.collect {
                _uiState.update { cur ->
                    if (cur.authSubmitting) cur.copy(authSubmitting = false, authSubmittingLabel = null) else cur
                }
            }
        }
        if (BuildConfig.UPDATE_MANIFEST_URL.isNotBlank()) {
            lastResumeUpdateCheckMs = System.currentTimeMillis()
            checkForAppUpdate(silent = true)
        }
        refreshLibrary()
    }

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
            _uiState.update {
                it.copy(
                    allItems = items,
                    folders = folders,
                    playlists = playlists,
                    rootManualOrder = rootOrder
                )
            }
        }
    }

    private data class LibrarySnapshot(
        val items: List<LibraryEntry.MediaFile>,
        val folders: List<MediaFolder>,
        val playlists: List<CustomPlaylist>,
        val rootOrder: List<String>
    )

    // --- Unified Auto-Detect & 3-Tier Telegram + Web Search ---

    fun onSearchFilterSelected(filter: UnifiedSearchFilter) {
        _uiState.update { it.copy(searchFilter = filter) }
    }

    fun onQueryChanged(value: String) {
        _uiState.update { it.copy(query = value, errorMessage = null) }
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
                    rankedResults = emptyList()
                )
            }
            return
        }
        if (isUrl(trimmed)) return
        searchJob = viewModelScope.launch {
            delay(280L)
            runUnifiedSearch(trimmed)
        }
    }

    fun submitOmnibox() {
        val trimmed = _uiState.value.query.trim()
        if (trimmed.isBlank()) return
        searchJob?.cancel()
        if (isUrl(trimmed)) {
            openFormatPreview(trimmed)
        } else {
            viewModelScope.launch { runUnifiedSearch(trimmed) }
        }
    }

    fun retryTelegramSearch() {
        val trimmed = _uiState.value.query.trim()
        if (trimmed.isBlank() || isUrl(trimmed)) return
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
                    rankedResults = buildRankedFeed(trimmed, cur.savedResults, resultState.results, cur.webResults)
                )
            }
            hydrateTelegramThumbnails(trimmed, resultState.results)
        }
    }

    fun loadMoreTelegramSearch() {
        val cur = _uiState.value
        val trimmed = cur.query.trim()
        if (trimmed.isBlank() || isUrl(trimmed) || cur.telegramSearchState.isLoadingMore) return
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
                    rankedResults = buildRankedFeed(trimmed, st.savedResults, resultState.results, st.webResults),
                    toastMessage = if (addedCount > 0) "Loaded $addedCount more Telegram match${if (addedCount == 1) "" else "es"}"
                    else "No additional Telegram matches found"
                )
            }
            hydrateTelegramThumbnails(trimmed, resultState.results)
        }
    }

    private suspend fun runUnifiedSearch(query: String) {
        val qLower = query.lowercase()
        val localMatches = _uiState.value.allItems.filter {
            scoreMatch(query, it.name.substringBeforeLast('.'), it.sourceChannelTitle.orEmpty() + " " + it.tags.joinToString(" ")) > 0 ||
                it.name.lowercase().contains(qLower)
        }
        _uiState.update { cur ->
            cur.copy(
                isSearching = true,
                savedResults = localMatches,
                rankedResults = buildRankedFeed(query, localMatches, emptyList(), emptyList()),
                telegramSearchState = TelegramSearchState(isLoading = true),
                errorMessage = null,
                engineOutdatedPrompt = null
            )
        }

        val tgDeferred = viewModelScope.launch {
            val resultState = TdLibManager.searchAllSources(
                query = query,
                filter = TelegramMediaFilter.ALL,
                limitPerSource = 30,
                page = 1,
                existingResults = emptyList()
            )
            if (_uiState.value.query.trim().equals(query, ignoreCase = true)) {
                _uiState.update { cur ->
                    cur.copy(
                        telegramSearchState = resultState,
                        telegramResults = resultState.results,
                        rankedResults = buildRankedFeed(query, cur.savedResults, resultState.results, cur.webResults)
                    )
                }
                hydrateTelegramThumbnails(query, resultState.results)
            }
        }

        val webDeferred = viewModelScope.launch {
            DownloadEngine.searchMedia(query, limit = 10)
                .onSuccess { list ->
                    pendingEngineRetry = null
                    if (_uiState.value.query.trim().equals(query, ignoreCase = true)) {
                        _uiState.update { cur ->
                            cur.copy(
                                webResults = list,
                                rankedResults = buildRankedFeed(query, cur.savedResults, cur.telegramResults, list),
                                engineOutdatedPrompt = null
                            )
                        }
                    }
                }
                .onFailure { err ->
                    val info = DownloadEngine.classifyError(err)
                    if (info.likelyOutdated) {
                        pendingEngineRetry = {
                            viewModelScope.launch { runUnifiedSearch(query) }
                        }
                        _uiState.update {
                            it.copy(
                                engineOutdatedPrompt = info.message,
                                errorMessage = null
                            )
                        }
                    } else if (!err.message.orEmpty().contains("cancel", ignoreCase = true)) {
                        _uiState.update { it.copy(errorMessage = info.message) }
                    }
                }
        }

        tgDeferred.join()
        webDeferred.join()
        if (_uiState.value.query.trim().equals(query, ignoreCase = true)) {
            _uiState.update { it.copy(isSearching = false) }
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
                        rankedResults = buildRankedFeed(query, cur.savedResults, updatedTg, cur.webResults)
                    )
                }
            }
        }
    }

    private fun buildRankedFeed(
        query: String,
        saved: List<LibraryEntry.MediaFile>,
        telegram: List<TelegramMediaResult>,
        youtube: List<SearchResult>
    ): List<UnifiedSearchEntry> {
        val merged = mutableListOf<UnifiedSearchEntry>()
        saved.forEach { item ->
            val base = scoreMatch(query, item.name.substringBeforeLast('.'), "${item.albumName.orEmpty()} ${item.sourceChannelTitle.orEmpty()}")
            merged += UnifiedSearchEntry.SavedItem("saved_${item.id}", base + 8, item)
        }
        telegram.forEach { tg ->
            val base = scoreMatch(query, tg.title, "${tg.performerOrChannel} ${tg.chatTitle}")
            val bonus = if (tg.isInSavedMessages) 10 else if (!tg.isDocumentMedia) 4 else 0
            merged += UnifiedSearchEntry.TelegramItem("tg_${tg.id}", base + bonus, tg)
        }
        youtube.forEach { yt ->
            val base = scoreMatch(query, yt.title, yt.channel)
            merged += UnifiedSearchEntry.YoutubeItem("web_${yt.id}", base + 3, yt)
        }
        return merged.sortedByDescending { it.score }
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

    fun openFormatPreview(url: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, errorMessage = null, engineOutdatedPrompt = null) }
            DownloadEngine.analyzeUrl(url)
                .onSuccess { preview ->
                    pendingEngineRetry = null
                    val defaultFmt = preview.selectableFormats.firstOrNull {
                        it.preset == _uiState.value.defaultPreset
                    } ?: preview.selectableFormats.firstOrNull()
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            preview = preview,
                            selectedFormat = defaultFmt,
                            selectedPlaylistEntryIds = preview.playlistEntries.map { e -> e.id }.toSet(),
                            engineOutdatedPrompt = null
                        )
                    }
                }
                .onFailure { err ->
                    val info = DownloadEngine.classifyError(err)
                    if (info.likelyOutdated) {
                        pendingEngineRetry = { openFormatPreview(url) }
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                engineOutdatedPrompt = info.message,
                                errorMessage = null
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                errorMessage = info.message
                            )
                        }
                    }
                }
        }
    }

    fun dismissPreview() {
        _uiState.update { it.copy(preview = null, selectedFormat = null, selectedPlaylistEntryIds = emptySet()) }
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

            _uiState.update { it.copy(toastMessage = "Opening fast preview…") }
            DownloadEngine.resolveDirectStream(url, audioOnly)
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
                    if (info.likelyOutdated) {
                        pendingEngineRetry = {
                            previewOnlineYoutube(url, title, audioOnly, durationSec, thumbnailUrl)
                        }
                        _uiState.update { it.copy(engineOutdatedPrompt = info.message, errorMessage = null) }
                    } else {
                        _uiState.update { it.copy(errorMessage = info.message) }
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
    fun removeDownloadJob(jobId: String) = DownloadQueueManager.removeJob(jobId)
    fun clearCompletedJobs() = DownloadQueueManager.clearCompleted()

    fun playDownloadedJob(job: DownloadJob) {
        val ext = (job.fileName ?: job.title).substringAfterLast('.', if (job.isVideo) "mp4" else "mp3").lowercase()
        val media = LibraryEntry.MediaFile(
            id = "dl_${job.id}",
            name = job.fileName ?: "${job.title}.$ext",
            lastModified = job.completedAt ?: job.createdAt,
            extension = ext,
            sizeBytes = job.totalBytes,
            mimeType = job.mimeType ?: MediaStorage.mimeTypeFor(ext),
            file = job.localFilePath?.let { File(it) }?.takeIf { it.exists() },
            contentUri = job.contentUri?.let { Uri.parse(it) },
            thumbnailUrl = job.thumbnailUrl,
            displayPath = job.displayPath,
            isCloudOnly = false,
            isCachedLocally = true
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

    fun openFolder(folderId: String?) {
        _uiState.update { it.copy(currentFolderId = folderId) }
    }

    fun openPlaylist(playlistId: String?) {
        _uiState.update { it.copy(activePlaylistId = playlistId) }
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

    fun openMediaFile(item: LibraryEntry.MediaFile) {
        val opened = MediaStorage.openFile(
            getApplication(),
            item.contentUri?.toString(),
            item.mimeType,
            item.file?.absolutePath
        )
        if (!opened) _uiState.update { it.copy(toastMessage = "No app found to open this file.") }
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
        updateExtractorEngineInternal(retryPending = false)
    }

    fun updateExtractorEngineAndRetry() {
        updateExtractorEngineInternal(retryPending = true)
    }

    private fun updateExtractorEngineInternal(retryPending: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    engineUpdateState = EngineUpdateState.UPDATING,
                    engineUpdateMessage = "Updating extraction engine…"
                )
            }
            val (status, msg) = DownloadEngine.updateEngine(getApplication())
            val refreshedState = DownloadEngine.initialize(getApplication())
            val succeeded = status == EngineUpdateState.UPDATED ||
                status == EngineUpdateState.ALREADY_UP_TO_DATE
            _uiState.update {
                it.copy(
                    engineState = refreshedState,
                    engineUpdateState = status,
                    engineUpdateMessage = msg,
                    engineOutdatedPrompt = if (succeeded) null else it.engineOutdatedPrompt,
                    toastMessage = msg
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
        text.startsWith("http://", true) || text.startsWith("https://", true)

    override fun onCleared() {
        playerController.release()
        super.onCleared()
    }
}
