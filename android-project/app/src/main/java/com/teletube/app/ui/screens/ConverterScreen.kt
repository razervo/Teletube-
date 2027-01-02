package com.teletube.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletube.app.R
import com.teletube.app.engine.DownloadEngine
import com.teletube.app.engine.TorrentEngine
import com.teletube.app.model.BatchMediaTypeFilter
import com.teletube.app.model.CatalogArtist
import com.teletube.app.model.CatalogRelease
import com.teletube.app.model.CatalogTrack
import com.teletube.app.model.CustomPlaylist
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.EngineUpdateState
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.MediaFolder
import com.teletube.app.model.MediaFormatOption
import com.teletube.app.model.MediaPreview
import com.teletube.app.model.OutputPreset
import com.teletube.app.model.ReleaseType
import com.teletube.app.model.SearchFormatFilter
import com.teletube.app.model.SearchResult
import com.teletube.app.model.TelegramMediaResult
import com.teletube.app.model.TorrentInspectionState
import com.teletube.app.model.TorrentSearchResult
import com.teletube.app.model.TransferTelemetry
import com.teletube.app.model.UnifiedSearchEntry
import com.teletube.app.model.UnifiedSearchFilter
import com.teletube.app.storage.MediaStorage
import com.teletube.app.ui.MainUiState
import com.teletube.app.ui.components.ArtworkThumb
import com.teletube.app.ui.components.formatDurationSec
import com.teletube.app.ui.components.formatFileBytes
import com.teletube.app.ui.components.formatSpeedBps
import com.teletube.app.ui.theme.accentColorForKey

/**
 * Single Unified Search & Auto-Detect Omnibox.
 * Queries Saved Library, Telegram (Saved Messages + joined chats + public channel discovery),
 * and Web (YouTube) simultaneously with transparent status & retryable error notices.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterScreen(
    uiState: MainUiState,
    downloadJobs: List<DownloadJob>,
    transferTelemetry: TransferTelemetry,
    onQueryChanged: (String) -> Unit,
    onSearchFilterSelected: (UnifiedSearchFilter) -> Unit,
    onSubmitOmnibox: () -> Unit,
    onRetryTelegramSearch: () -> Unit,
    onLoadMoreTelegram: () -> Unit,
    onUpdateEngine: () -> Unit,
    onPlaySavedItem: (LibraryEntry.MediaFile) -> Unit,
    onStreamTelegram: (TelegramMediaResult) -> Unit,
    onToggleTelegramSelection: (String) -> Unit,
    onDownloadTelegramBatch: (List<TelegramMediaResult>) -> Unit,
    onOpenArtistDiscography: (CatalogArtist) -> Unit,
    onOpenAlbumDiscography: (CatalogRelease) -> Unit,
    onDownloadCatalogTrack: (CatalogTrack) -> Unit,
    onPreviewCatalogTrack: (CatalogTrack) -> Unit,
    onRetryArtistDiscography: () -> Unit,
    onDismissArtistDiscography: () -> Unit,
    onLoadReleaseTracks: (CatalogRelease) -> Unit,
    onDownloadReleaseTracks: (String, CatalogRelease, List<CatalogTrack>, OutputPreset) -> Unit,
    onDownloadMultipleReleases: (String, List<Pair<CatalogRelease, List<CatalogTrack>>>, OutputPreset) -> Unit,
    onToggleYoutubeSelection: (String) -> Unit,
    onDownloadYoutubeBatch: (OutputPreset) -> Unit,
    onOpenFormatPreview: (url: String, title: String?, uploader: String?, thumb: String?, durationSec: Long?) -> Unit,
    onPreviewYoutubeOnline: (url: String, title: String, audioOnly: Boolean, durationSec: Long?, thumbnailUrl: String?, cachedDirectUrl: String?) -> Unit,
    onDismissPreview: () -> Unit,
    onSelectFormat: (MediaFormatOption) -> Unit,
    onTogglePlaylistEntry: (String) -> Unit,
    onSelectAllPlaylistEntries: (Boolean) -> Unit,
    onCreateFolderQuick: (String) -> String?,
    onCreatePlaylistQuick: (String) -> String?,
    onEnqueueFromPreview: (folderId: String?, playlistId: String?) -> Unit,
    onOpenDownloadsTab: () -> Unit,
    onNavigateToPlayer: () -> Unit,
    onSelectAllSearchResults: (Set<String>, Set<String>, Set<String>) -> Unit = { _, _, _ -> },
    onClearSearchSelection: () -> Unit = {},
    onQuickDownloadYoutube: (SearchResult) -> Unit = {},
    onShareSearchLink: (title: String, link: String) -> Unit = { _, _ -> },
    onQueueTelegramToPlaylist: (TelegramMediaResult, String) -> Unit = { _, _ -> },
    onQueueYoutubeToPlaylist: (SearchResult, String) -> Unit = { _, _ -> },
    onToggleCatalogTrackSelection: (String) -> Unit = {},
    onDownloadCatalogTrackBatch: (OutputPreset) -> Unit = {},
    onQueueCatalogTrackToPlaylist: (CatalogTrack, String) -> Unit = { _, _ -> },
    onSearchFormatFilterSelected: (SearchFormatFilter) -> Unit = {},
    onRemoveRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    onSubmitSuggestionQuery: (String) -> Unit = {},
    onPickTorrentFile: () -> Unit = {},
    onInspectTorrent: (TorrentSearchResult) -> Unit = {},
    onInspectMagnet: (String) -> Unit = {},
    onRetryTorrentInspection: () -> Unit = {},
    onToggleTorrentFile: (Int) -> Unit = {},
    onSelectTorrentFilesFilter: (BatchMediaTypeFilter) -> Unit = {},
    onDismissTorrentInspection: () -> Unit = {},
    onConfirmTorrentDownload: (folderId: String?, uploadToCloud: Boolean) -> Unit = { _, _ -> }
) {
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val accent = MaterialTheme.colorScheme.secondary
    val clipboard = LocalClipboardManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val resultsListState = rememberLazyListState()
    var openMenuKey by remember { mutableStateOf<String?>(null) }
    var playlistTargetTg by remember { mutableStateOf<TelegramMediaResult?>(null) }
    var playlistTargetYt by remember { mutableStateOf<SearchResult?>(null) }
    var playlistTargetCatalog by remember { mutableStateOf<CatalogTrack?>(null) }
    var newPlaylistName by remember { mutableStateOf("") }

    val activeJobs = downloadJobs.filter {
        it.status == DownloadJobStatus.RUNNING ||
            it.status == DownloadJobStatus.QUEUED ||
            it.status == DownloadJobStatus.VERIFYING
    }
    val tgState = uiState.telegramSearchState
    var batchYoutubePreset by remember(uiState.defaultPreset) {
        mutableStateOf(uiState.defaultPreset)
    }

    val hasAnySelection = uiState.selectedTelegramIds.isNotEmpty() ||
        uiState.selectedYoutubeIds.isNotEmpty() ||
        uiState.selectedCatalogTrackIds.isNotEmpty()

    BackHandler(
        enabled = playlistTargetTg != null ||
            playlistTargetYt != null ||
            playlistTargetCatalog != null ||
            uiState.torrentInspection != null ||
            uiState.preview != null ||
            uiState.selectedArtist != null ||
            hasAnySelection ||
            uiState.query.isNotEmpty()
    ) {
        when {
            playlistTargetTg != null || playlistTargetYt != null || playlistTargetCatalog != null -> {
                playlistTargetTg = null
                playlistTargetYt = null
                playlistTargetCatalog = null
                newPlaylistName = ""
            }
            uiState.torrentInspection != null -> onDismissTorrentInspection()
            uiState.preview != null -> onDismissPreview()
            uiState.selectedArtist != null -> onDismissArtistDiscography()
            hasAnySelection -> onClearSearchSelection()
            uiState.query.isNotEmpty() -> onQueryChanged("")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineSmall,
                color = onBg,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            )
            if (activeJobs.isNotEmpty()) {
                val avg = activeJobs.map { it.progressPercent }.average().toInt()
                val speedSummary = buildList {
                    if (transferTelemetry.downloadBytesPerSec > 0L) {
                        add("↓ ${formatSpeedBps(transferTelemetry.downloadBytesPerSec)}")
                    }
                    if (transferTelemetry.uploadBytesPerSec > 0L) {
                        add("↑ ${formatSpeedBps(transferTelemetry.uploadBytesPerSec)}")
                    }
                }.joinToString(" · ")
                TextButton(onClick = onOpenDownloadsTab) {
                    Text(
                        text = if (speedSummary.isNotBlank()) {
                            "${activeJobs.size} active · $speedSummary"
                        } else {
                            "${activeJobs.size} active · $avg%"
                        },
                        style = MaterialTheme.typography.labelMedium.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        ),
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (activeJobs.isNotEmpty()) {
            val targetAvg = (activeJobs.map { it.progressPercent }.average() / 100.0).toFloat().coerceIn(0f, 1f)
            val smoothAvg by animateFloatAsState(
                targetValue = targetAvg,
                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                label = "search_header_progress"
            )
            LinearProgressIndicator(
                progress = { smoothAvg },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .clickable { onOpenDownloadsTab() },
                color = accent,
                trackColor = onBg.copy(alpha = 0.08f)
            )
        } else {
            Spacer(Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = onQueryChanged,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(searchFocusRequester),
                placeholder = {
                    Text(
                        when (uiState.searchFilter) {
                            UnifiedSearchFilter.TELEGRAM -> "Paste t.me/ link or search Telegram"
                            UnifiedSearchFilter.ARTISTS -> "Type an artist name"
                            UnifiedSearchFilter.TRACKS -> "Search a song or track"
                            UnifiedSearchFilter.YOUTUBE -> "Paste YouTube link or search"
                            UnifiedSearchFilter.TORRENTS -> "Search torrents or paste magnet:? link"
                            else -> "Artist, song, t.me/, YouTube, magnet:?"
                        },
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = muted)
                },
                trailingIcon = {
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChanged("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = muted)
                        }
                    } else {
                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotBlank()) {
                                    onQueryChanged(pasted)
                                    onSubmitOmnibox()
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste link", tint = muted, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent.copy(alpha = 0.55f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = surface,
                    unfocusedContainerColor = surface,
                    focusedTextColor = onBg,
                    unfocusedTextColor = onBg
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(onSearch = { onSubmitOmnibox() })
            )
            Surface(
                onClick = onPickTorrentFile,
                shape = RoundedCornerShape(14.dp),
                color = surface,
                modifier = Modifier
                    .size(52.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Outlined.InsertDriveFile,
                        contentDescription = "Open .torrent file",
                        tint = accent,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        if (!uiState.engineOutdatedPrompt.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            val isUpdating = uiState.engineUpdateState == EngineUpdateState.UPDATING
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Refresh, null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = uiState.engineOutdatedPrompt,
                    style = MaterialTheme.typography.labelSmall,
                    color = onBg,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = onUpdateEngine,
                    enabled = !isUpdating,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isUpdating) "Updating…" else "Update Engine",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }
        }

        if (!uiState.errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(uiState.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        Spacer(Modifier.height(10.dp))

        if (uiState.query.isBlank()) {
            val clipText = remember { clipboard.getText()?.text?.trim().orEmpty() }
            val isClipMagnet = TorrentEngine.isMagnetUri(clipText) || TorrentEngine.isTorrentUrl(clipText)
            val isClipWeb = !isClipMagnet && DownloadEngine.extractWebMediaUrl(clipText) != null

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isClipMagnet || isClipWeb) {
                    item(key = "clipboard_detected") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                                .clickable {
                                    if (isClipMagnet) {
                                        onInspectMagnet(clipText)
                                    } else {
                                        onQueryChanged(clipText)
                                        onSubmitOmnibox()
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.Link, null, tint = accent, modifier = Modifier.size(19.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isClipMagnet) "Magnet / Torrent Link Detected" else "Media Link Ready in Clipboard",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = onBg,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (isClipMagnet) TorrentEngine.extractMagnetTitle(clipText) else clipText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isClipMagnet) "Inspect" else "Open",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (uiState.recentSearches.isNotEmpty()) {
                    item(key = "recent_searches_block") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SectionLabel("Recent Searches")
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.clickable { onClearRecentSearches() }
                                )
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(uiState.recentSearches, key = { "rec_$it" }) { recent ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = surface,
                                        modifier = Modifier
                                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                            .clickable { onSubmitSuggestionQuery(recent) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Outlined.History, null, tint = muted, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = recent,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = onBg,
                                                maxLines = 1
                                            )
                                            Spacer(Modifier.width(2.dp))
                                            IconButton(
                                                onClick = { onRemoveRecentSearch(recent) },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(Icons.Outlined.Close, "Remove recent", tint = muted, modifier = Modifier.size(13.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "torrent_quick_open") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    ) {
                        DiscoverySourceRow(
                            title = "Inspect a .torrent File",
                            subtitle = "Pick specific audio or video files inside any torrent via aria2c",
                            icon = Icons.Outlined.FolderOpen,
                            accentColor = accent,
                            onClick = onPickTorrentFile
                        )
                    }
                }

                if (uiState.allItems.isNotEmpty()) {
                    item(key = "home_recent_shelf") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionLabel("Recently Saved")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(uiState.allItems.take(8), key = { "card_${it.id}" }) { item ->
                                    Column(
                                        modifier = Modifier
                                            .width(128.dp)
                                            .clickable {
                                                onPlaySavedItem(item)
                                                onNavigateToPlayer()
                                            }
                                    ) {
                                        ArtworkThumb(
                                            title = item.name.substringBeforeLast('.'),
                                            thumbnailUrl = item.thumbnailUrl,
                                            miniThumbnailBase64 = item.miniThumbnailBase64,
                                            isVideo = item.isVideo,
                                            size = 128.dp,
                                            cornerRadius = 14.dp
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = item.name.substringBeforeLast('.'),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = onBg,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.extension.uppercase()} · ${if (item.telegramRecord != null) "Cloud" else "Local"}",
                                            style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                                            color = muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val showCatalogCarousels = uiState.searchFilter == UnifiedSearchFilter.ALL &&
                uiState.searchFormatFilter == SearchFormatFilter.ALL &&
                (uiState.catalogResult.artists.isNotEmpty() || uiState.catalogResult.albums.isNotEmpty())

            val filteredEntries = remember(
                uiState.rankedResults,
                uiState.searchFilter,
                uiState.searchFormatFilter,
                showCatalogCarousels
            ) {
                val sourceFiltered = when (uiState.searchFilter) {
                    UnifiedSearchFilter.ALL -> {
                        if (showCatalogCarousels) {
                            uiState.rankedResults.filterNot {
                                it is UnifiedSearchEntry.ArtistItem || it is UnifiedSearchEntry.AlbumItem
                            }
                        } else {
                            uiState.rankedResults
                        }
                    }
                    UnifiedSearchFilter.TOP_MATCH -> uiState.rankedResults.take(8)
                    UnifiedSearchFilter.ARTISTS -> uiState.rankedResults.filterIsInstance<UnifiedSearchEntry.ArtistItem>()
                    UnifiedSearchFilter.ALBUMS -> uiState.rankedResults.filterIsInstance<UnifiedSearchEntry.AlbumItem>()
                    UnifiedSearchFilter.TRACKS -> uiState.rankedResults.filterIsInstance<UnifiedSearchEntry.CatalogTrackItem>()
                    UnifiedSearchFilter.AUDIO -> uiState.rankedResults.filter { it.isAudio }
                    UnifiedSearchFilter.VIDEO -> uiState.rankedResults.filter { it.isVideo }
                    UnifiedSearchFilter.TELEGRAM -> uiState.rankedResults.filterIsInstance<UnifiedSearchEntry.TelegramItem>()
                    UnifiedSearchFilter.YOUTUBE -> uiState.rankedResults.filterIsInstance<UnifiedSearchEntry.YoutubeItem>()
                    UnifiedSearchFilter.TORRENTS -> uiState.rankedResults.filterIsInstance<UnifiedSearchEntry.TorrentItem>()
                    UnifiedSearchFilter.LIBRARY -> uiState.rankedResults.filterIsInstance<UnifiedSearchEntry.SavedItem>()
                }
                if (uiState.searchFormatFilter == SearchFormatFilter.ALL) {
                    sourceFiltered
                } else {
                    sourceFiltered.filter { matchesFormatFilter(it, uiState.searchFormatFilter) }
                }
            }
            val topKey = filteredEntries.firstOrNull()?.takeIf { it.score >= 60 }?.key
            val showTelegramNotices = uiState.searchFilter == UnifiedSearchFilter.ALL ||
                uiState.searchFilter == UnifiedSearchFilter.TOP_MATCH ||
                uiState.searchFilter == UnifiedSearchFilter.TELEGRAM ||
                uiState.searchFilter == UnifiedSearchFilter.TORRENTS ||
                uiState.searchFilter == UnifiedSearchFilter.AUDIO ||
                uiState.searchFilter == UnifiedSearchFilter.VIDEO

            // Primary Source Filter Strip
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(UnifiedSearchFilter.entries, key = { "src_${it.name}" }) { filter ->
                    val selected = uiState.searchFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { onSearchFilterSelected(filter) },
                        label = {
                            Text(
                                text = filter.label,
                                maxLines = 1,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.2f),
                            selectedLabelColor = onBg
                        )
                    )
                }
            }

            // Secondary File Format Filter Strip
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(top = 2.dp, bottom = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(SearchFormatFilter.entries, key = { "fmt_${it.name}" }) { fmt ->
                    val selected = uiState.searchFormatFilter == fmt
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) onBg.copy(alpha = 0.14f) else Color.Transparent)
                            .border(
                                1.dp,
                                if (selected) onBg.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onSearchFormatFilterSelected(fmt) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = fmt.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) onBg else muted,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            LazyColumn(
                state = resultsListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp)
            ) {
                if (showTelegramNotices && (!tgState.errorMessage.isNullOrBlank() || tgState.isLoading || uiState.isCatalogLoading || uiState.isTorrentSearching || !tgState.statusNote.isNullOrBlank())) {
                    item(key = "tg_notice") {
                        if (tgState.isLoading || uiState.isCatalogLoading || uiState.isTorrentSearching) {
                            Text(
                                text = when {
                                    uiState.isCatalogLoading && tgState.isLoading && uiState.isTorrentSearching -> "Searching catalog, Telegram, YouTube & torrents…"
                                    uiState.isTorrentSearching && uiState.searchFilter == UnifiedSearchFilter.TORRENTS -> "Searching torrent index…"
                                    uiState.isCatalogLoading -> "Searching music catalog…"
                                    else -> "Scanning Telegram, YouTube & torrents…"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        } else if (!tgState.statusNote.isNullOrBlank()) {
                            Text(
                                text = tgState.statusNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = muted,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        if (!tgState.errorMessage.isNullOrBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.11f))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = tgState.errorMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRetryTelegramSearch, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                    Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                if (showCatalogCarousels && uiState.catalogResult.artists.isNotEmpty()) {
                    item(key = "catalog_artists_carousel") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionLabel("Top Artists")
                            if (uiState.catalogResult.artists.size > 1) {
                                Text(
                                    text = "See all",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.clickable { onSearchFilterSelected(UnifiedSearchFilter.ARTISTS) }
                                )
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 14.dp)
                        ) {
                            items(uiState.catalogResult.artists.take(8), key = { "ca_${it.source.name}_${it.id}" }) { artist ->
                                CatalogArtistCard(
                                    artist = artist,
                                    onClick = { onOpenArtistDiscography(artist) }
                                )
                            }
                        }
                    }
                }

                if (showCatalogCarousels && uiState.catalogResult.albums.isNotEmpty()) {
                    item(key = "catalog_albums_carousel") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionLabel("Official Albums & Singles")
                            if (uiState.catalogResult.albums.size > 1) {
                                Text(
                                    text = "See all",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.clickable { onSearchFilterSelected(UnifiedSearchFilter.ALBUMS) }
                                )
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 14.dp)
                        ) {
                            items(uiState.catalogResult.albums.take(10), key = { "calb_${it.source.name}_${it.id}" }) { release ->
                                CatalogAlbumCard(
                                    release = release,
                                    onClick = { onOpenAlbumDiscography(release) }
                                )
                            }
                        }
                    }
                }

                if ((uiState.isSearching || uiState.isCatalogLoading || tgState.isLoading) && filteredEntries.isEmpty() && !showCatalogCarousels) {
                    items(4) {
                        SkeletonResultRow()
                    }
                } else if (filteredEntries.isEmpty() && !showCatalogCarousels) {
                    item(key = "empty_filtered") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No ${uiState.searchFilter.label.lowercase()} matches for \"${uiState.query.trim()}\".",
                                style = MaterialTheme.typography.bodySmall,
                                color = muted
                            )
                        }
                    }
                }

                val visibleTgIds = filteredEntries
                    .filterIsInstance<UnifiedSearchEntry.TelegramItem>()
                    .map { it.item.id }
                    .toSet()
                val visibleYtIds = filteredEntries
                    .filterIsInstance<UnifiedSearchEntry.YoutubeItem>()
                    .map { it.item.id }
                    .toSet()
                val visibleCatIds = filteredEntries
                    .filterIsInstance<UnifiedSearchEntry.CatalogTrackItem>()
                    .map { it.item.id }
                    .toSet()
                val totalSelectableCount = visibleTgIds.size + visibleYtIds.size + visibleCatIds.size
                val selectedVisibleCount =
                    visibleTgIds.count { it in uiState.selectedTelegramIds } +
                    visibleYtIds.count { it in uiState.selectedYoutubeIds } +
                    visibleCatIds.count { it in uiState.selectedCatalogTrackIds }
                val totalSelectedCount = uiState.selectedTelegramIds.size +
                    uiState.selectedYoutubeIds.size +
                    uiState.selectedCatalogTrackIds.size
                val allVisibleSelected = totalSelectableCount > 0 &&
                    visibleTgIds.all { it in uiState.selectedTelegramIds } &&
                    visibleYtIds.all { it in uiState.selectedYoutubeIds } &&
                    visibleCatIds.all { it in uiState.selectedCatalogTrackIds }

                if (totalSelectedCount > 0 && totalSelectableCount > 0) {
                    item(key = "contextual_select_all") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent.copy(alpha = 0.12f))
                                .clickable {
                                    if (allVisibleSelected) onClearSearchSelection()
                                    else onSelectAllSearchResults(visibleTgIds, visibleYtIds, visibleCatIds)
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        if (allVisibleSelected) onClearSearchSelection()
                                        else onSelectAllSearchResults(visibleTgIds, visibleYtIds, visibleCatIds)
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = if (allVisibleSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                        contentDescription = if (allVisibleSelected) "Deselect all" else "Select all",
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = if (allVisibleSelected) "All selected ($selectedVisibleCount / $totalSelectableCount)"
                                    else "Select all ($selectedVisibleCount / $totalSelectableCount)",
                                    style = MaterialTheme.typography.labelLarge.merge(
                                        TextStyle(fontFeatureSettings = "tnum")
                                    ),
                                    color = onBg,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = onClearSearchSelection) {
                                Text("Clear", color = muted, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                items(filteredEntries, key = { it.key }) { entry ->
                    val isTopMatch = entry.key == topKey
                    when (entry) {
                        is UnifiedSearchEntry.ArtistItem -> {
                            val artist = entry.item
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenArtistDiscography(artist) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkThumb(
                                    title = artist.name,
                                    thumbnailUrl = artist.artworkUrl,
                                    isVideo = false,
                                    size = 48.dp,
                                    cornerRadius = 24.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = artist.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = onBg,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = listOfNotNull(
                                            if (isTopMatch) "Top match" else "Artist",
                                            "Browse discography",
                                            artist.albumCount.takeIf { it > 0 }?.let { "$it releases" }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isTopMatch) accent else muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    Icons.Outlined.ChevronRight,
                                    contentDescription = "Open discography",
                                    tint = muted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                        }
                        is UnifiedSearchEntry.AlbumItem -> {
                            val release = entry.item
                            val typeLabel = when (release.type) {
                                ReleaseType.ALBUM -> "Album"
                                ReleaseType.EP -> "EP"
                                ReleaseType.SINGLE -> "Single"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenAlbumDiscography(release) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkThumb(
                                    title = release.title,
                                    thumbnailUrl = release.artworkUrl,
                                    isVideo = false,
                                    size = 50.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = release.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = onBg,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = listOfNotNull(
                                            if (isTopMatch) "Top match" else null,
                                            typeLabel,
                                            release.artistName,
                                            release.releaseYear,
                                            release.trackCount.takeIf { it > 0 }?.let { "$it tracks" }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall.merge(
                                            TextStyle(fontFeatureSettings = "tnum")
                                        ),
                                        color = if (isTopMatch) accent else muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    Icons.Outlined.ChevronRight,
                                    contentDescription = "Open album",
                                    tint = muted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                        }
                        is UnifiedSearchEntry.CatalogTrackItem -> {
                            val track = entry.item
                            val checked = track.id in uiState.selectedCatalogTrackIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPreviewCatalogTrack(track)
                                        onNavigateToPlayer()
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        openMenuKey = null
                                        onToggleCatalogTrackSelection(track.id)
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = if (checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                        contentDescription = if (checked) "Deselect track" else "Select track",
                                        tint = if (checked) accent else muted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                ArtworkThumb(
                                    title = track.title,
                                    thumbnailUrl = track.artworkUrl,
                                    isVideo = false,
                                    size = 46.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = onBg,
                                        fontWeight = if (isTopMatch) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = listOfNotNull(
                                            if (isTopMatch) "Top match" else null,
                                            track.source.label,
                                            track.artist,
                                            track.albumTitle.takeIf { it.isNotBlank() },
                                            formatDurationSec(track.durationSeconds).takeIf { it.isNotBlank() }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall.merge(
                                            TextStyle(fontFeatureSettings = "tnum")
                                        ),
                                        color = if (isTopMatch) accent else muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = {
                                            openMenuKey = if (openMenuKey == entry.key) null else entry.key
                                        },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.MoreVert,
                                            contentDescription = "More options",
                                            tint = muted
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = openMenuKey == entry.key,
                                        onDismissRequest = { openMenuKey = null }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Play / stream") },
                                            leadingIcon = { Icon(Icons.Outlined.PlayArrow, null) },
                                            onClick = {
                                                openMenuKey = null
                                                onPreviewCatalogTrack(track)
                                                onNavigateToPlayer()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                val presetLabel = if (uiState.defaultPreset.extension == "mp4") OutputPreset.AUDIO_MP3_320.label else uiState.defaultPreset.label
                                                Text("Download ($presetLabel)")
                                            },
                                            leadingIcon = { Icon(Icons.Outlined.Download, null) },
                                            onClick = {
                                                openMenuKey = null
                                                onDownloadCatalogTrack(track)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Add to playlist…") },
                                            leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, null) },
                                            onClick = {
                                                openMenuKey = null
                                                playlistTargetCatalog = track
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Share link") },
                                            leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                            onClick = {
                                                openMenuKey = null
                                                val shareUrl = track.directStreamUrl?.takeIf { it.startsWith("http", ignoreCase = true) }
                                                    ?: "https://www.deezer.com/search/${java.net.URLEncoder.encode("${track.artist} ${track.title}", "UTF-8")}"
                                                onShareSearchLink(track.title, shareUrl)
                                            }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                        }
                        is UnifiedSearchEntry.SavedItem -> {
                            val item = entry.item
                            MediaResultRow(
                                title = item.name.substringBeforeLast('.'),
                                subtitle = listOfNotNull(
                                    if (isTopMatch) "Top match" else null,
                                    "Library",
                                    item.extension.uppercase(),
                                    item.albumName,
                                    if (item.telegramRecord != null) "TeleTube Cloud" else "Local"
                                ).joinToString(" · "),
                                isVideo = item.isVideo,
                                thumbnailUrl = item.thumbnailUrl,
                                miniThumbnailBase64 = item.miniThumbnailBase64,
                                emphasizeTopMatch = isTopMatch,
                                onClick = {
                                    onPlaySavedItem(item)
                                    onNavigateToPlayer()
                                }
                            )
                            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                        }
                        is UnifiedSearchEntry.TelegramItem -> {
                            val tg = entry.item
                            val checked = tg.id in uiState.selectedTelegramIds
                            val sourceLabel = when {
                                tg.isInSavedMessages -> "Saved Messages"
                                tg.isPublicChannel -> "Public · ${tg.chatTitle}"
                                else -> tg.chatTitle
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onStreamTelegram(tg)
                                        onNavigateToPlayer()
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onToggleTelegramSelection(tg.id) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = if (checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                        contentDescription = "Select file",
                                        tint = if (checked) accent else muted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                ArtworkThumb(
                                    title = tg.title,
                                    thumbnailUrl = tg.thumbnailLocalPath,
                                    miniThumbnailBase64 = tg.miniThumbnailBase64,
                                    isVideo = tg.isVideo,
                                    size = 48.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tg.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = onBg,
                                        fontWeight = if (isTopMatch) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = listOfNotNull(
                                            if (isTopMatch) "Top match" else null,
                                            sourceLabel,
                                            if (tg.isDocumentMedia) "${tg.extension.uppercase()} File" else tg.extension.uppercase(),
                                            formatDurationSec(tg.durationSeconds).takeIf { it.isNotBlank() },
                                            formatFileBytes(tg.sizeBytes).takeIf { tg.sizeBytes > 0L }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall.merge(
                                            TextStyle(fontFeatureSettings = "tnum")
                                        ),
                                        color = if (isTopMatch) accent else muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = { openMenuKey = entry.key },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.MoreVert,
                                            contentDescription = "More actions",
                                            tint = muted
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = openMenuKey == entry.key,
                                        onDismissRequest = { openMenuKey = null }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Play / stream") },
                                            leadingIcon = { Icon(Icons.Outlined.PlayArrow, null) },
                                            onClick = {
                                                openMenuKey = null
                                                onStreamTelegram(tg)
                                                onNavigateToPlayer()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Download") },
                                            leadingIcon = { Icon(Icons.Outlined.Download, null) },
                                            onClick = {
                                                openMenuKey = null
                                                onDownloadTelegramBatch(listOf(tg))
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Preview & details") },
                                            leadingIcon = { Icon(Icons.Outlined.MoreHoriz, null) },
                                            onClick = {
                                                openMenuKey = null
                                                onStreamTelegram(tg)
                                                onNavigateToPlayer()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Add to playlist…") },
                                            leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, null) },
                                            onClick = {
                                                openMenuKey = null
                                                playlistTargetTg = tg
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Share link") },
                                            leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                            onClick = {
                                                openMenuKey = null
                                                val link = "https://t.me/c/${tg.chatId.toString().removePrefix("-100")}/${tg.messageId}"
                                                onShareSearchLink(tg.title, link)
                                            }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                        }
                        is UnifiedSearchEntry.YoutubeItem -> {
                            val res = entry.item
                            val checked = res.id in uiState.selectedYoutubeIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenFormatPreview(
                                            res.url,
                                            res.title,
                                            res.channel,
                                            res.thumbnailUrl,
                                            res.durationSeconds
                                        )
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onToggleYoutubeSelection(res.id) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = if (checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                        contentDescription = "Select YouTube item",
                                        tint = if (checked) accent else muted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                ArtworkThumb(
                                    title = res.title,
                                    thumbnailUrl = res.thumbnailUrl,
                                    isVideo = true,
                                    size = 48.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = res.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = onBg,
                                        fontWeight = if (isTopMatch) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = listOfNotNull(
                                            if (isTopMatch) "Top match" else null,
                                            "YouTube",
                                            res.channel,
                                            formatDurationSec(res.durationSeconds).takeIf { it.isNotBlank() }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall.merge(
                                            TextStyle(fontFeatureSettings = "tnum")
                                        ),
                                        color = if (isTopMatch) accent else muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box {
                                    IconButton(
                                        onClick = { openMenuKey = entry.key },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.MoreVert,
                                            contentDescription = "More actions",
                                            tint = muted
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = openMenuKey == entry.key,
                                        onDismissRequest = { openMenuKey = null }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Play / stream") },
                                            leadingIcon = { Icon(Icons.Outlined.PlayArrow, null) },
                                            onClick = {
                                                openMenuKey = null
                                                onPreviewYoutubeOnline(
                                                    res.url,
                                                    res.title,
                                                    false,
                                                    res.durationSeconds,
                                                    res.thumbnailUrl,
                                                    null
                                                )
                                                onNavigateToPlayer()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Download (${uiState.defaultPreset.label})") },
                                            leadingIcon = { Icon(Icons.Outlined.Download, null) },
                                            onClick = {
                                                openMenuKey = null
                                                onQuickDownloadYoutube(res)
                                                onOpenDownloadsTab()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Preview & formats…") },
                                            leadingIcon = { Icon(Icons.Outlined.MoreHoriz, null) },
                                            onClick = {
                                                openMenuKey = null
                                                onOpenFormatPreview(
                                                    res.url,
                                                    res.title,
                                                    res.channel,
                                                    res.thumbnailUrl,
                                                    res.durationSeconds
                                                )
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Add to playlist…") },
                                            leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, null) },
                                            onClick = {
                                                openMenuKey = null
                                                playlistTargetYt = res
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Share link") },
                                            leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                            onClick = {
                                                openMenuKey = null
                                                onShareSearchLink(res.title, res.url)
                                            }
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                        }
                        is UnifiedSearchEntry.TorrentItem -> {
                            val tor = entry.item
                            val meta = listOfNotNull(
                                if (isTopMatch) "Top match" else null,
                                "Torrent",
                                tor.categoryHint,
                                formatFileBytes(tor.totalSizeBytes).takeIf { tor.totalSizeBytes > 0L },
                                if (tor.seeders > 0) "${tor.seeders} seeds" else null,
                                tor.fileCount.takeIf { it > 0 }?.let { "$it files" }
                            ).joinToString(" · ")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onInspectTorrent(tor) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (tor.categoryHint.equals("Audio", true)) {
                                            Icons.Outlined.AudioFile
                                        } else {
                                            Icons.Outlined.VideoLibrary
                                        },
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tor.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = onBg,
                                        fontWeight = if (isTopMatch) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall.merge(
                                            TextStyle(fontFeatureSettings = "tnum")
                                        ),
                                        color = if (isTopMatch) accent else muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = { onInspectTorrent(tor) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Files",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                        }
                    }
                }

                if (showTelegramNotices && (tgState.hasMore || tgState.isLoadingMore)) {
                    item(key = "tg_load_more") {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onLoadMoreTelegram,
                            enabled = !tgState.isLoadingMore,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (tgState.isLoadingMore) "Scanning more channels…" else "Load More Telegram Results",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
        } // end Column

        // Unified Docked Selection Bar (replaces scattered mid-screen batch boxes)
        val hasTgSelection = uiState.selectedTelegramIds.isNotEmpty()
        val hasYtSelection = uiState.selectedYoutubeIds.isNotEmpty()
        val hasCatSelection = uiState.selectedCatalogTrackIds.isNotEmpty()
        if (hasTgSelection || hasYtSelection || hasCatSelection) {
            val tgChosen = if (hasTgSelection) {
                uiState.telegramResults.filter { it.id in uiState.selectedTelegramIds }
            } else emptyList()
            val ytCount = uiState.selectedYoutubeIds.size
            val catCount = uiState.selectedCatalogTrackIds.size
            val quickPresets = remember(hasYtSelection) {
                if (hasYtSelection) {
                    listOf(
                        OutputPreset.AUDIO_FLAC,
                        OutputPreset.AUDIO_OPUS_160,
                        OutputPreset.AUDIO_MP3_320,
                        OutputPreset.AUDIO_M4A,
                        OutputPreset.VIDEO_720P,
                        OutputPreset.VIDEO_1080P
                    )
                } else {
                    listOf(
                        OutputPreset.AUDIO_FLAC,
                        OutputPreset.AUDIO_OPUS_160,
                        OutputPreset.AUDIO_MP3_320,
                        OutputPreset.AUDIO_M4A
                    )
                }
            }
            val effectiveCatPreset = if (batchYoutubePreset.extension == "mp4") {
                OutputPreset.AUDIO_MP3_320
            } else batchYoutubePreset
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasYtSelection || hasCatSelection) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(quickPresets, key = { it.id }) { p ->
                                val chosen = if (hasYtSelection) batchYoutubePreset == p else effectiveCatPreset == p
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (chosen) accent.copy(alpha = 0.22f)
                                            else surface
                                        )
                                        .border(
                                            1.dp,
                                            if (chosen) accent else MaterialTheme.colorScheme.outline,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { batchYoutubePreset = p }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = p.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (chosen) onBg else muted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val totalPicked = tgChosen.size + ytCount + catCount
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "$totalPicked selected",
                                style = MaterialTheme.typography.labelLarge.merge(
                                    TextStyle(fontFeatureSettings = "tnum")
                                ),
                                color = onBg,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(onClick = onClearSearchSelection) {
                                Text("Clear", color = muted, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Button(
                            onClick = {
                                if (tgChosen.isNotEmpty()) onDownloadTelegramBatch(tgChosen)
                                if (ytCount > 0) onDownloadYoutubeBatch(batchYoutubePreset)
                                if (catCount > 0) onDownloadCatalogTrackBatch(effectiveCatPreset)
                            },
                            modifier = Modifier.height(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    ytCount > 0 && tgChosen.isEmpty() && catCount == 0 -> "Download (${batchYoutubePreset.label})"
                                    catCount > 0 && tgChosen.isEmpty() && ytCount == 0 -> "Download (${effectiveCatPreset.label})"
                                    else -> "Download All"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    } // end Box

    val activePlaylistTargetTitle = playlistTargetTg?.title ?: playlistTargetYt?.title ?: playlistTargetCatalog?.title
    if (activePlaylistTargetTitle != null) {
        AlertDialog(
            onDismissRequest = {
                playlistTargetTg = null
                playlistTargetYt = null
                playlistTargetCatalog = null
                newPlaylistName = ""
            },
            title = { Text("Add to playlist", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = activePlaylistTargetTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    uiState.playlists.forEach { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    playlistTargetTg?.let { onQueueTelegramToPlaylist(it, pl.id) }
                                    playlistTargetYt?.let { onQueueYoutubeToPlaylist(it, pl.id) }
                                    playlistTargetCatalog?.let { onQueueCatalogTrackToPlaylist(it, pl.id) }
                                    playlistTargetTg = null
                                    playlistTargetYt = null
                                    playlistTargetCatalog = null
                                    newPlaylistName = ""
                                    onOpenDownloadsTab()
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.PlaylistPlay, null, tint = accent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(pl.name, style = MaterialTheme.typography.bodyMedium, color = onBg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        singleLine = true,
                        placeholder = { Text("New playlist name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newPlaylistName.isNotBlank(),
                    onClick = {
                        val createdId = onCreatePlaylistQuick(newPlaylistName.trim())
                        if (createdId != null) {
                            playlistTargetTg?.let { onQueueTelegramToPlaylist(it, createdId) }
                            playlistTargetYt?.let { onQueueYoutubeToPlaylist(it, createdId) }
                            playlistTargetCatalog?.let { onQueueCatalogTrackToPlaylist(it, createdId) }
                            onOpenDownloadsTab()
                        }
                        playlistTargetTg = null
                        playlistTargetYt = null
                        playlistTargetCatalog = null
                        newPlaylistName = ""
                    }
                ) {
                    Text("Create & Add")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    playlistTargetTg = null
                    playlistTargetYt = null
                    playlistTargetCatalog = null
                    newPlaylistName = ""
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    val preview = uiState.preview
    if (preview != null) {
        ModalBottomSheet(
            onDismissRequest = onDismissPreview,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = surface
        ) {
            PreviewAndFileSelectionSheet(
                preview = preview,
                isLoadingDetails = uiState.previewLoading,
                selectedFormat = uiState.selectedFormat,
                selectedEntryIds = uiState.selectedPlaylistEntryIds,
                folders = uiState.folders,
                playlists = uiState.playlists,
                onSelectFormat = onSelectFormat,
                onToggleEntry = onTogglePlaylistEntry,
                onSelectAllEntries = onSelectAllPlaylistEntries,
                onCreateFolderQuick = onCreateFolderQuick,
                onCreatePlaylistQuick = onCreatePlaylistQuick,
                onPreviewOnline = {
                    val audioOnly = uiState.selectedFormat?.isVideo == false
                    val cachedDirect = if (audioOnly) preview.directAudioUrl else preview.directStreamUrl
                    onPreviewYoutubeOnline(
                        preview.url,
                        preview.title,
                        audioOnly,
                        preview.durationSeconds,
                        preview.thumbnailUrl,
                        cachedDirect
                    )
                    onDismissPreview()
                    onNavigateToPlayer()
                },
                onConfirmDownload = onEnqueueFromPreview
            )
        }
    }

    val selectedArtist = uiState.selectedArtist
    if (selectedArtist != null) {
        ModalBottomSheet(
            onDismissRequest = onDismissArtistDiscography,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = surface
        ) {
            ArtistDiscographySheetContent(
                artist = selectedArtist,
                releases = uiState.artistReleases,
                isLoading = uiState.artistReleasesLoading,
                errorMessage = uiState.artistReleasesError,
                initialExpandedReleaseId = uiState.initialExpandedReleaseId,
                albumTracksCache = uiState.albumTracksCache,
                loadingAlbumIds = uiState.loadingAlbumIds,
                defaultPreset = uiState.defaultPreset,
                onRetry = onRetryArtistDiscography,
                onExpandRelease = onLoadReleaseTracks,
                onDownloadTracks = { artistName, release, tracks, preset ->
                    onDownloadReleaseTracks(artistName, release, tracks, preset)
                },
                onDownloadMultipleReleases = { artistName, selections, preset ->
                    onDownloadMultipleReleases(artistName, selections, preset)
                },
                onClose = onDismissArtistDiscography
            )
        }
    }

    val torrentInspection = uiState.torrentInspection
    if (torrentInspection != null) {
        ModalBottomSheet(
            onDismissRequest = onDismissTorrentInspection,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = surface
        ) {
            TorrentInspectionSheetContent(
                inspection = torrentInspection,
                folders = uiState.folders,
                defaultUploadToCloud = uiState.autoUploadToSavedMessages,
                onRetry = onRetryTorrentInspection,
                onToggleFile = onToggleTorrentFile,
                onSelectFilter = onSelectTorrentFilesFilter,
                onCreateFolderQuick = onCreateFolderQuick,
                onConfirmDownload = { fId, uploadToCloud ->
                    onConfirmTorrentDownload(fId, uploadToCloud)
                    onOpenDownloadsTab()
                }
            )
        }
    }
}

private fun matchesFormatFilter(entry: UnifiedSearchEntry, fmt: SearchFormatFilter): Boolean {
    if (fmt == SearchFormatFilter.ALL) return true
    if (fmt == SearchFormatFilter.AUDIO) return entry.isAudio
    if (fmt == SearchFormatFilter.VIDEO) return entry.isVideo
    return when (entry) {
        is UnifiedSearchEntry.SavedItem -> entry.item.extension.lowercase() in fmt.extensions
        is UnifiedSearchEntry.TelegramItem -> entry.item.extension.lowercase() in fmt.extensions
        is UnifiedSearchEntry.TorrentItem -> {
            val tor = entry.item
            if (tor.preloadedFiles.isNotEmpty()) {
                tor.preloadedFiles.any { it.extension.lowercase() in fmt.extensions }
            } else {
                val lower = tor.title.lowercase()
                val titleHit = fmt.extensions.any { ext -> Regex("""\b$ext\b""").containsMatchIn(lower) }
                if (titleHit) true
                else when {
                    tor.categoryHint.equals("Audio", ignoreCase = true) ->
                        fmt in setOf(SearchFormatFilter.MP3, SearchFormatFilter.M4A, SearchFormatFilter.FLAC)
                    tor.categoryHint.equals("Video", ignoreCase = true) ->
                        fmt in setOf(SearchFormatFilter.MP4, SearchFormatFilter.MKV)
                    else -> false
                }
            }
        }
        is UnifiedSearchEntry.YoutubeItem -> fmt in setOf(
            SearchFormatFilter.MP3,
            SearchFormatFilter.M4A,
            SearchFormatFilter.FLAC,
            SearchFormatFilter.MP4
        )
        is UnifiedSearchEntry.ArtistItem,
        is UnifiedSearchEntry.AlbumItem,
        is UnifiedSearchEntry.CatalogTrackItem -> fmt in setOf(
            SearchFormatFilter.MP3,
            SearchFormatFilter.M4A,
            SearchFormatFilter.FLAC
        )
    }
}

@Composable
private fun TorrentInspectionSheetContent(
    inspection: TorrentInspectionState,
    folders: List<MediaFolder>,
    defaultUploadToCloud: Boolean,
    onRetry: () -> Unit,
    onToggleFile: (Int) -> Unit,
    onSelectFilter: (BatchMediaTypeFilter) -> Unit,
    onCreateFolderQuick: (String) -> String?,
    onConfirmDownload: (folderId: String?, uploadToCloud: Boolean) -> Unit
) {
    var chosenFolderId by remember { mutableStateOf<String?>(null) }
    var uploadToCloud by remember(defaultUploadToCloud) { mutableStateOf(defaultUploadToCloud) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }

    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val accent = MaterialTheme.colorScheme.secondary

    val selectedFiles = inspection.files.filter { it.selected }
    val selectedBytes = selectedFiles.sumOf { it.sizeBytes }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Text(
            text = inspection.title,
            style = MaterialTheme.typography.titleMedium,
            color = onSurface,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = listOfNotNull(
                "Torrent via aria2c",
                inspection.infoHash.takeIf { it.isNotBlank() }?.let { "Hash ${it.take(8)}" },
                if (inspection.files.isNotEmpty()) "${inspection.files.size} files" else null,
                inspection.totalSizeBytes.takeIf { it > 0L }?.let { formatFileBytes(it) }
            ).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(12.dp))

        when {
            inspection.isLoading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp), color = accent)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Inspecting torrent file list…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onSurface,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Fetching exact filenames and sizes before downloading",
                            style = MaterialTheme.typography.labelSmall,
                            color = muted
                        )
                    }
                }
            }
            !inspection.errorMessage.isNullOrBlank() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.11f))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = inspection.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (!inspection.isLocalTorrentFile) {
                        OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(10.dp)) {
                            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry File List Lookup")
                        }
                    }
                }
            }
            inspection.files.isNotEmpty() -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedFiles.size} / ${inspection.files.size} selected" +
                            if (selectedBytes > 0L) " · ${formatFileBytes(selectedBytes)}" else "",
                        style = MaterialTheme.typography.labelMedium.merge(TextStyle(fontFeatureSettings = "tnum")),
                        color = onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        BatchMediaTypeFilter.entries.forEach { filter ->
                            TextButton(
                                onClick = { onSelectFilter(filter) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (filter == BatchMediaTypeFilter.ALL && selectedFiles.size == inspection.files.size) "None" else filter.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                ) {
                    LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)) {
                        items(inspection.files, key = { it.index }) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleFile(entry.index) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (entry.selected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                    contentDescription = null,
                                    tint = if (entry.selected) accent else muted,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = onSurface,
                                        fontWeight = if (entry.selected) FontWeight.Medium else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val parentSub = entry.path.substringBeforeLast('/', "").takeIf { it.isNotBlank() && it != entry.name }
                                    val metaLine = listOfNotNull(
                                        entry.extension.uppercase(),
                                        entry.sizeBytes.takeIf { it > 0L }?.let { formatFileBytes(it) },
                                        parentSub
                                    ).joinToString(" · ")
                                    Text(
                                        text = metaLine,
                                        style = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum")),
                                        color = muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(color = onSurface.copy(alpha = 0.05f))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionLabel("Save to Folder")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = chosenFolderId == null,
                    onClick = { chosenFolderId = null },
                    label = { Text("Downloads Root") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        selectedLabelColor = onSurface
                    )
                )
            }
            items(folders, key = { "tf_${it.id}" }) { folder ->
                FilterChip(
                    selected = chosenFolderId == folder.id,
                    onClick = { chosenFolderId = if (chosenFolderId == folder.id) null else folder.id },
                    leadingIcon = { Icon(Icons.Outlined.Folder, null, modifier = Modifier.size(15.dp)) },
                    label = { Text(folder.name, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        selectedLabelColor = onSurface
                    )
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = {
                        newFolderName = ""
                        showNewFolderDialog = true
                    },
                    leadingIcon = { Icon(Icons.Outlined.Add, null, modifier = Modifier.size(15.dp)) },
                    label = { Text("New") }
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { uploadToCloud = !uploadToCloud }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.CloudUpload, null, tint = Color(0xFF2AABEE), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Sync downloaded files to Telegram Cloud",
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurface,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Auto-upload extracted audio & video after aria2c finishes",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted
                    )
                }
            }
            Switch(
                checked = uploadToCloud,
                onCheckedChange = { uploadToCloud = it },
                colors = SwitchDefaults.colors(checkedTrackColor = accent)
            )
        }

        Spacer(Modifier.height(16.dp))
        val canStart = !inspection.isLoading && (inspection.files.isEmpty() || selectedFiles.isNotEmpty())
        Button(
            onClick = { onConfirmDownload(chosenFolderId, uploadToCloud) },
            enabled = canStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = primary,
                contentColor = onPrimary
            )
        ) {
            val countText = if (selectedFiles.isNotEmpty()) {
                val sizeStr = selectedBytes.takeIf { it > 0L }?.let { " · ${formatFileBytes(it)}" }.orEmpty()
                "Download ${selectedFiles.size} Selected$sizeStr"
            } else {
                "Download Torrent"
            }
            Text(text = countText, fontWeight = FontWeight.SemiBold)
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    placeholder = { Text("Folder name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val createdId = onCreateFolderQuick(newFolderName)
                        if (createdId != null) chosenFolderId = createdId
                        showNewFolderDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel", color = muted) }
            }
        )
    }
}

@Composable
private fun CatalogArtistCard(
    artist: CatalogArtist,
    onClick: () -> Unit
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .width(92.dp)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
            contentAlignment = Alignment.Center
        ) {
            ArtworkThumb(
                title = artist.name,
                thumbnailUrl = artist.artworkUrl,
                isVideo = false,
                size = 72.dp,
                cornerRadius = 36.dp
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.labelMedium,
            color = onBg,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "Discography",
            style = MaterialTheme.typography.labelSmall,
            color = muted,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun CatalogAlbumCard(
    release: CatalogRelease,
    onClick: () -> Unit
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val typeLabel = when (release.type) {
        ReleaseType.ALBUM -> "Album"
        ReleaseType.EP -> "EP"
        ReleaseType.SINGLE -> "Single"
    }
    Column(
        modifier = Modifier
            .width(126.dp)
            .clickable { onClick() }
    ) {
        ArtworkThumb(
            title = release.title,
            thumbnailUrl = release.artworkUrl,
            isVideo = false,
            size = 126.dp,
            cornerRadius = 12.dp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = release.title,
            style = MaterialTheme.typography.labelMedium,
            color = onBg,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = listOfNotNull(release.artistName, release.releaseYear ?: typeLabel).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall.merge(
                TextStyle(fontFeatureSettings = "tnum")
            ),
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DiscoverySourceRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = onBg,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun SkeletonResultRow() {
    val barColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(barColor)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(barColor)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.45f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun MediaResultRow(
    title: String,
    subtitle: String,
    isVideo: Boolean,
    thumbnailUrl: String?,
    miniThumbnailBase64: String? = null,
    emphasizeTopMatch: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ArtworkThumb(
            title = title,
            thumbnailUrl = thumbnailUrl,
            miniThumbnailBase64 = miniThumbnailBase64,
            isVideo = isVideo,
            size = 48.dp,
            cornerRadius = 10.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = if (emphasizeTopMatch) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.merge(
                    TextStyle(fontFeatureSettings = "tnum")
                ),
                color = if (emphasizeTopMatch) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.Outlined.MoreHoriz,
            contentDescription = "Preview or select file",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PreviewAndFileSelectionSheet(
    preview: MediaPreview,
    isLoadingDetails: Boolean,
    selectedFormat: MediaFormatOption?,
    selectedEntryIds: Set<String>,
    folders: List<MediaFolder>,
    playlists: List<CustomPlaylist>,
    onSelectFormat: (MediaFormatOption) -> Unit,
    onToggleEntry: (String) -> Unit,
    onSelectAllEntries: (Boolean) -> Unit,
    onCreateFolderQuick: (String) -> String?,
    onCreatePlaylistQuick: (String) -> String?,
    onPreviewOnline: () -> Unit,
    onConfirmDownload: (folderId: String?, playlistId: String?) -> Unit
) {
    var chosenFolderId by remember { mutableStateOf<String?>(null) }
    var chosenPlaylistId by remember { mutableStateOf<String?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var newNameText by remember { mutableStateOf("") }

    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val accent = MaterialTheme.colorScheme.secondary
    val artTint = remember(preview.title) { accentColorForKey(preview.title) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        // Rich Spotify-style artwork header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            artTint.copy(alpha = 0.25f),
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
                    )
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkThumb(
                title = preview.title,
                thumbnailUrl = preview.thumbnailUrl,
                isVideo = preview.selectableFormats.any { it.isVideo },
                size = 64.dp,
                cornerRadius = 12.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preview.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = listOfNotNull(
                        preview.uploader,
                        formatDurationSec(preview.durationSeconds).takeIf { it.isNotBlank() },
                        if (preview.isPlaylist && preview.playlistCount > 0) "${preview.playlistCount} items" else null
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isLoadingDetails) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = accent,
                trackColor = onSurface.copy(alpha = 0.08f)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Loading exact stream sizes & playlist tracks…",
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }

        Spacer(Modifier.height(14.dp))

        OutlinedButton(
            onClick = onPreviewOnline,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Preview Online")
        }

        if (preview.isPlaylist || preview.playlistEntries.isNotEmpty()) {
            val safeFolder = MediaStorage.sanitizeFolderName(preview.title)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.1f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Folder, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Creates folder \"$safeFolder\" · Album = playlist name · 01 - Title",
                    style = MaterialTheme.typography.labelSmall,
                    color = onSurface
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionLabel("Select Format")
        preview.selectableFormats.forEach { option ->
            val active = selectedFormat?.formatId == option.formatId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
                    .border(
                        width = if (active) 1.dp else 0.dp,
                        color = if (active) accent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelectFormat(option) }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = onSurface
                )
                Text(
                    text = option.approxSizeBytes?.let { "~${formatFileBytes(it)}" } ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted
                )
            }
        }

        // Full scrollable playlist track picker (NO .take(8) cap!)
        if (preview.playlistEntries.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel("Select Files (${selectedEntryIds.size}/${preview.playlistEntries.size})")
                TextButton(onClick = { onSelectAllEntries(selectedEntryIds.size < preview.playlistEntries.size) }) {
                    Text(if (selectedEntryIds.size < preview.playlistEntries.size) "Select All" else "Clear", color = onSurface)
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
            ) {
                LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    items(preview.playlistEntries, key = { it.id }) { entry ->
                        val checked = entry.id in selectedEntryIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleEntry(entry.id) }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (checked) accent else muted,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "${entry.index}. ${entry.title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Full multi-folder picker (fixes .firstOrNull() bug)
        Spacer(Modifier.height(16.dp))
        SectionLabel("Save to Folder")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = chosenFolderId == null,
                    onClick = { chosenFolderId = null },
                    label = { Text("Downloads Root") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        selectedLabelColor = onSurface
                    )
                )
            }
            items(folders, key = { it.id }) { folder ->
                FilterChip(
                    selected = chosenFolderId == folder.id,
                    onClick = { chosenFolderId = if (chosenFolderId == folder.id) null else folder.id },
                    leadingIcon = { Icon(Icons.Outlined.Folder, null, modifier = Modifier.size(15.dp)) },
                    label = { Text(folder.name, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        selectedLabelColor = onSurface
                    )
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = {
                        newNameText = ""
                        showNewFolderDialog = true
                    },
                    leadingIcon = { Icon(Icons.Outlined.Add, null, modifier = Modifier.size(15.dp)) },
                    label = { Text("New") }
                )
            }
        }

        // Full multi-playlist picker (fixes .firstOrNull() bug)
        Spacer(Modifier.height(12.dp))
        SectionLabel("Add to Playlist (Optional)")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = chosenPlaylistId == null,
                    onClick = { chosenPlaylistId = null },
                    label = { Text("None") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        selectedLabelColor = onSurface
                    )
                )
            }
            items(playlists, key = { it.id }) { pl ->
                FilterChip(
                    selected = chosenPlaylistId == pl.id,
                    onClick = { chosenPlaylistId = if (chosenPlaylistId == pl.id) null else pl.id },
                    leadingIcon = { Icon(Icons.Outlined.PlaylistPlay, null, modifier = Modifier.size(15.dp)) },
                    label = { Text(pl.name, maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.2f),
                        selectedLabelColor = onSurface
                    )
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = {
                        newNameText = ""
                        showNewPlaylistDialog = true
                    },
                    leadingIcon = { Icon(Icons.Outlined.Add, null, modifier = Modifier.size(15.dp)) },
                    label = { Text("New") }
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onConfirmDownload(chosenFolderId, chosenPlaylistId) },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = primary,
                contentColor = onPrimary
            )
        ) {
            val count = if (preview.playlistEntries.isNotEmpty()) selectedEntryIds.size else 1
            Text(
                if (count > 1) "Download $count Selected" else "Download Selected File",
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = newNameText,
                    onValueChange = { newNameText = it },
                    placeholder = { Text("Folder name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val createdId = onCreateFolderQuick(newNameText)
                        if (createdId != null) chosenFolderId = createdId
                        showNewFolderDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel", color = muted) }
            }
        )
    }

    if (showNewPlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = newNameText,
                    onValueChange = { newNameText = it },
                    placeholder = { Text("Playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val createdId = onCreatePlaylistQuick(newNameText)
                        if (createdId != null) chosenPlaylistId = createdId
                        showNewPlaylistDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewPlaylistDialog = false }) { Text("Cancel", color = muted) }
            }
        )
    }
}
