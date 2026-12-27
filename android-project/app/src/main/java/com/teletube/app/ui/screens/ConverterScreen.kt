package com.teletube.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.MediaFormatOption
import com.teletube.app.model.MediaPreview
import com.teletube.app.model.TelegramMediaResult
import com.teletube.app.ui.MainUiState
import com.teletube.app.ui.theme.AlabasterPrimary
import com.teletube.app.ui.theme.ObsidianCanvas
import com.teletube.app.ui.theme.ObsidianSurface
import com.teletube.app.ui.theme.PlatinumMuted
import com.teletube.app.ui.theme.SubtleSignalRose

/**
 * Single Unified Search & Auto-Detect Omnibox.
 * Zero separate YouTube/Telegram tabs and zero Single/Playlist toggles:
 * - Type any song or video name → simultaneously searches Saved, Telegram, and Web.
 * - Paste any link → auto-detects and opens the Preview & File Selection sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterScreen(
    uiState: MainUiState,
    downloadJobs: List<DownloadJob>,
    onQueryChanged: (String) -> Unit,
    onSubmitOmnibox: () -> Unit,
    onPlaySavedItem: (LibraryEntry.MediaFile) -> Unit,
    onStreamTelegram: (TelegramMediaResult) -> Unit,
    onToggleTelegramSelection: (String) -> Unit,
    onDownloadTelegramBatch: (List<TelegramMediaResult>) -> Unit,
    onOpenFormatPreview: (String) -> Unit,
    onPreviewYoutubeOnline: (url: String, title: String, audioOnly: Boolean, durationSec: Long?) -> Unit,
    onDismissPreview: () -> Unit,
    onSelectFormat: (MediaFormatOption) -> Unit,
    onTogglePlaylistEntry: (String) -> Unit,
    onSelectAllPlaylistEntries: (Boolean) -> Unit,
    onEnqueueFromPreview: (folderId: String?, playlistId: String?) -> Unit,
    onOpenDownloadsSheet: () -> Unit,
    onNavigateToPlayer: () -> Unit
) {
    val activeJobs = downloadJobs.filter {
        it.status == DownloadJobStatus.RUNNING ||
            it.status == DownloadJobStatus.QUEUED ||
            it.status == DownloadJobStatus.VERIFYING
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(18.dp))

        // Quiet editorial header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            )
            if (activeJobs.isNotEmpty()) {
                val avg = activeJobs.map { it.progressPercent }.average().toInt()
                TextButton(onClick = onOpenDownloadsSheet) {
                    Text(
                        text = "${activeJobs.size} active · $avg%",
                        style = MaterialTheme.typography.labelMedium,
                        color = AlabasterPrimary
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
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp)),
                color = AlabasterPrimary,
                trackColor = Color.White.copy(alpha = 0.08f)
            )
        } else {
            Spacer(Modifier.height(12.dp))
        }

        // Single Unified Auto-Detecting Omnibox
        OutlinedTextField(
            value = uiState.query,
            onValueChange = onQueryChanged,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    "Search a song, video, or paste a link",
                    color = PlatinumMuted
                )
            },
            singleLine = true,
            leadingIcon = {
                Icon(
                    Icons.Outlined.Search,
                    contentDescription = null,
                    tint = PlatinumMuted
                )
            },
            trailingIcon = {
                if (uiState.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChanged("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = PlatinumMuted)
                    }
                }
            },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AlabasterPrimary.copy(alpha = 0.35f),
                unfocusedBorderColor = Color.White.copy(alpha = 0.07f),
                focusedContainerColor = ObsidianSurface,
                unfocusedContainerColor = ObsidianSurface
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitOmnibox() })
        )

        if (!uiState.errorMessage.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(uiState.errorMessage, style = MaterialTheme.typography.bodySmall, color = SubtleSignalRose)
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
                    containerColor = AlabasterPrimary,
                    contentColor = ObsidianCanvas
                )
            ) {
                Text("Download ${chosen.size} Selected", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(Modifier.height(16.dp))

        if (uiState.query.isBlank()) {
            // Calm recent / empty state
            Column(modifier = Modifier.fillMaxSize()) {
                if (uiState.allItems.isNotEmpty()) {
                    SectionLabel("Recently Saved")
                    LazyColumn {
                        items(uiState.allItems.take(6), key = { it.id }) { item ->
                            QuietMediaRow(
                                title = item.name.substringBeforeLast('.'),
                                subtitle = listOfNotNull(
                                    item.extension.uppercase(),
                                    if (item.telegramRecord != null) "Saved Messages" else "On Device"
                                ).joinToString(" · "),
                                isVideo = item.isVideo,
                                thumbnailUrl = null,
                                onClick = {
                                    onPlaySavedItem(item)
                                    onNavigateToPlayer()
                                }
                            )
                            HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                        }
                        item { Spacer(Modifier.height(96.dp)) }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Type a song or video name, or paste any link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PlatinumMuted
                        )
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (uiState.isSearching && uiState.savedResults.isEmpty() && uiState.telegramResults.isEmpty() && uiState.webResults.isEmpty()) {
                    item {
                        Text(
                            text = "Searching Saved, Telegram, and Web…",
                            style = MaterialTheme.typography.bodySmall,
                            color = PlatinumMuted,
                            modifier = Modifier.padding(vertical = 18.dp)
                        )
                    }
                }

                // 1. Saved matches
                if (uiState.savedResults.isNotEmpty()) {
                    item { SectionLabel("Saved") }
                    items(uiState.savedResults, key = { "saved_${it.id}" }) { item ->
                        QuietMediaRow(
                            title = item.name.substringBeforeLast('.'),
                            subtitle = listOfNotNull(
                                item.extension.uppercase(),
                                if (item.telegramRecord != null) "Saved Messages" else "Local"
                            ).joinToString(" · "),
                            isVideo = item.isVideo,
                            thumbnailUrl = null,
                            onClick = {
                                onPlaySavedItem(item)
                                onNavigateToPlayer()
                            }
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    }
                }

                // 2. Telegram MP3 / Video matches
                if (uiState.telegramResults.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(14.dp))
                        SectionLabel("Telegram")
                    }
                    items(uiState.telegramResults, key = { "tg_${it.id}" }) { tg ->
                        val checked = tg.id in uiState.selectedTelegramIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onStreamTelegram(tg)
                                    onNavigateToPlayer()
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onToggleTelegramSelection(tg.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                    contentDescription = "Select file",
                                    tint = if (checked) AlabasterPrimary else PlatinumMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tg.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = listOfNotNull(
                                        tg.chatTitle,
                                        tg.extension.uppercase(),
                                        tg.durationSeconds?.let { formatDuration(it) },
                                        formatBytes(tg.sizeBytes)
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PlatinumMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDownloadTelegramBatch(listOf(tg)) }) {
                                Icon(Icons.Outlined.Download, contentDescription = "Download", tint = AlabasterPrimary)
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    }
                }

                // 3. Web (YouTube) matches
                if (uiState.webResults.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(14.dp))
                        SectionLabel("Web")
                    }
                    items(uiState.webResults, key = { "web_${it.id}" }) { res ->
                        QuietMediaRow(
                            title = res.title,
                            subtitle = listOfNotNull(
                                res.channel,
                                res.durationSeconds?.let { formatDuration(it) }
                            ).joinToString(" · "),
                            isVideo = true,
                            thumbnailUrl = res.thumbnailUrl,
                            onClick = { onOpenFormatPreview(res.url) }
                        )
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    }
                }

                item { Spacer(Modifier.height(104.dp)) }
            }
        }
    }

    val preview = uiState.preview
    if (preview != null) {
        ModalBottomSheet(
            onDismissRequest = onDismissPreview,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ObsidianSurface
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
                onPreviewOnline = {
                    val audioOnly = uiState.selectedFormat?.isVideo == false
                    onPreviewYoutubeOnline(preview.url, preview.title, audioOnly, preview.durationSeconds)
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
        color = PlatinumMuted,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun QuietMediaRow(
    title: String,
    subtitle: String,
    isVideo: Boolean,
    thumbnailUrl: String?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!thumbnailUrl.isNullOrBlank()) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 64.dp, height = 46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.05f))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.05f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isVideo) Icons.Outlined.VideoFile else Icons.Outlined.AudioFile,
                    contentDescription = null,
                    tint = AlabasterPrimary.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = PlatinumMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.Outlined.MoreHoriz,
            contentDescription = "Preview or select file",
            tint = PlatinumMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PreviewAndFileSelectionSheet(
    preview: MediaPreview,
    selectedFormat: MediaFormatOption?,
    selectedEntryIds: Set<String>,
    folders: List<com.teletube.app.model.MediaFolder>,
    playlists: List<com.teletube.app.model.CustomPlaylist>,
    onSelectFormat: (MediaFormatOption) -> Unit,
    onToggleEntry: (String) -> Unit,
    onSelectAllEntries: (Boolean) -> Unit,
    onPreviewOnline: () -> Unit,
    onConfirmDownload: (folderId: String?, playlistId: String?) -> Unit
) {
    var chosenFolderId by remember { mutableStateOf<String?>(null) }
    var chosenPlaylistId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp)
            .padding(bottom = 28.dp)
    ) {
        Text(
            text = preview.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = listOfNotNull(
                preview.uploader,
                preview.durationSeconds?.let { formatDuration(it) },
                if (preview.isPlaylist) "${preview.playlistCount} items" else null
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = PlatinumMuted
        )

        Spacer(Modifier.height(16.dp))

        OutlinedButton(
            onClick = onPreviewOnline,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Preview Online")
        }

        Spacer(Modifier.height(18.dp))
        SectionLabel("Select Format")
        preview.selectableFormats.forEach { option ->
            val active = selectedFormat?.formatId == option.formatId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                    .border(
                        width = if (active) 1.dp else 0.dp,
                        color = if (active) Color.White.copy(alpha = 0.2f) else Color.Transparent,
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
                    color = AlabasterPrimary
                )
                Text(
                    text = option.approxSizeBytes?.let { "~${formatBytes(it)}" } ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = PlatinumMuted
                )
            }
        }

        if (preview.playlistEntries.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel("Select Files (${selectedEntryIds.size}/${preview.playlistEntries.size})")
                TextButton(onClick = { onSelectAllEntries(selectedEntryIds.size < preview.playlistEntries.size) }) {
                    Text(if (selectedEntryIds.size < preview.playlistEntries.size) "All" else "Clear", color = AlabasterPrimary)
                }
            }
            preview.playlistEntries.take(8).forEach { entry ->
                val checked = entry.id in selectedEntryIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleEntry(entry.id) }
                        .padding(vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (checked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                        contentDescription = null,
                        tint = if (checked) AlabasterPrimary else PlatinumMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "${entry.index}. ${entry.title}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (folders.isNotEmpty() || playlists.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                folders.firstOrNull()?.let { f ->
                    val selected = chosenFolderId == f.id
                    TextButton(onClick = { chosenFolderId = if (selected) null else f.id }) {
                        Text(if (selected) "Folder: ${f.name}" else "+ ${f.name}", color = if (selected) AlabasterPrimary else PlatinumMuted)
                    }
                }
                playlists.firstOrNull()?.let { p ->
                    val selected = chosenPlaylistId == p.id
                    TextButton(onClick = { chosenPlaylistId = if (selected) null else p.id }) {
                        Text(if (selected) "Playlist: ${p.name}" else "+ ${p.name}", color = if (selected) AlabasterPrimary else PlatinumMuted)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onConfirmDownload(chosenFolderId, chosenPlaylistId) },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AlabasterPrimary,
                contentColor = ObsidianCanvas
            )
        ) {
            val count = if (preview.playlistEntries.isNotEmpty()) selectedEntryIds.size else 1
            Text(
                if (count > 1) "Download $count Selected" else "Download Selected File",
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun formatDuration(seconds: Long): String = "%d:%02d".format(seconds / 60, seconds % 60)

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) "%.1f GB".format(mb / 1024.0) else "%.1f MB".format(mb)
}
