package com.teletube.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.LibraryViewMode
import com.teletube.app.model.MediaFolder
import com.teletube.app.ui.MainUiState
import com.teletube.app.ui.theme.AlabasterPrimary
import com.teletube.app.ui.theme.ObsidianSurface
import com.teletube.app.ui.theme.PlatinumMuted
import com.teletube.app.ui.theme.SubtleSignalRose

@Composable
fun LibraryScreen(
    uiState: MainUiState,
    onViewModeChange: (LibraryViewMode) -> Unit,
    onOpenFolder: (String?) -> Unit,
    onOpenPlaylist: (String?) -> Unit,
    onSearchChanged: (String) -> Unit,
    onCreateFolder: (name: String, parentId: String?) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onMoveItemToFolder: (itemId: String, folderId: String?) -> Unit,
    onReorderFolderItems: (folderId: String?, orderedIds: List<String>) -> Unit,
    onCreatePlaylist: (name: String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (playlistId: String, itemId: String) -> Unit,
    onRemoveTrackFromPlaylist: (playlistId: String, itemId: String) -> Unit,
    onReorderPlaylist: (playlistId: String, from: Int, to: Int) -> Unit,
    onPlayItem: (LibraryEntry.MediaFile, List<LibraryEntry.MediaFile>) -> Unit,
    onUploadToSavedMessages: (LibraryEntry.MediaFile) -> Unit,
    onShareItem: (LibraryEntry.MediaFile) -> Unit,
    onDeleteItem: (LibraryEntry.MediaFile) -> Unit,
    onNavigateToPlayer: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newNameText by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Library",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            )
            Row {
                IconButton(onClick = { showSearch = !showSearch }) {
                    Icon(Icons.Outlined.Search, contentDescription = "Filter library", tint = PlatinumMuted)
                }
                IconButton(onClick = { showCreateDialog = true }) {
                    Icon(
                        imageVector = if (uiState.libraryViewMode == LibraryViewMode.FOLDERS) Icons.Outlined.CreateNewFolder else Icons.Outlined.Add,
                        contentDescription = "Create new",
                        tint = AlabasterPrimary
                    )
                }
            }
        }

        if (showSearch) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = uiState.librarySearchQuery,
                onValueChange = onSearchChanged,
                placeholder = { Text("Filter folders, playlists, files") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(10.dp))

        // Quiet typographic underline switch
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            LibraryViewMode.entries.forEach { mode ->
                val active = uiState.libraryViewMode == mode
                Column(
                    modifier = Modifier.clickable { onViewModeChange(mode) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) AlabasterPrimary else PlatinumMuted
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(2.dp)
                            .background(if (active) AlabasterPrimary else Color.Transparent)
                    )
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
        Spacer(Modifier.height(10.dp))

        if (uiState.libraryViewMode == LibraryViewMode.FOLDERS) {
            FoldersSection(
                uiState = uiState,
                onOpenFolder = onOpenFolder,
                onDeleteFolder = onDeleteFolder,
                onMoveItemToFolder = onMoveItemToFolder,
                onReorderItems = onReorderFolderItems,
                onAddTrackToPlaylist = onAddTrackToPlaylist,
                onPlay = { item, queue ->
                    onPlayItem(item, queue)
                    onNavigateToPlayer()
                },
                onUpload = onUploadToSavedMessages,
                onShare = onShareItem,
                onDelete = onDeleteItem
            )
        } else {
            PlaylistsSection(
                uiState = uiState,
                onOpenPlaylist = onOpenPlaylist,
                onDeletePlaylist = onDeletePlaylist,
                onRemoveTrack = onRemoveTrackFromPlaylist,
                onReorderPlaylist = onReorderPlaylist,
                onPlay = { item, queue ->
                    onPlayItem(item, queue)
                    onNavigateToPlayer()
                }
            )
        }
    }

    if (showCreateDialog) {
        val isFolder = uiState.libraryViewMode == LibraryViewMode.FOLDERS
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = ObsidianSurface,
            title = { Text(if (isFolder) "New Folder" else "New Playlist") },
            text = {
                OutlinedTextField(
                    value = newNameText,
                    onValueChange = { newNameText = it },
                    placeholder = { Text(if (isFolder) "Folder name" else "Playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (isFolder) onCreateFolder(newNameText, uiState.currentFolderId)
                        else onCreatePlaylist(newNameText)
                        newNameText = ""
                        showCreateDialog = false
                    }
                ) { Text("Create", color = AlabasterPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel", color = PlatinumMuted) }
            }
        )
    }
}

@Composable
private fun FoldersSection(
    uiState: MainUiState,
    onOpenFolder: (String?) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onMoveItemToFolder: (itemId: String, folderId: String?) -> Unit,
    onReorderItems: (folderId: String?, orderedIds: List<String>) -> Unit,
    onAddTrackToPlaylist: (playlistId: String, itemId: String) -> Unit,
    onPlay: (LibraryEntry.MediaFile, List<LibraryEntry.MediaFile>) -> Unit,
    onUpload: (LibraryEntry.MediaFile) -> Unit,
    onShare: (LibraryEntry.MediaFile) -> Unit,
    onDelete: (LibraryEntry.MediaFile) -> Unit
) {
    val breadcrumbs = remember(uiState.currentFolderId, uiState.folders) {
        buildBreadcrumbs(uiState.currentFolderId, uiState.folders)
    }

    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Root",
            style = MaterialTheme.typography.bodySmall,
            color = if (uiState.currentFolderId == null) AlabasterPrimary else PlatinumMuted,
            modifier = Modifier.clickable { onOpenFolder(null) }
        )
        breadcrumbs.forEach { folder ->
            Text(" / ", style = MaterialTheme.typography.bodySmall, color = PlatinumMuted)
            Text(
                text = folder.name,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (folder.id == uiState.currentFolderId) FontWeight.SemiBold else FontWeight.Normal,
                color = if (folder.id == uiState.currentFolderId) AlabasterPrimary else PlatinumMuted,
                modifier = Modifier.clickable { onOpenFolder(folder.id) }
            )
        }
    }

    val query = uiState.librarySearchQuery.trim().lowercase()
    val childFolders = uiState.folders.filter {
        it.parentId == uiState.currentFolderId && (query.isBlank() || it.name.lowercase().contains(query))
    }
    val currentFolder = uiState.folders.firstOrNull { it.id == uiState.currentFolderId }
    val manualOrder = currentFolder?.manualItemOrder ?: uiState.rootManualOrder
    val itemsInFolder = uiState.allItems
        .filter { it.folderId == uiState.currentFolderId && (query.isBlank() || it.name.lowercase().contains(query)) }
        .sortedBy { item ->
            val idx = manualOrder.indexOf(item.id)
            if (idx >= 0) idx else Int.MAX_VALUE
        }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(childFolders, key = { _, f -> f.id }) { _, folder ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenFolder(folder.id) }
                    .padding(vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Folder, null, tint = AlabasterPrimary.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text(folder.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                IconButton(onClick = { onDeleteFolder(folder.id) }) {
                    Icon(Icons.Outlined.Delete, "Delete folder", tint = PlatinumMuted, modifier = Modifier.size(18.dp))
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
        }

        itemsIndexed(itemsInFolder, key = { _, item -> item.id }) { idx, item ->
            var menuOpen by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(item, itemsInFolder) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.DragHandle, "Reorder", tint = PlatinumMuted.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.05f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (item.isVideo) Icons.Outlined.VideoFile else Icons.Outlined.AudioFile,
                        null,
                        tint = AlabasterPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.name.substringBeforeLast('.'), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${item.extension.uppercase()} · ${if (item.telegramRecord != null) "Saved Messages" else "On Device"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PlatinumMuted
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Outlined.MoreVert, "More actions", tint = PlatinumMuted)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (idx > 0) {
                            DropdownMenuItem(
                                text = { Text("Move Up") },
                                leadingIcon = { Icon(Icons.Outlined.ArrowUpward, null) },
                                onClick = {
                                    menuOpen = false
                                    val ids = itemsInFolder.map { it.id }.toMutableList()
                                    ids.add(idx - 1, ids.removeAt(idx))
                                    onReorderItems(uiState.currentFolderId, ids)
                                }
                            )
                        }
                        if (idx < itemsInFolder.lastIndex) {
                            DropdownMenuItem(
                                text = { Text("Move Down") },
                                leadingIcon = { Icon(Icons.Outlined.ArrowDownward, null) },
                                onClick = {
                                    menuOpen = false
                                    val ids = itemsInFolder.map { it.id }.toMutableList()
                                    ids.add(idx + 1, ids.removeAt(idx))
                                    onReorderItems(uiState.currentFolderId, ids)
                                }
                            )
                        }
                        uiState.playlists.firstOrNull()?.let { pl ->
                            DropdownMenuItem(
                                text = { Text("Add to ${pl.name}") },
                                leadingIcon = { Icon(Icons.Outlined.PlaylistPlay, null) },
                                onClick = {
                                    menuOpen = false
                                    onAddTrackToPlaylist(pl.id, item.id)
                                }
                            )
                        }
                        uiState.folders.firstOrNull { it.id != item.folderId }?.let { dest ->
                            DropdownMenuItem(
                                text = { Text("Move to ${dest.name}") },
                                leadingIcon = { Icon(Icons.Outlined.Folder, null) },
                                onClick = {
                                    menuOpen = false
                                    onMoveItemToFolder(item.id, dest.id)
                                }
                            )
                        }
                        if (item.file != null) {
                            DropdownMenuItem(
                                text = { Text("Sync to Saved Messages") },
                                leadingIcon = { Icon(Icons.Outlined.CloudUpload, null) },
                                onClick = {
                                    menuOpen = false
                                    onUpload(item)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share") },
                                onClick = {
                                    menuOpen = false
                                    onShare(item)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete", color = SubtleSignalRose) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = SubtleSignalRose) },
                            onClick = {
                                menuOpen = false
                                onDelete(item)
                            }
                        )
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
        }
        item { Spacer(Modifier.height(104.dp)) }
    }
}

@Composable
private fun PlaylistsSection(
    uiState: MainUiState,
    onOpenPlaylist: (String?) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveTrack: (playlistId: String, itemId: String) -> Unit,
    onReorderPlaylist: (playlistId: String, from: Int, to: Int) -> Unit,
    onPlay: (LibraryEntry.MediaFile, List<LibraryEntry.MediaFile>) -> Unit
) {
    val active = uiState.playlists.firstOrNull { it.id == uiState.activePlaylistId }
    if (active != null) {
        val itemMap = uiState.allItems.associateBy { it.id }
        val tracks = active.trackIds.mapNotNull { itemMap[it] }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "← ${active.name}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { onOpenPlaylist(null) }
            )
            if (tracks.isNotEmpty()) {
                TextButton(onClick = { onPlay(tracks.first(), tracks) }) {
                    Icon(Icons.Outlined.PlayArrow, null, tint = AlabasterPrimary, modifier = Modifier.size(18.dp))
                    Text("Play All", color = AlabasterPrimary)
                }
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlay(track, tracks) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.DragHandle, "Reorder", tint = PlatinumMuted.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(track.name.substringBeforeLast('.'), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (idx > 0) {
                        IconButton(onClick = { onReorderPlaylist(active.id, idx, idx - 1) }) {
                            Icon(Icons.Outlined.ArrowUpward, "Move up", modifier = Modifier.size(18.dp), tint = PlatinumMuted)
                        }
                    }
                    if (idx < tracks.lastIndex) {
                        IconButton(onClick = { onReorderPlaylist(active.id, idx, idx + 1) }) {
                            Icon(Icons.Outlined.ArrowDownward, "Move down", modifier = Modifier.size(18.dp), tint = PlatinumMuted)
                        }
                    }
                    IconButton(onClick = { onRemoveTrack(active.id, track.id) }) {
                        Icon(Icons.Outlined.Delete, "Remove", modifier = Modifier.size(18.dp), tint = PlatinumMuted)
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
            }
            item { Spacer(Modifier.height(104.dp)) }
        }
        return
    }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(uiState.playlists, key = { _, p -> p.id }) { _, pl ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPlaylist(pl.id) }
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.PlaylistPlay, null, tint = AlabasterPrimary)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(pl.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text("${pl.trackIds.size} tracks", style = MaterialTheme.typography.bodySmall, color = PlatinumMuted)
                }
                IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                    Icon(Icons.Outlined.Delete, "Delete playlist", tint = PlatinumMuted, modifier = Modifier.size(18.dp))
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
        }
        item { Spacer(Modifier.height(104.dp)) }
    }
}

private fun buildBreadcrumbs(currentId: String?, folders: List<MediaFolder>): List<MediaFolder> {
    if (currentId == null) return emptyList()
    val byId = folders.associateBy { it.id }
    val trail = mutableListOf<MediaFolder>()
    var cursor = byId[currentId]
    val visited = mutableSetOf<String>()
    while (cursor != null && visited.add(cursor.id)) {
        trail.add(cursor)
        cursor = cursor.parentId?.let { byId[it] }
    }
    return trail.reversed()
}
