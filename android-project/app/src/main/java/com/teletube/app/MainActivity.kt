package com.teletube.app

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.teletube.app.engine.AppUpdateChecker
import com.teletube.app.engine.AppUpdateNotifier
import com.teletube.app.model.DownloadJobStatus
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
    DOWNLOADS("Downloads"),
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
            val snackbarHostState = remember { SnackbarHostState() }
            val haptic = LocalHapticFeedback.current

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
                    Scaffold(
                        snackbarHost = { if (!hideChrome) SnackbarHost(snackbarHostState) },
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            if (!hideChrome) {
                                Column {
                                    if (currentTab != AppDestination.PLAYER && playbackState.currentItem != null) {
                                        MiniPlayerBar(
                                            state = playbackState,
                                            onTogglePlay = { viewModel.playerController.togglePlayPause() },
                                            onNext = { viewModel.playerController.skipNext() },
                                            onOpenPlayer = { currentTab = AppDestination.PLAYER }
                                        )
                                    }
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 2.dp
                                    ) {
                                        AppDestination.entries.forEach { dest ->
                                            val selected = currentTab == dest
                                            val icon = when (dest) {
                                                AppDestination.SEARCH -> Icons.Outlined.Search
                                                AppDestination.LIBRARY -> Icons.Outlined.LibraryMusic
                                                AppDestination.DOWNLOADS -> Icons.Outlined.Download
                                                AppDestination.PLAYER -> Icons.Outlined.PlayCircle
                                                AppDestination.SETTINGS -> Icons.Outlined.Settings
                                            }
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = {
                                                    if (currentTab != dest) {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        currentTab = dest
                                                    }
                                                },
                                                icon = {
                                                    if (dest == AppDestination.DOWNLOADS && activeDownloadCount > 0) {
                                                        BadgedBox(
                                                            badge = {
                                                                Badge(
                                                                    containerColor = MaterialTheme.colorScheme.secondary,
                                                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                                                ) {
                                                                    Text("$activeDownloadCount")
                                                                }
                                                            }
                                                        ) {
                                                            Icon(icon, contentDescription = dest.label)
                                                        }
                                                    } else {
                                                        Icon(icon, contentDescription = dest.label)
                                                    }
                                                },
                                                label = {
                                                    Text(
                                                        dest.label,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    indicatorColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                                                )
                                            )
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
                                AppDestination.SEARCH -> ConverterScreen(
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
                                    onDownloadTelegramBatch = { viewModel.downloadTelegramResults(it) },
                                    onOpenArtistDiscography = { artist -> viewModel.openArtistDiscography(artist) },
                                    onOpenAlbumDiscography = viewModel::openAlbumInDiscography,
                                    onDownloadCatalogTrack = { track ->
                                        viewModel.enqueueSingleCatalogTrack(track)
                                        currentTab = AppDestination.DOWNLOADS
                                    },
                                    onPreviewCatalogTrack = { track ->
                                        viewModel.previewCatalogTrackOnline(track)
                                    },
                                    onRetryArtistDiscography = viewModel::retryArtistDiscography,
                                    onDismissArtistDiscography = viewModel::dismissArtistDiscography,
                                    onLoadReleaseTracks = viewModel::loadReleaseTracks,
                                    onDownloadReleaseTracks = { artistName, release, tracks, preset ->
                                        viewModel.enqueueReleaseTracks(artistName, release, tracks, preset)
                                        currentTab = AppDestination.DOWNLOADS
                                    },
                                    onDownloadMultipleReleases = { artistName, selections, preset ->
                                        viewModel.enqueueMultipleReleases(artistName, selections, preset)
                                        currentTab = AppDestination.DOWNLOADS
                                    },
                                    onToggleYoutubeSelection = viewModel::toggleYoutubeSelection,
                                    onDownloadYoutubeBatch = { preset ->
                                        viewModel.downloadSelectedYoutube(preset)
                                        currentTab = AppDestination.DOWNLOADS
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
                                        currentTab = AppDestination.DOWNLOADS
                                    },
                                    onOpenDownloadsTab = { currentTab = AppDestination.DOWNLOADS },
                                    onNavigateToPlayer = { currentTab = AppDestination.PLAYER }
                                )
                                AppDestination.LIBRARY -> LibraryScreen(
                                    uiState = uiState,
                                    onViewModeChange = viewModel::setLibraryViewMode,
                                    onOpenFolder = viewModel::openFolder,
                                    onOpenPlaylist = viewModel::openPlaylist,
                                    onSearchChanged = viewModel::onLibrarySearchChanged,
                                    onSetFolderSortMode = viewModel::setFolderSortMode,
                                    onCreateFolder = viewModel::createFolder,
                                    onDeleteFolder = viewModel::deleteFolder,
                                    onMoveItemToFolder = viewModel::moveItemToFolder,
                                    onReorderFolderItems = viewModel::reorderItemsInFolder,
                                    onCreatePlaylist = viewModel::createPlaylist,
                                    onDeletePlaylist = viewModel::deletePlaylist,
                                    onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                                    onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                                    onReorderPlaylist = viewModel::reorderPlaylistTracks,
                                    onPlayItem = { item, queue -> viewModel.playerController.playItem(item, queue) },
                                    onOpenFile = viewModel::openMediaFile,
                                    onCopyPath = viewModel::copyMediaPath,
                                    onUploadToSavedMessages = viewModel::uploadItemToSavedMessages,
                                    onOpenInTelegram = viewModel::openItemInTelegram,
                                    onShareItem = viewModel::shareMediaItem,
                                    onRenameItem = viewModel::renameMediaItem,
                                    onDeleteItemWithScope = viewModel::deleteMediaItemWithScope,
                                    onNavigateToPlayer = { currentTab = AppDestination.PLAYER }
                                )
                                AppDestination.DOWNLOADS -> DownloadsScreen(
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
                                        currentTab = AppDestination.PLAYER
                                    },
                                    onOpenFile = viewModel::openDownloadedFile,
                                    onOpenFolder = viewModel::openDownloadsFolder,
                                    onCopyPath = viewModel::copyJobPath,
                                    onShareJob = viewModel::shareDownloadedFile,
                                    onOpenInTelegram = viewModel::openJobInTelegram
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
                                    onDismissError = { viewModel.playerController.clearError() }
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
                                    onUpdateExtractor = viewModel::updateExtractorEngine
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
        if (intent?.action != Intent.ACTION_SEND) return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return
        val match = Regex("https?://\\S+").find(shared)?.value ?: return
        viewModel.onQueryChanged(match)
        viewModel.openFormatPreview(match)
    }
}
