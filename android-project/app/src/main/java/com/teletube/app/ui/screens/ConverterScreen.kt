package com.teletube.app.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletube.app.model.CustomPlaylist
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.EngineUpdateState
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.MediaFolder
import com.teletube.app.model.MediaFormatOption
import com.teletube.app.model.MediaPreview
import com.teletube.app.model.TelegramMediaResult
import com.teletube.app.model.UnifiedSearchEntry
import com.teletube.app.model.UnifiedSearchFilter
import com.teletube.app.storage.MediaStorage
import com.teletube.app.ui.MainUiState
import com.teletube.app.ui.components.ArtworkThumb
import com.teletube.app.ui.components.formatDurationSec
import com.teletube.app.ui.components.formatFileBytes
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
    onOpenFormatPreview: (String) -> Unit,
    onPreviewYoutubeOnline: (url: String, title: String, audioOnly: Boolean, durationSec: Long?, thumbnailUrl: String?, cachedDirectUrl: String?) -> Unit,
    onDismissPreview: () -> Unit,
    onSelectFormat: (MediaFormatOption) -> Unit,
    onTogglePlaylistEntry: (String) -> Unit,
    onSelectAllPlaylistEntries: (Boolean) -> Unit,
    onCreateFolderQuick: (String) -> String?,
    onCreatePlaylistQuick: (String) -> String?,
    onEnqueueFromPreview: (folderId: String?, playlistId: String?) -> Unit,
    onOpenDownloadsTab: () -> Unit,
    onNavigateToPlayer: () -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val accent = MaterialTheme.colorScheme.secondary

    val activeJobs = downloadJobs.filter {
        it.status == DownloadJobStatus.RUNNING ||
            it.status == DownloadJobStatus.QUEUED ||
            it.status == DownloadJobStatus.VERIFYING
    }
    val tgState = uiState.telegramSearchState

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(18.dp))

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
                TextButton(onClick = onOpenDownloadsTab) {
                    Text(
                        text = "${activeJobs.size} downloading · $avg%",
                        style = MaterialTheme.typography.labelMedium.merge(
                            TextStyle(fontFeatureSettings = "tnum")
                        ),
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (activeJobs.isNotEmpty()) {
            val avg = (activeJobs.map { it.progressPercent }.average() / 100.0).toFloat()
            LinearProgressIndicator(
                progress = { avg.coerceIn(0f, 1f) },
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

        OutlinedTextField(
            value = uiState.query,
            onValueChange = onQueryChanged,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    "Song, video, Telegram channel, or link",
                    color = muted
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
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = primary.copy(alpha = 0.45f),
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = surface,
                unfocusedContainerColor = surface,
                focusedTextColor = onBg,
                unfocusedTextColor = onBg
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitOmnibox() })
        )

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

        if (uiState.selectedTelegramIds.isNotEmpty()) {
            val chosen = uiState.telegramResults.filter { it.id in uiState.selectedTelegramIds }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { onDownloadTelegramBatch(chosen) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = primary,
                    contentColor = onPrimary
                )
            ) {
                Icon(Icons.Outlined.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Download ${chosen.size} Selected", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(10.dp))

        if (uiState.query.isBlank()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp)
            ) {
                if (uiState.allItems.isNotEmpty()) {
                    item { SectionLabel("Recently Saved") }
                    items(uiState.allItems.take(8), key = { it.id }) { item ->
                        MediaResultRow(
                            title = item.name.substringBeforeLast('.'),
                            subtitle = listOfNotNull(
                                item.extension.uppercase(),
                                item.albumName,
                                item.sourceChannelTitle ?: if (item.telegramRecord != null) "Saved Messages" else "On Device"
                            ).joinToString(" · "),
                            isVideo = item.isVideo,
                            thumbnailUrl = item.thumbnailUrl,
                            miniThumbnailBase64 = item.miniThumbnailBase64,
                            onClick = {
                                onPlaySavedItem(item)
                                onNavigateToPlayer()
                            }
                        )
                        HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                    }
                } else {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 64.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Search everywhere at once",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = onBg,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Find best-matching songs & videos across your Library, Telegram channels, and YouTube.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = muted
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val filteredEntries = remember(uiState.rankedResults, uiState.searchFilter) {
                when (uiState.searchFilter) {
                    UnifiedSearchFilter.ALL -> uiState.rankedResults
                    UnifiedSearchFilter.TOP_MATCH -> uiState.rankedResults.take(5)
                    UnifiedSearchFilter.AUDIO -> uiState.rankedResults.filter { it.isAudio }
                    UnifiedSearchFilter.VIDEO -> uiState.rankedResults.filter { it.isVideo }
                    UnifiedSearchFilter.TELEGRAM -> uiState.rankedResults.filterIsInstance<UnifiedSearchEntry.TelegramItem>()
                    UnifiedSearchFilter.YOUTUBE -> uiState.rankedResults.filterIsInstance<UnifiedSearchEntry.YoutubeItem>()
                    UnifiedSearchFilter.LIBRARY -> uiState.rankedResults.filterIsInstance<UnifiedSearchEntry.SavedItem>()
                }
            }
            val topKey = uiState.rankedResults.firstOrNull()?.takeIf { it.score >= 60 }?.key
            val showTelegramNotices = uiState.searchFilter == UnifiedSearchFilter.ALL ||
                uiState.searchFilter == UnifiedSearchFilter.TOP_MATCH ||
                uiState.searchFilter == UnifiedSearchFilter.TELEGRAM ||
                uiState.searchFilter == UnifiedSearchFilter.AUDIO ||
                uiState.searchFilter == UnifiedSearchFilter.VIDEO

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(UnifiedSearchFilter.entries, key = { it.name }) { filter ->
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

            Spacer(Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp)
            ) {
                if (showTelegramNotices && (!tgState.errorMessage.isNullOrBlank() || tgState.isLoading || !tgState.statusNote.isNullOrBlank())) {
                    item(key = "tg_notice") {
                        if (tgState.isLoading) {
                            Text(
                                text = "Scanning Telegram channels & YouTube…",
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

                if ((uiState.isSearching || tgState.isLoading) && filteredEntries.isEmpty()) {
                    items(4) {
                        SkeletonResultRow()
                    }
                } else if (filteredEntries.isEmpty()) {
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

                items(filteredEntries, key = { it.key }) { entry ->
                    val isTopMatch = entry.key == topKey
                    when (entry) {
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
                                IconButton(
                                    onClick = { onDownloadTelegramBatch(listOf(tg)) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Outlined.Download, contentDescription = "Download", tint = onBg)
                                }
                            }
                            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
                        }
                        is UnifiedSearchEntry.YoutubeItem -> {
                            val res = entry.item
                            MediaResultRow(
                                title = res.title,
                                subtitle = listOfNotNull(
                                    if (isTopMatch) "Top match" else null,
                                    "YouTube",
                                    res.channel,
                                    formatDurationSec(res.durationSeconds).takeIf { it.isNotBlank() }
                                ).joinToString(" · "),
                                isVideo = true,
                                thumbnailUrl = res.thumbnailUrl,
                                emphasizeTopMatch = isTopMatch,
                                onClick = { onOpenFormatPreview(res.url) }
                            )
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
                        if (preview.isPlaylist) "${preview.playlistCount} items" else null
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
