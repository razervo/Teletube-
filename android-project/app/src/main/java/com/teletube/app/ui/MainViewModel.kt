package com.teletube.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.engine.AppUpdateChecker
import com.teletube.app.engine.DownloadEngine
import com.teletube.app.engine.DownloadQueueManager
import com.teletube.app.engine.TdLibManager
import com.teletube.app.model.AppUpdateState
import com.teletube.app.model.CustomPlaylist
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobSource
import com.teletube.app.model.EngineState
import com.teletube.app.model.EngineUpdateState
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.LibraryViewMode
import com.teletube.app.model.LocalRetentionPolicy
import com.teletube.app.model.MediaFolder
import com.teletube.app.model.MediaFormatOption
import com.teletube.app.model.MediaPreview
import com.teletube.app.model.OutputPreset
import com.teletube.app.model.PlaybackUiState
import com.teletube.app.model.SearchResult
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.model.TelegramIndexRecord
import com.teletube.app.model.TelegramMediaFilter
import com.teletube.app.model.TelegramMediaResult
import com.teletube.app.model.TelegramSearchScope
import com.teletube.app.model.ThemePreference
import com.teletube.app.player.TeleTubePlayerController
import com.teletube.app.storage.MediaStorage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class MainUiState(
    val engineState: EngineState = EngineState.Initializing,
    val engineUpdateState: EngineUpdateState = EngineUpdateState.IDLE,
    val engineUpdateMessage: String? = null,
    // Single Unified Omnibox (Direct song/video name search + auto-detect links)
    val query: String = "",
    val isSearching: Boolean = false,
    val savedResults: List<LibraryEntry.MediaFile> = emptyList(),
    val telegramResults: List<TelegramMediaResult> = emptyList(),
    val webResults: List<SearchResult> = emptyList(),
    val selectedTelegramIds: Set<String> = emptySet(),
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
    // Settings
    val autoUploadToSavedMessages: Boolean = false,
    val retentionPolicy: LocalRetentionPolicy = LocalRetentionPolicy.KEEP_LOCAL,
    val wifiOnlyDownloads: Boolean = false,
    val maxConcurrentDownloads: Int = 2,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val appUpdateState: AppUpdateState = AppUpdateState.Idle
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = TeleTubePreferences(application)
    val playerController = TeleTubePlayerController(application)
    private var searchJob: Job? = null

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
            rootManualOrder = prefs.getRootManualOrder()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val telegramAuthState: StateFlow<TelegramAuthState> = TdLibManager.authState
    val downloadJobs: StateFlow<List<DownloadJob>> = DownloadQueueManager.jobs
    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    init {
        TdLibManager.initialize(application)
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
        refreshLibrary()
    }

    fun refreshLibrary() {
        val items = MediaStorage.loadAllMediaItems(getApplication())
        _uiState.update {
            it.copy(
                allItems = items,
                folders = prefs.getFolders(),
                playlists = prefs.getPlaylists(),
                rootManualOrder = prefs.getRootManualOrder()
            )
        }
    }

    // --- Unified Auto-Detect & Direct Song/Video Name Search ---

    fun onQueryChanged(value: String) {
        _uiState.update { it.copy(query = value, errorMessage = null) }
        searchJob?.cancel()
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
            _uiState.update {
                it.copy(
                    isSearching = false,
                    savedResults = emptyList(),
                    telegramResults = emptyList(),
                    webResults = emptyList()
                )
            }
            return
        }
        if (isUrl(trimmed)) return // wait for explicit submit/paste trigger to open preview sheet
        searchJob = viewModelScope.launch {
            delay(320L)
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

    private suspend fun runUnifiedSearch(query: String) {
        val qLower = query.lowercase()
        val localMatches = _uiState.value.allItems.filter {
            it.name.lowercase().contains(qLower) || it.tags.any { t -> t.lowercase().contains(qLower) }
        }
        _uiState.update {
            it.copy(
                isSearching = true,
                savedResults = localMatches,
                errorMessage = null
            )
        }

        // Query Telegram (Saved + chats + global MP3/video) and Web (YouTube) simultaneously
        val tgDeferred = viewModelScope.launch {
            if (telegramAuthState.value is TelegramAuthState.Ready) {
                val personal = TdLibManager.searchMedia(
                    query = query,
                    filter = TelegramMediaFilter.ALL,
                    scopeMode = TelegramSearchScope.MY_CHATS_AND_SAVED,
                    limit = 10
                ).getOrDefault(emptyList())
                val global = TdLibManager.searchMedia(
                    query = query,
                    filter = TelegramMediaFilter.ALL,
                    scopeMode = TelegramSearchScope.GLOBAL,
                    limit = 10
                ).getOrDefault(emptyList())
                val merged = (personal + global).distinctBy { "${it.chatId}:${it.messageId}" }
                _uiState.update { it.copy(telegramResults = merged) }
            }
        }

        val webDeferred = viewModelScope.launch {
            DownloadEngine.searchMedia(query, limit = 6)
                .onSuccess { list -> _uiState.update { it.copy(webResults = list) } }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }

        tgDeferred.join()
        webDeferred.join()
        _uiState.update { it.copy(isSearching = false) }
    }

    fun openFormatPreview(url: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, errorMessage = null) }
            DownloadEngine.analyzeUrl(url)
                .onSuccess { preview ->
                    val defaultFmt = preview.selectableFormats.firstOrNull {
                        it.preset == _uiState.value.defaultPreset
                    } ?: preview.selectableFormats.firstOrNull()
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            preview = preview,
                            selectedFormat = defaultFmt,
                            selectedPlaylistEntryIds = preview.playlistEntries.map { e -> e.id }.toSet()
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isSearching = false, errorMessage = err.message ?: "Unable to load details.") }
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

    fun previewOnlineYoutube(url: String, title: String, audioOnly: Boolean, durationSec: Long?) {
        viewModelScope.launch {
            _uiState.update { it.copy(toastMessage = "Opening online preview…") }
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
                        isCloudOnly = true
                    )
                    playerController.playItem(item, listOf(item), isOnlinePreview = true)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Unable to stream preview.") }
                }
        }
    }

    fun enqueueFromPreview(targetFolderId: String? = null, targetPlaylistId: String? = null) {
        val preview = _uiState.value.preview ?: return
        val fmt = _uiState.value.selectedFormat
        val preset = fmt?.preset ?: _uiState.value.defaultPreset
        val isVideo = fmt?.isVideo ?: (preset.extension == "mp4")

        val jobs = when {
            preview.playlistEntries.isNotEmpty() -> {
                preview.playlistEntries
                    .filter { it.id in _uiState.value.selectedPlaylistEntryIds }
                    .map { entry ->
                        DownloadJob(
                            id = "yt_${UUID.randomUUID()}",
                            source = DownloadJobSource.YOUTUBE_LINK,
                            title = entry.title,
                            urlOrRef = entry.url,
                            isVideo = isVideo,
                            preset = preset,
                            targetFolderId = targetFolderId,
                            targetPlaylistId = targetPlaylistId
                        )
                    }
            }
            preview.spotifyTracks.isNotEmpty() -> {
                preview.spotifyTracks.map { track ->
                    DownloadJob(
                        id = "sp_${UUID.randomUUID()}",
                        source = DownloadJobSource.YOUTUBE_LINK,
                        title = "${track.artist} - ${track.title}",
                        urlOrRef = preview.url,
                        isVideo = isVideo,
                        preset = preset,
                        targetFolderId = targetFolderId,
                        targetPlaylistId = targetPlaylistId,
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
                    targetFolderId = targetFolderId,
                    targetPlaylistId = targetPlaylistId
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
                toastMessage = if (jobs.size == 1) "Added to background queue" else "Queued ${jobs.size} files"
            )
        }
    }

    // --- Telegram OTP Auth & Direct Actions ---

    fun submitPhone(phone: String) = viewModelScope.launch { TdLibManager.submitPhoneNumber(phone) }
    fun submitOtp(code: String) = viewModelScope.launch { TdLibManager.submitOtpCode(code) }
    fun resendOtp() = viewModelScope.launch { TdLibManager.resendCode() }
    fun submitTwoFactor(password: String) = viewModelScope.launch { TdLibManager.submitTwoFactorPassword(password) }
    fun editPhone() = TdLibManager.editPhoneNumber()
    fun signOutTelegram() = viewModelScope.launch { TdLibManager.logOut() }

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
                telegramFileId = item.fileId
            )
        }
        DownloadQueueManager.enqueueAll(getApplication(), jobs)
        _uiState.update {
            it.copy(
                selectedTelegramIds = emptySet(),
                toastMessage = if (jobs.size == 1) "Downloading from Telegram" else "Queued ${jobs.size} files"
            )
        }
    }

    // --- Queue Controls ---

    fun pauseJob(jobId: String) = DownloadQueueManager.pause(jobId)
    fun resumeJob(jobId: String) = DownloadQueueManager.resume(getApplication(), jobId)
    fun cancelJob(jobId: String) = DownloadQueueManager.cancel(jobId)
    fun retryJob(jobId: String) = DownloadQueueManager.retry(getApplication(), jobId)
    fun clearCompletedJobs() = DownloadQueueManager.clearCompleted()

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

    fun createFolder(name: String, parentId: String? = _uiState.value.currentFolderId) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val folder = MediaFolder(
            id = "fld_${UUID.randomUUID().toString().take(8)}",
            name = trimmed,
            parentId = parentId
        )
        val updated = prefs.getFolders() + folder
        prefs.saveFolders(updated)
        _uiState.update { it.copy(folders = updated, toastMessage = "Folder \"$trimmed\" created") }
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
        _uiState.update { it.copy(toastMessage = "Moved item") }
    }

    fun reorderItemsInFolder(folderId: String?, orderedIds: List<String>) {
        if (folderId == null) {
            prefs.setRootManualOrder(orderedIds)
            _uiState.update { it.copy(rootManualOrder = orderedIds) }
        } else {
            val updated = prefs.getFolders().map {
                if (it.id == folderId) it.copy(manualItemOrder = orderedIds) else it
            }
            prefs.saveFolders(updated)
            _uiState.update { it.copy(folders = updated) }
        }
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val playlist = CustomPlaylist(
            id = "pl_${UUID.randomUUID().toString().take(8)}",
            name = trimmed
        )
        val updated = listOf(playlist) + prefs.getPlaylists()
        prefs.savePlaylists(updated)
        _uiState.update { it.copy(playlists = updated, toastMessage = "Playlist \"$trimmed\" created") }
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
        _uiState.update { it.copy(playlists = updated, toastMessage = "Added to playlist") }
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

    fun uploadItemToSavedMessages(item: LibraryEntry.MediaFile) {
        val local = item.file ?: return
        val job = DownloadJob(
            id = "up_${UUID.randomUUID()}",
            source = DownloadJobSource.TELEGRAM_UPLOAD,
            title = item.name.substringBeforeLast('.'),
            urlOrRef = local.absolutePath,
            isVideo = item.isVideo,
            targetFolderId = item.folderId,
            localFilePath = local.absolutePath,
            statusLine = "Queued for Saved Messages…"
        )
        DownloadQueueManager.enqueue(getApplication(), job)
        _uiState.update { it.copy(toastMessage = "Syncing to Saved Messages") }
    }

    fun deleteMediaItem(item: LibraryEntry.MediaFile) {
        MediaStorage.deleteItem(getApplication(), item)
        refreshLibrary()
        _uiState.update { it.copy(toastMessage = "Deleted ${item.name}") }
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
        viewModelScope.launch {
            _uiState.update { it.copy(engineUpdateState = EngineUpdateState.UPDATING) }
            val (status, msg) = DownloadEngine.updateEngine(getApplication())
            _uiState.update { it.copy(engineUpdateState = status, engineUpdateMessage = msg) }
        }
    }

    fun checkForAppUpdate() {
        viewModelScope.launch {
            _uiState.update { it.copy(appUpdateState = AppUpdateState.Checking) }
            _uiState.update { it.copy(appUpdateState = AppUpdateChecker.checkForUpdate()) }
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
