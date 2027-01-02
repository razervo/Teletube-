package com.teletube.app

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.teletube.app.engine.AppUpdateChecker
import com.teletube.app.engine.AppUpdateNotifier
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.SearchSegment
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.ui.MainViewModel
import com.teletube.app.ui.components.MandatoryUpdateDialog
import com.teletube.app.ui.screens.AuthGateScreen
import com.teletube.app.ui.screens.ConverterScreen
import com.teletube.app.ui.screens.DownloadsScreen
import com.teletube.app.ui.screens.LibraryScreen
import com.teletube.app.ui.screens.MiniPlayerBar
import com.teletube.app.ui.screens.PlayerTabScreen
import com.teletube.app.ui.screens.SettingsScreen
import com.teletube.app.ui.theme.TeleTubeTheme

private enum class AppDestination(val label: String) {
    SEARCH("Search"),
    LIBRARY("Library"),
    PLAYER("Player"),
    SETTINGS("Settings")
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        AppUpdateNotifier.ensureChannel(this)
        handleSharedUrl(intent)
        handleUpdateNotificationIntent(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val telegramAuth by viewModel.telegramAuthState.collectAsState()
            val accounts by viewModel.telegramAccounts.collectAsState()
            val activeAccountId by viewModel.activeAccountId.collectAsState()
            val isAddingAccount by viewModel.isAddingAccount.collectAsState()
            val cloudChannel by viewModel.cloudChannel.collectAsState()
            val downloadJobs by viewModel.downloadJobs.collectAsState()
            val transferTelemetry by viewModel.transferTelemetry.collectAsState()
            val playbackState by viewModel.playbackState.collectAsState()

            var currentTab by remember { mutableStateOf(AppDestination.SEARCH) }
            var searchSegment by remember { mutableStateOf(SearchSegment.DISCOVER) }
            val tabHistory = remember { mutableStateListOf<AppDestination>() }
            val navigateToTab: (AppDestination) -> Unit = { target ->
                if (currentTab != target) {
                    tabHistory.removeAll { it == currentTab }
                    tabHistory.add(currentTab)
                    if (tabHistory.size > 8) tabHistory.removeAt(0)
                    currentTab = target
                }
            }
            val snackbarHostState = remember { SnackbarHostState() }
            val haptic = LocalHapticFeedback.current
            val addLocalFileLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) viewModel.importLocalFileToLibrary(uri, uploadToCloud = false)
            }
            val uploadLocalFileLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) viewModel.importLocalFileToLibrary(uri, uploadToCloud = true)
            }
            val addLocalFolderLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocumentTree()
            ) { uri ->
                if (uri != null) viewModel.importLocalFolderToLibrary(uri, uploadToCloud = false)
            }
            val openTorrentFileLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.openTorrentFromUri(uri)
                    navigateToTab(AppDestination.SEARCH)
                    searchSegment = SearchSegment.DISCOVER
                }
            }

            LaunchedEffect(currentTab) {
                if (currentTab == AppDestination.LIBRARY) {
                    viewModel.syncLibraryAndCloud(silent = true)
                }
            }

            val activeDownloadCount = downloadJobs.count {
                it.status == DownloadJobStatus.RUNNING ||
                    it.status == DownloadJobStatus.QUEUED ||
                    it.status == DownloadJobStatus.VERIFYING
            }

            LaunchedEffect(uiState.toastMessage) {
                uiState.toastMessage?.let { msg ->
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearMessages()
                }
            }

            LaunchedEffect(playbackState.isFullscreenVideo) {
                applyFullscreenChrome(playbackState.isFullscreenVideo)
            }

            val showGate = telegramAuth !is TelegramAuthState.Ready || isAddingAccount
            val hostView = LocalView.current

            // Disable Android OS Autofill popups across Search/Library while preserving phone/OTP autofill on login
            LaunchedEffect(showGate) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    hostView.importantForAutofill = if (showGate) {
                        View.IMPORTANT_FOR_AUTOFILL_AUTO
                    } else {
                        View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                    }
                }
            }

            TeleTubeTheme(preference = uiState.themePreference) {
                if (showGate) {
                    AuthGateScreen(
                        authState = telegramAuth,
                        isAddingAccount = isAddingAccount,
                        isSubmitting = uiState.authSubmitting,
                        submittingLabel = uiState.authSubmittingLabel,
                        onCancelAddAccount = viewModel::cancelAddAccount,
                        onSubmitPhone = viewModel::submitPhone,
                        onSubmitOtp = viewModel::submitOtp,
                        onResendOtp = viewModel::resendOtp,
                        onSubmitTwoFactor = viewModel::submitTwoFactor,
                        onEditPhone = viewModel::editPhone
                    )
                } else {
                    val hideChrome = playbackState.inPipMode || playbackState.isFullscreenVideo
                    val canNavigateBack = !hideChrome && (
                        (currentTab == AppDestination.SEARCH && searchSegment == SearchSegment.DOWNLOADS) ||
                            tabHistory.isNotEmpty() ||
                            currentTab != AppDestination.SEARCH
                        )
                    BackHandler(enabled = canNavigateBack) {
                        when {
                            currentTab == AppDestination.SEARCH && searchSegment == SearchSegment.DOWNLOADS -> {
                                searchSegment = SearchSegment.DISCOVER
                            }
                            tabHistory.isNotEmpty() -> {
                                currentTab = tabHistory.removeAt(tabHistory.lastIndex)
                            }
                            currentTab != AppDestination.SEARCH -> {
                                currentTab = AppDestination.SEARCH
                            }
                        }
                    }
                    BackHandler(enabled = playbackState.isFullscreenVideo) {
                        viewModel.setVideoFullscreen(false)
                    }
                    Scaffold(
                        snackbarHost = { if (!hideChrome) SnackbarHost(snackbarHostState) },
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            if (!hideChrome) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface)
                                ) {
                                    if (currentTab != AppDestination.PLAYER && playbackState.currentItem != null) {
                                        MiniPlayerBar(
                                            state = playbackState,
                                            onTogglePlay = { viewModel.playerController.togglePlayPause() },
                                            onNext = { viewModel.playerController.skipNext() },
                                            onPrev = { viewModel.playerController.skipPrevious() },
                                            onOpenPlayer = { navigateToTab(AppDestination.PLAYER) }
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .navigationBarsPadding()
                                            .height(60.dp)
                                            .padding(horizontal = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceAround,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AppDestination.entries.forEach { dest ->
                                            val selected = currentTab == dest
                                            val icon = when (dest) {
                                                AppDestination.SEARCH -> Icons.Outlined.Search
                                                AppDestination.LIBRARY -> Icons.Outlined.LibraryMusic
                                                AppDestination.PLAYER -> Icons.Outlined.PlayCircle
                                                AppDestination.SETTINGS -> Icons.Outlined.Settings
                                            }
                                            val itemColor = if (selected) {
                                                MaterialTheme.colorScheme.onBackground
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null
                                                    ) {
                                                        if (currentTab != dest) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            navigateToTab(dest)
                                                        }
                                                    }
                                                    .padding(vertical = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                if (dest == AppDestination.SEARCH && activeDownloadCount > 0) {
                                                    BadgedBox(
                                                        badge = {
                                                            Badge(
                                                                containerColor = MaterialTheme.colorScheme.secondary,
                                                                contentColor = MaterialTheme.colorScheme.onSecondary
                                                            ) {
                                                                Text("$activeDownloadCount", fontSize = 9.sp)
                                                            }
                                                        }
                                                    ) {
                                                        Icon(icon, contentDescription = dest.label, tint = itemColor, modifier = Modifier.size(22.dp))
                                                    }
                                                } else {
                                                    Icon(icon, contentDescription = dest.label, tint = itemColor, modifier = Modifier.size(22.dp))
                                                }
                                                Spacer(Modifier.height(3.dp))
                                                Text(
                                                    text = dest.label,
                                                    fontSize = 10.sp,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = itemColor,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .width(16.dp)
                                                        .height(2.dp)
                                                        .clip(RoundedCornerShape(1.dp))
                                                        .background(
                                                            if (selected) MaterialTheme.colorScheme.secondary
                                                            else Color.Transparent
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(if (hideChrome) androidx.compose.foundation.layout.PaddingValues(0.dp) else innerPadding)
                        ) {
                            AnimatedContent(
                                targetState = currentTab,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "main_tab_transition"
                            ) { activeTab ->
                            when (activeTab) {
                                AppDestination.SEARCH -> Column(modifier = Modifier.fillMaxSize()) {
                                    // Clean Discover | Downloads segmented switch with live badge
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.background)
                                            .padding(horizontal = 20.dp, vertical = 8.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surface)
                                            .padding(3.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        SearchSegment.entries.forEach { seg ->
                                            val active = searchSegment == seg
                                            val badge = if (seg == SearchSegment.DOWNLOADS && activeDownloadCount > 0) " ($activeDownloadCount)" else ""
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(
                                                        if (active) MaterialTheme.colorScheme.secondary
                                                        else Color.Transparent
                                                    )
                                                    .clickable { searchSegment = seg }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${seg.label}$badge",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Ellipsis,
                                                    color = if (active) MaterialTheme.colorScheme.onSecondary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (searchSegment == SearchSegment.DISCOVER) {
                                            ConverterScreen(
                                                uiState = uiState,
                                                downloadJobs = downloadJobs,
                                                transferTelemetry = transferTelemetry,
                                                onQueryChanged = viewModel::onQueryChanged,
                                                onSearchFilterSelected = viewModel::onSearchFilterSelected,
                                                onSubmitOmnibox = viewModel::submitOmnibox,
                                                onRetryTelegramSearch = viewModel::retryTelegramSearch,
                                                onLoadMoreTelegram = viewModel::loadMoreTelegramSearch,
                                                onUpdateEngine = viewModel::updateExtractorEngineAndRetry,
                                                onPlaySavedItem = { item -> viewModel.playerController.playItem(item, uiState.allItems) },
                                                onStreamTelegram = viewModel::streamTelegramResult,
                                                onToggleTelegramSelection = viewModel::toggleTelegramSelection,
                                                onDownloadTelegramBatch = {
                                                    viewModel.downloadTelegramResults(it)
                                                    searchSegment = SearchSegment.DOWNLOADS
                                                },
                                                onOpenArtistDiscography = { artist -> viewModel.openArtistDiscography(artist) },
                                                onOpenAlbumDiscography = viewModel::openAlbumInDiscography,
                                                onDownloadCatalogTrack = { track ->
                                                    viewModel.enqueueSingleCatalogTrack(track)
                                                    searchSegment = SearchSegment.DOWNLOADS
                                                },
                                                onPreviewCatalogTrack = { track ->
                                                    viewModel.previewCatalogTrackOnline(track)
                                                },
                                                onRetryArtistDiscography = viewModel::retryArtistDiscography,
                                                onDismissArtistDiscography = viewModel::dismissArtistDiscography,
                                                onLoadReleaseTracks = viewModel::loadReleaseTracks,
                                                onDownloadReleaseTracks = { artistName, release, tracks, preset ->
                                                    viewModel.enqueueReleaseTracks(artistName, release, tracks, preset)
                                                    searchSegment = SearchSegment.DOWNLOADS
                                                },
                                                onDownloadMultipleReleases = { artistName, selections, preset ->
                                                    viewModel.enqueueMultipleReleases(artistName, selections, preset)
                                                    searchSegment = SearchSegment.DOWNLOADS
                                                },
                                                onToggleYoutubeSelection = viewModel::toggleYoutubeSelection,
                                                onDownloadYoutubeBatch = { preset ->
                                                    viewModel.downloadSelectedYoutube(preset)
                                                    searchSegment = SearchSegment.DOWNLOADS
                                                },
                                                onOpenFormatPreview = { url, title, uploader, thumb, dur ->
                                                    viewModel.openFormatPreview(url, title, uploader, thumb, dur)
                                                },
                                                onPreviewYoutubeOnline = viewModel::previewOnlineYoutube,
                                                onDismissPreview = viewModel::dismissPreview,
                                                onSelectFormat = viewModel::selectFormat,
                                                onTogglePlaylistEntry = viewModel::togglePlaylistEntrySelection,
                                                onSelectAllPlaylistEntries = viewModel::selectAllPlaylistEntries,
                                                onCreateFolderQuick = { name -> viewModel.createFolder(name, uiState.currentFolderId) },
                                                onCreatePlaylistQuick = { name -> viewModel.createPlaylist(name) },
                                                onEnqueueFromPreview = { fId, pId ->
                                                    viewModel.enqueueFromPreview(fId, pId)
                                                    searchSegment = SearchSegment.DOWNLOADS
                                                },
                                                onOpenDownloadsTab = { searchSegment = SearchSegment.DOWNLOADS },
                                                onNavigateToPlayer = { navigateToTab(AppDestination.PLAYER) },
                                                onSelectAllSearchResults = viewModel::selectAllSearchResults,
                                                onClearSearchSelection = viewModel::clearAllSearchSelections,
                                                onQuickDownloadYoutube = { res -> viewModel.quickDownloadYoutubeResult(res) },
                                                onShareSearchLink = viewModel::shareSearchLink,
                                                onQueueTelegramToPlaylist = viewModel::enqueueSingleTelegramToPlaylist,
                                                onQueueYoutubeToPlaylist = { res, plId -> viewModel.enqueueSingleYoutubeToPlaylist(res, plId) },
                                                onToggleCatalogTrackSelection = viewModel::toggleCatalogTrackSelection,
                                                onDownloadCatalogTrackBatch = { preset ->
                                                    viewModel.downloadSelectedCatalogTracks(preset)
                                                    searchSegment = SearchSegment.DOWNLOADS
                                                },
                                                onQueueCatalogTrackToPlaylist = { track, plId ->
                                                    viewModel.enqueueSingleCatalogTrack(track, targetPlaylistId = plId)
                                                },
                                                onSearchFormatFilterSelected = viewModel::onSearchFormatFilterSelected,
                                                onRemoveRecentSearch = viewModel::removeRecentSearch,
                                                onClearRecentSearches = viewModel::clearRecentSearches,
                                                onSubmitSuggestionQuery = { q ->
                                                    viewModel.onQueryChanged(q)
                                                    viewModel.submitOmnibox()
                                                },
                                                onPickTorrentFile = {
                                                    openTorrentFileLauncher.launch(
                                                        arrayOf("application/x-bittorrent", "application/octet-stream", "*/*")
                                                    )
                                                },
                                                onInspectTorrent = viewModel::inspectTorrentResult,
                                                onInspectMagnet = viewModel::inspectMagnetLink,
                                                onRetryTorrentInspection = viewModel::retryTorrentInspection,
                                                onToggleTorrentFile = viewModel::toggleTorrentFileSelection,
                                                onSelectTorrentFilesFilter = viewModel::selectTorrentFilesByFilter,
                                                onDismissTorrentInspection = viewModel::dismissTorrentInspection,
                                                onConfirmTorrentDownload = { folderId, uploadToCloud ->
                                                    viewModel.confirmTorrentDownload(folderId, uploadToCloud)
                                                    searchSegment = SearchSegment.DOWNLOADS
                                                }
                                            )
                                        } else {
                                            DownloadsScreen(
                                                jobs = downloadJobs,
                                                telemetry = transferTelemetry,
                                                libraryItems = uiState.allItems,
                                                onPause = viewModel::pauseJob,
                                                onResume = viewModel::resumeJob,
                                                onCancel = viewModel::cancelJob,
                                                onRetry = viewModel::retryJob,
                                                onRetryAllFailed = viewModel::retryAllFailedJobs,
                                                onRemove = viewModel::removeDownloadJob,
                                                onDeleteItemWithScope = viewModel::deleteMediaItemWithScope,
                                                onClearCompleted = viewModel::clearCompletedJobs,
                                                onPlayJob = { job ->
                                                    viewModel.playDownloadedJob(job)
                                                    navigateToTab(AppDestination.PLAYER)
                                                },
                                                onOpenFile = viewModel::openDownloadedFile,
                                                onOpenFolder = viewModel::openDownloadsFolder,
                                                onCopyPath = viewModel::copyJobPath,
                                                onShareJob = viewModel::shareDownloadedFile,
                                                onOpenInTelegram = viewModel::openJobInTelegram
                                            )
                                        }
                                    }
                                }
                                AppDestination.LIBRARY -> LibraryScreen(
                                    uiState = uiState,
                                    onViewModeChange = viewModel::setLibraryViewMode,
                                    onOpenFolder = viewModel::openFolder,
                                    onOpenPlaylist = viewModel::openPlaylist,
                                    onSearchChanged = viewModel::onLibrarySearchChanged,
                                    onSetFolderSortMode = viewModel::setFolderSortMode,
                                    onCreateFolder = viewModel::createFolder,
                                    onRenameFolder = viewModel::renameFolder,
                                    onDeleteFolder = viewModel::deleteFolder,
                                    onOpenFolderInFiles = viewModel::openFolderInSystemFiles,
                                    onUploadFolderToCloud = viewModel::uploadFolderToCloud,
                                    onMoveItemToFolder = viewModel::moveItemToFolder,
                                    onMoveItemsToFolder = viewModel::moveItemsToFolder,
                                    onReorderFolderItems = viewModel::reorderItemsInFolder,
                                    onCreatePlaylist = viewModel::createPlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                                    onAddTracksToPlaylist = viewModel::addTracksToPlaylist,
                                    onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                                    onReorderPlaylist = viewModel::reorderPlaylistTracks,
                                    onPlayItem = { item, queue -> viewModel.playerController.playItem(item, queue) },
                                    onOpenFile = viewModel::openMediaFile,
                                    onOpenContainingFolder = viewModel::openContainingFolder,
                                    onCopyPath = viewModel::copyMediaPath,
                                    onUploadToSavedMessages = viewModel::uploadItemToSavedMessages,
                                    onUploadItemsToCloud = viewModel::uploadItemsToCloud,
                                    onOpenInTelegram = viewModel::openItemInTelegram,
                                    onShareItem = viewModel::shareMediaItem,
                                    onShareItems = viewModel::shareMediaItems,
                                    onRenameItem = viewModel::renameMediaItem,
                                    onDeleteItemWithScope = viewModel::deleteMediaItemWithScope,
                                    onDeleteItemsWithScope = viewModel::deleteMediaItemsWithScope,
                                    onNavigateToPlayer = { navigateToTab(AppDestination.PLAYER) },
                                    onSyncLibrary = { viewModel.syncLibraryAndCloud(silent = false) },
                                    onAddLocalFile = { addLocalFileLauncher.launch(arrayOf("audio/*", "video/*")) },
                                    onAddLocalFolder = { addLocalFolderLauncher.launch(null) },
                                    onUploadLocalFileToCloud = { uploadLocalFileLauncher.launch(arrayOf("audio/*", "video/*")) },
                                    onMediaFilterChanged = viewModel::setLibraryMediaFilter,
                                    onNavigateBack = viewModel::navigateBackInLibrary
                                )
                                AppDestination.PLAYER -> PlayerTabScreen(
                                    player = viewModel.playerController.player,
                                    state = playbackState,
                                    recentItems = uiState.allItems,
                                    playlists = uiState.playlists,
                                    folders = uiState.folders,
                                    onPlayItem = { item, queue -> viewModel.playerController.playItem(item, queue) },
                                    onTogglePlay = { viewModel.playerController.togglePlayPause() },
                                    onSeek = { viewModel.playerController.seekTo(it) },
                                    onSkipBy = { viewModel.playerController.skipBy(it) },
                                    onPrev = { viewModel.playerController.skipPrevious() },
                                    onNext = { viewModel.playerController.skipNext() },
                                    onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                                    onToggleAutoRadio = { viewModel.playerController.toggleAutoRadio() },
                                    onCycleRepeat = { viewModel.playerController.cycleRepeatMode() },
                                    onSetSpeed = { viewModel.playerController.setPlaybackSpeed(it) },
                                    onSetSleepTimer = { viewModel.playerController.setSleepTimer(it) },
                                    onReorderQueue = { from, to -> viewModel.playerController.reorderQueue(from, to) },
                                    onPlayNextInQueue = { item -> viewModel.playerController.playNext(item) },
                                    onRemoveFromQueue = { idx -> viewModel.playerController.removeFromQueue(idx) },
                                    onRetryLyrics = { viewModel.playerController.loadLyricsForCurrent() },
                                    onSetEqEnabled = { viewModel.playerController.setEqEnabled(it) },
                                    onSelectEqPreset = { viewModel.playerController.setEqPreset(it) },
                                    onSetEqBand = { idx, v -> viewModel.playerController.setEqBand(idx, v) },
                                    onSetBassBoost = { viewModel.playerController.setBassBoost(it) },
                                    onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                                    onCreatePlaylist = viewModel::createPlaylist,
                                    onMoveItemToFolder = viewModel::moveItemToFolder,
                                    onCreateFolder = { name -> viewModel.createFolder(name, uiState.currentFolderId) },
                                    onRenameItem = viewModel::renameMediaItem,
                                    onDeleteItemWithScope = viewModel::deleteMediaItemWithScope,
                                    onShareItem = viewModel::shareMediaItem,
                                    onToggleFullscreen = { viewModel.setVideoFullscreen(!playbackState.isFullscreenVideo) },
                                    onEnterPip = { enterVideoPipMode() },
                                    onDismissError = { viewModel.playerController.clearError() },
                                    onRetryPlayback = viewModel::retryLastPreview,
                                    onSetGaplessEnabled = { viewModel.playerController.setGaplessEnabled(it) },
                                    onSetCrossfadeSeconds = { viewModel.playerController.setCrossfadeSeconds(it) },
                                    onSetSkipSilenceEnabled = { viewModel.playerController.setSkipSilenceEnabled(it) },
                                    onSetNormalizeLoudnessEnabled = { viewModel.playerController.setNormalizeLoudnessEnabled(it) }
                                )
                                AppDestination.SETTINGS -> SettingsScreen(
                                    uiState = uiState,
                                    telegramAuth = telegramAuth,
                                    accounts = accounts,
                                    activeAccountId = activeAccountId,
                                    cloudChannel = cloudChannel,
                                    onAddAccount = viewModel::startAddAccount,
                                    onSwitchAccount = viewModel::switchAccount,
                                    onSignOutAccount = viewModel::signOutAccount,
                                    onOpenCloudChannel = viewModel::openCloudChannel,
                                    onReconnectCloudChannel = viewModel::reconnectCloudChannel,
                                    onOpenDownloadsFolder = viewModel::openDownloadsFolder,
                                    onAutoUploadChanged = viewModel::setAutoUploadToSavedMessages,
                                    onRetentionPolicyChanged = viewModel::setRetentionPolicy,
                                    onPlaybackCacheLimitChanged = viewModel::setPlaybackCacheLimitMb,
                                    onClearPlaybackCache = viewModel::clearPlaybackCache,
                                    onWifiOnlyChanged = viewModel::setWifiOnlyDownloads,
                                    onMaxConcurrentChanged = viewModel::setMaxConcurrentDownloads,
                                    onDefaultPresetChanged = viewModel::setDefaultPreset,
                                    onThemeChanged = viewModel::setThemePreference,
                                    onCheckAppUpdate = { viewModel.checkForAppUpdate(silent = false) },
                                    onDownloadAndInstallUpdate = viewModel::downloadAndInstallAppUpdate,
                                    onInstallReadyApk = viewModel::installPendingApk,
                                    onUpdateExtractor = viewModel::updateExtractorEngine,
                                    onAskBeforeDownloadChanged = viewModel::setAskBeforeDownload,
                                    onAutoUpdateEnginesChanged = viewModel::setAutoUpdateEnginesOnWifi
                                )
                            }
                            }
                        }
                    }
                }

                uiState.pendingMandatoryUpdate?.let { pendingInfo ->
                    MandatoryUpdateDialog(
                        info = pendingInfo,
                        updateState = uiState.appUpdateState,
                        onStartOrRetryUpdate = viewModel::downloadAndInstallAppUpdate,
                        onInstallReadyApk = viewModel::installPendingApk
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkForAppUpdateOnResume()
        viewModel.syncLibraryAndCloud(silent = true)
    }

    private fun applyFullscreenChrome(fullscreen: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun enterVideoPipMode() {
        val state = viewModel.playbackState.value
        if (state.currentItem?.isVideo != true) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = viewModel.playbackState.value
        if (state.isPlaying && state.currentItem?.isVideo == true) {
            enterVideoPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        viewModel.setInPipMode(isInPictureInPictureMode)
        if (isInPictureInPictureMode) {
            viewModel.setVideoFullscreen(false)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSharedUrl(intent)
        handleUpdateNotificationIntent(intent)
    }

    private fun handleUpdateNotificationIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(AppUpdateChecker.EXTRA_OPEN_UPDATE, false) == true) {
            intent.removeExtra(AppUpdateChecker.EXTRA_OPEN_UPDATE)
            viewModel.checkForAppUpdate(silent = false)
        }
    }

    private fun handleSharedUrl(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_VIEW) {
            val data = intent.data ?: return
            if (data.scheme.equals("magnet", ignoreCase = true)) {
                val magnet = data.toString()
                viewModel.onQueryChanged(magnet)
                viewModel.inspectMagnetLink(magnet)
                return
            }
            val pathOrMime = "${intent.type.orEmpty()} ${data.toString()}".lowercase()
            if (pathOrMime.contains("bittorrent") || pathOrMime.endsWith(".torrent") || pathOrMime.contains(".torrent")) {
                viewModel.openTorrentFromUri(data)
                return
            }
        }
        if (intent.action != Intent.ACTION_SEND) return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return
        val magnetMatch = Regex("magnet:\\?\\S+", RegexOption.IGNORE_CASE).find(shared)?.value
        if (magnetMatch != null) {
            viewModel.onQueryChanged(magnetMatch)
            viewModel.inspectMagnetLink(magnetMatch)
            return
        }
        val match = Regex("https?://\\S+").find(shared)?.value ?: return
        viewModel.onQueryChanged(match)
        viewModel.openFormatPreview(match)
    }
}
