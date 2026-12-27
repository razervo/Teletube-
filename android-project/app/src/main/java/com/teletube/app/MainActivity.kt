package com.teletube.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.ui.MainViewModel
import com.teletube.app.ui.screens.AuthGateScreen
import com.teletube.app.ui.screens.ConverterScreen
import com.teletube.app.ui.screens.LibraryScreen
import com.teletube.app.ui.screens.MiniPlayerBar
import com.teletube.app.ui.screens.PlayerTabScreen
import com.teletube.app.ui.screens.SettingsScreen
import com.teletube.app.ui.theme.AlabasterPrimary
import com.teletube.app.ui.theme.ObsidianCanvas
import com.teletube.app.ui.theme.ObsidianSurface
import com.teletube.app.ui.theme.PlatinumMuted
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

        handleSharedUrl(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val telegramAuth by viewModel.telegramAuthState.collectAsState()
            val downloadJobs by viewModel.downloadJobs.collectAsState()
            val playbackState by viewModel.playbackState.collectAsState()

            var currentTab by remember { mutableStateOf(AppDestination.SEARCH) }
            var showDownloadsSheet by remember { mutableStateOf(false) }
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(uiState.toastMessage) {
                uiState.toastMessage?.let { msg ->
                    snackbarHostState.showSnackbar(msg)
                    viewModel.clearMessages()
                }
            }

            TeleTubeTheme(preference = uiState.themePreference) {
                // Compulsory Telegram OTP Gate before entering the app
                if (telegramAuth !is TelegramAuthState.Ready) {
                    AuthGateScreen(
                        authState = telegramAuth,
                        onSubmitPhone = viewModel::submitPhone,
                        onSubmitOtp = viewModel::submitOtp,
                        onResendOtp = viewModel::resendOtp,
                        onSubmitTwoFactor = viewModel::submitTwoFactor,
                        onEditPhone = viewModel::editPhone
                    )
                } else {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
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
                                    containerColor = MaterialTheme.colorScheme.background,
                                    tonalElevation = 0.dp
                                ) {
                                    AppDestination.entries.forEach { dest ->
                                        val selected = currentTab == dest
                                        val icon = when (dest) {
                                            AppDestination.SEARCH -> Icons.Outlined.Search
                                            AppDestination.LIBRARY -> Icons.Outlined.LibraryMusic
                                            AppDestination.PLAYER -> Icons.Outlined.PlayCircle
                                            AppDestination.SETTINGS -> Icons.Outlined.Settings
                                        }
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { currentTab = dest },
                                            icon = { Icon(icon, contentDescription = dest.label) },
                                            label = { Text(dest.label, maxLines = 1) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                indicatorColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (currentTab) {
                                AppDestination.SEARCH -> ConverterScreen(
                                    uiState = uiState,
                                    downloadJobs = downloadJobs,
                                    onQueryChanged = viewModel::onQueryChanged,
                                    onSubmitOmnibox = viewModel::submitOmnibox,
                                    onPlaySavedItem = { item -> viewModel.playerController.playItem(item, uiState.allItems) },
                                    onStreamTelegram = viewModel::streamTelegramResult,
                                    onToggleTelegramSelection = viewModel::toggleTelegramSelection,
                                    onDownloadTelegramBatch = { viewModel.downloadTelegramResults(it) },
                                    onOpenFormatPreview = viewModel::openFormatPreview,
                                    onPreviewYoutubeOnline = viewModel::previewOnlineYoutube,
                                    onDismissPreview = viewModel::dismissPreview,
                                    onSelectFormat = viewModel::selectFormat,
                                    onTogglePlaylistEntry = viewModel::togglePlaylistEntrySelection,
                                    onSelectAllPlaylistEntries = viewModel::selectAllPlaylistEntries,
                                    onEnqueueFromPreview = viewModel::enqueueFromPreview,
                                    onOpenDownloadsSheet = { showDownloadsSheet = true },
                                    onNavigateToPlayer = { currentTab = AppDestination.PLAYER }
                                )
                                AppDestination.LIBRARY -> LibraryScreen(
                                    uiState = uiState,
                                    onViewModeChange = viewModel::setLibraryViewMode,
                                    onOpenFolder = viewModel::openFolder,
                                    onOpenPlaylist = viewModel::openPlaylist,
                                    onSearchChanged = viewModel::onLibrarySearchChanged,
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
                                    onUploadToSavedMessages = viewModel::uploadItemToSavedMessages,
                                    onShareItem = viewModel::shareMediaItem,
                                    onDeleteItem = viewModel::deleteMediaItem,
                                    onNavigateToPlayer = { currentTab = AppDestination.PLAYER }
                                )
                                AppDestination.PLAYER -> PlayerTabScreen(
                                    player = viewModel.playerController.player,
                                    state = playbackState,
                                    recentItems = uiState.allItems,
                                    onPlayItem = { item, queue -> viewModel.playerController.playItem(item, queue) },
                                    onTogglePlay = { viewModel.playerController.togglePlayPause() },
                                    onSeek = { viewModel.playerController.seekTo(it) },
                                    onPrev = { viewModel.playerController.skipPrevious() },
                                    onNext = { viewModel.playerController.skipNext() },
                                    onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                                    onCycleRepeat = { viewModel.playerController.cycleRepeatMode() },
                                    onSetSpeed = { viewModel.playerController.setPlaybackSpeed(it) },
                                    onReorderQueue = { from, to -> viewModel.playerController.reorderQueue(from, to) }
                                )
                                AppDestination.SETTINGS -> SettingsScreen(
                                    uiState = uiState,
                                    telegramAuth = telegramAuth,
                                    onSignOutTelegram = viewModel::signOutTelegram,
                                    onAutoUploadChanged = viewModel::setAutoUploadToSavedMessages,
                                    onRetentionPolicyChanged = viewModel::setRetentionPolicy,
                                    onWifiOnlyChanged = viewModel::setWifiOnlyDownloads,
                                    onMaxConcurrentChanged = viewModel::setMaxConcurrentDownloads,
                                    onDefaultPresetChanged = viewModel::setDefaultPreset,
                                    onThemeChanged = viewModel::setThemePreference,
                                    onCheckAppUpdate = viewModel::checkForAppUpdate,
                                    onUpdateExtractor = viewModel::updateExtractorEngine
                                )
                            }
                        }
                    }

                    if (showDownloadsSheet) {
                        DownloadsQueueSheet(
                            jobs = downloadJobs,
                            onDismiss = { showDownloadsSheet = false },
                            onPause = viewModel::pauseJob,
                            onResume = viewModel::resumeJob,
                            onCancel = viewModel::cancelJob,
                            onRetry = viewModel::retryJob,
                            onClearCompleted = viewModel::clearCompletedJobs
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleSharedUrl(intent)
    }

    private fun handleSharedUrl(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return
        val match = Regex("https?://\\S+").find(shared)?.value ?: return
        viewModel.onQueryChanged(match)
        viewModel.openFormatPreview(match)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadsQueueSheet(
    jobs: List<DownloadJob>,
    onDismiss: () -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onClearCompleted: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ObsidianSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Downloads", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onClearCompleted) { Text("Clear done", color = PlatinumMuted) }
            }
            Spacer(Modifier.height(8.dp))
            if (jobs.isEmpty()) {
                Text("No active or recent downloads.", style = MaterialTheme.typography.bodySmall, color = PlatinumMuted)
            } else {
                LazyColumn {
                    items(jobs, key = { it.id }) { job ->
                        Column(modifier = Modifier.padding(vertical = 10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(job.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${job.source.label} · ${job.statusLine}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PlatinumMuted
                                    )
                                }
                                when (job.status) {
                                    DownloadJobStatus.RUNNING, DownloadJobStatus.QUEUED -> {
                                        IconButton(onClick = { onPause(job.id) }) { Icon(Icons.Outlined.Pause, "Pause") }
                                        IconButton(onClick = { onCancel(job.id) }) { Icon(Icons.Outlined.Close, "Cancel") }
                                    }
                                    DownloadJobStatus.PAUSED -> {
                                        IconButton(onClick = { onResume(job.id) }) { Icon(Icons.Outlined.PlayArrow, "Resume") }
                                        IconButton(onClick = { onCancel(job.id) }) { Icon(Icons.Outlined.Close, "Cancel") }
                                    }
                                    DownloadJobStatus.FAILED -> {
                                        IconButton(onClick = { onRetry(job.id) }) { Icon(Icons.Outlined.Refresh, "Retry") }
                                    }
                                    else -> Unit
                                }
                            }
                            if (job.status == DownloadJobStatus.RUNNING || job.status == DownloadJobStatus.VERIFYING) {
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { (job.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = AlabasterPrimary,
                                    trackColor = Color.White.copy(alpha = 0.08f)
                                )
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                    }
                }
            }
        }
    }
}
