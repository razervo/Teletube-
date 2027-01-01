package com.teletube.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletube.app.model.DeleteScope
import com.teletube.app.model.FolderSortMode
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.LibraryViewMode
import com.teletube.app.model.MediaFolder
import com.teletube.app.ui.MainUiState
import com.teletube.app.ui.components.AddToPlaylistSheet
import com.teletube.app.ui.components.ArtworkThumb
import com.teletube.app.ui.components.DeleteMediaDialog
import com.teletube.app.ui.components.MoveToFolderSheet
import com.teletube.app.ui.components.RenameMediaDialog
import com.teletube.app.ui.components.dragReorderItem
import com.teletube.app.ui.components.formatFileBytes
import com.teletube.app.ui.components.rememberDragReorderState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    uiState: MainUiState,
    onViewModeChange: (LibraryViewMode) -> Unit,
    onOpenFolder: (String?) -> Unit,
    onOpenPlaylist: (String?) -> Unit,
    onSearchChanged: (String) -> Unit,
    onSetFolderSortMode: (String?, FolderSortMode) -> Unit,
    onCreateFolder: (name: String, parentId: String?) -> String?,
    onDeleteFolder: (String) -> Unit,
    onMoveItemToFolder: (itemId: String, folderId: String?) -> Unit,
    onReorderFolderItems: (folderId: String?, orderedIds: List<String>) -> Unit,
    onCreatePlaylist: (name: String) -> String?,
    onDeletePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (playlistId: String, itemId: String) -> Unit,
    onRemoveTrackFromPlaylist: (playlistId: String, itemId: String) -> Unit,
    onReorderPlaylist: (playlistId: String, from: Int, to: Int) -> Unit,
    onPlayItem: (LibraryEntry.MediaFile, List<LibraryEntry.MediaFile>) -> Unit,
    onOpenFile: (LibraryEntry.MediaFile) -> Unit,
    onCopyPath: (LibraryEntry.MediaFile) -> Unit,
    onUploadToSavedMessages: (LibraryEntry.MediaFile) -> Unit,
    onOpenInTelegram: (LibraryEntry.MediaFile) -> Unit,
    onShareItem: (LibraryEntry.MediaFile) -> Unit,
    onRenameItem: (LibraryEntry.MediaFile, String) -> Unit,
    onDeleteItemWithScope: (LibraryEntry.MediaFile, DeleteScope) -> Unit,
    onNavigateToPlayer: () -> Unit,
    onSyncLibrary: () -> Unit = {},
    onAddLocalFile: () -> Unit = {},
    onUploadLocalFileToCloud: () -> Unit = {}
) {
    var showAddMenu by remember { mutableStateOf(false) }
    var createDialogMode by remember { mutableStateOf<String?>(null) }
    var newNameText by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var moveSheetItem by remember { mutableStateOf<LibraryEntry.MediaFile?>(null) }
    var playlistSheetItem by remember { mutableStateOf<LibraryEntry.MediaFile?>(null) }
    var renameDialogItem by remember { mutableStateOf<LibraryEntry.MediaFile?>(null) }
    var deleteDialogItem by remember { mutableStateOf<LibraryEntry.MediaFile?>(null) }

    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val surface = MaterialTheme.colorScheme.surface
    val accent = MaterialTheme.colorScheme.secondary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Library",
                style = MaterialTheme.typography.headlineSmall,
                color = onBg,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onSyncLibrary) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh Device and Cloud", tint = if (uiState.isLibrarySyncing) accent else muted)
                }
                IconButton(onClick = { showSearch = !showSearch }) {
                    Icon(Icons.Outlined.Search, contentDescription = "Filter library", tint = if (showSearch) accent else muted)
                }
                Box {
                    IconButton(onClick = { showAddMenu = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Add to library",
                            tint = onBg
                        )
                    }
                    DropdownMenu(
                        expanded = showAddMenu,
                        onDismissRequest = { showAddMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Add File") },
                            leadingIcon = { Icon(Icons.Outlined.AudioFile, null) },
                            onClick = {
                                showAddMenu = false
                                onAddLocalFile()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("New Folder") },
                            leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, null) },
                            onClick = {
                                showAddMenu = false
                                newNameText = ""
                                createDialogMode = "folder"
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("New Playlist") },
                            leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, null) },
                            onClick = {
                                showAddMenu = false
                                newNameText = ""
                                createDialogMode = "playlist"
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Upload to Telegram Cloud") },
                            leadingIcon = { Icon(Icons.Outlined.CloudUpload, null, tint = Color(0xFF2AABEE)) },
                            onClick = {
                                showAddMenu = false
                                onUploadLocalFileToCloud()
                            }
                        )
                    }
                }
            }
        }

        val deviceOnlyCount = uiState.allItems.count { !it.isCloudOnly && it.telegramRecord == null }
        val cloudOnlyCount = uiState.allItems.count { it.isCloudOnly && it.telegramRecord != null }
        val syncedCount = uiState.allItems.count { !it.isCloudOnly && it.telegramRecord != null }
        Text(
            text = if (uiState.isLibrarySyncing) {
                "Syncing local files & Telegram Cloud…"
            } else {
                "$deviceOnlyCount device · $cloudOnlyCount cloud · $syncedCount synced"
            },
            style = MaterialTheme.typography.labelSmall,
            color = muted,
            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
        )

        if (showSearch) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = uiState.librarySearchQuery,
                onValueChange = onSearchChanged,
                placeholder = { Text("Filter folders, playlists, files") },
                trailingIcon = {
                    if (uiState.librarySearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChanged("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear filter", tint = muted, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Search
                ),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(8.dp))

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
                        color = if (active) onBg else muted
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(2.5.dp)
                            .background(if (active) accent else Color.Transparent)
                    )
                }
            }
        }

        HorizontalDivider(color = onBg.copy(alpha = 0.08f))
        Spacer(Modifier.height(10.dp))

        if (uiState.libraryViewMode == LibraryViewMode.FOLDERS) {
            FoldersSection(
                uiState = uiState,
                onOpenFolder = onOpenFolder,
                onSetSortMode = onSetFolderSortMode,
                onDeleteFolder = onDeleteFolder,
                onOpenMoveSheet = { moveSheetItem = it },
                onOpenPlaylistSheet = { playlistSheetItem = it },
                onReorderItems = onReorderFolderItems,
                onPlay = { item, queue ->
                    onPlayItem(item, queue)
                    onNavigateToPlayer()
                },
                onOpenFile = onOpenFile,
                onCopyPath = onCopyPath,
                onUpload = onUploadToSavedMessages,
                onOpenInTelegram = onOpenInTelegram,
                onShare = onShareItem,
                onRename = { renameDialogItem = it },
                onDelete = { deleteDialogItem = it }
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

    createDialogMode?.let { mode ->
        val isFolder = mode == "folder"
        AlertDialog(
            onDismissRequest = { createDialogMode = null },
            containerColor = surface,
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
                        createDialogMode = null
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { createDialogMode = null }) { Text("Cancel", color = muted) }
            }
        )
    }

    moveSheetItem?.let { target ->
        MoveToFolderSheet(
            item = target,
            folders = uiState.folders,
            onDismiss = { moveSheetItem = null },
            onSelectFolder = { folderId -> onMoveItemToFolder(target.id, folderId) },
            onCreateFolder = { name -> onCreateFolder(name, uiState.currentFolderId) }
        )
    }

    playlistSheetItem?.let { target ->
        AddToPlaylistSheet(
            item = target,
            playlists = uiState.playlists,
            onDismiss = { playlistSheetItem = null },
            onSelectPlaylist = { playlistId -> onAddTrackToPlaylist(playlistId, target.id) },
            onCreatePlaylist = onCreatePlaylist
        )
    }

    renameDialogItem?.let { target ->
        RenameMediaDialog(
            item = target,
            onDismiss = { renameDialogItem = null },
            onConfirmRename = { newBase -> onRenameItem(target, newBase) }
        )
    }

    deleteDialogItem?.let { target ->
        DeleteMediaDialog(
            item = target,
            onDismiss = { deleteDialogItem = null },
            onConfirmDelete = { scope -> onDeleteItemWithScope(target, scope) }
        )
    }
}

@Composable
private fun FoldersSection(
    uiState: MainUiState,
    onOpenFolder: (String?) -> Unit,
    onSetSortMode: (String?, FolderSortMode) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onOpenMoveSheet: (LibraryEntry.MediaFile) -> Unit,
    onOpenPlaylistSheet: (LibraryEntry.MediaFile) -> Unit,
    onReorderItems: (folderId: String?, orderedIds: List<String>) -> Unit,
    onPlay: (LibraryEntry.MediaFile, List<LibraryEntry.MediaFile>) -> Unit,
    onOpenFile: (LibraryEntry.MediaFile) -> Unit,
    onCopyPath: (LibraryEntry.MediaFile) -> Unit,
    onUpload: (LibraryEntry.MediaFile) -> Unit,
    onOpenInTelegram: (LibraryEntry.MediaFile) -> Unit,
    onShare: (LibraryEntry.MediaFile) -> Unit,
    onRename: (LibraryEntry.MediaFile) -> Unit,
    onDelete: (LibraryEntry.MediaFile) -> Unit
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var sortMenuOpen by remember { mutableStateOf(false) }

    val breadcrumbs = remember(uiState.currentFolderId, uiState.folders) {
        buildBreadcrumbs(uiState.currentFolderId, uiState.folders)
    }

    val currentFolder = uiState.folders.firstOrNull { it.id == uiState.currentFolderId }
    val activeSortMode = currentFolder?.sortMode ?: uiState.rootSortMode

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Root",
                style = MaterialTheme.typography.bodySmall,
                color = if (uiState.currentFolderId == null) onBg else muted,
                fontWeight = if (uiState.currentFolderId == null) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.clickable { onOpenFolder(null) }
            )
            breadcrumbs.forEach { folder ->
                Text(" / ", style = MaterialTheme.typography.bodySmall, color = muted)
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (folder.id == uiState.currentFolderId) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (folder.id == uiState.currentFolderId) onBg else muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onOpenFolder(folder.id) }
                )
            }
        }
        Box {
            TextButton(onClick = { sortMenuOpen = true }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Icon(Icons.Outlined.Sort, null, modifier = Modifier.size(16.dp), tint = muted)
                Spacer(Modifier.width(4.dp))
                Text(activeSortMode.label, style = MaterialTheme.typography.labelSmall, color = muted)
            }
            DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                FolderSortMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = { Text(mode.label) },
                        trailingIcon = {
                            if (mode == activeSortMode) Icon(Icons.Outlined.Check, null, modifier = Modifier.size(16.dp))
                        },
                        onClick = {
                            sortMenuOpen = false
                            onSetSortMode(uiState.currentFolderId, mode)
                        }
                    )
                }
            }
        }
    }

    val query = uiState.librarySearchQuery.trim().lowercase()
    val childFolders = uiState.folders.filter {
        it.parentId == uiState.currentFolderId && (query.isBlank() || it.name.lowercase().contains(query))
    }
    val manualOrder = currentFolder?.manualItemOrder ?: uiState.rootManualOrder
    val rawItems = uiState.allItems.filter {
        it.folderId == uiState.currentFolderId && (query.isBlank() || it.name.lowercase().contains(query))
    }
    val itemsInFolder = when (activeSortMode) {
        FolderSortMode.MANUAL -> rawItems.sortedBy { item ->
            val idx = manualOrder.indexOf(item.id)
            if (idx >= 0) idx else Int.MAX_VALUE
        }
        FolderSortMode.NEWEST -> rawItems.sortedByDescending { it.lastModified }
        FolderSortMode.NAME -> rawItems.sortedBy { it.name.lowercase() }
        FolderSortMode.SIZE -> rawItems.sortedByDescending { it.sizeBytes }
    }

    val dragState = rememberDragReorderState(
        itemCountProvider = { itemsInFolder.size },
        onMove = { from, to ->
            val ids = itemsInFolder.map { it.id }.toMutableList()
            if (from in ids.indices && to in ids.indices) {
                ids.add(to, ids.removeAt(from))
                onReorderItems(uiState.currentFolderId, ids)
            }
        },
        estimatedRowHeightPx = 160f
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        itemsIndexed(childFolders, key = { _, f -> f.id }) { _, folder ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenFolder(folder.id) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Folder, null, tint = onBg, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(folder.name, style = MaterialTheme.typography.bodyMedium, color = onBg, fontWeight = FontWeight.Medium)
                    val count = uiState.allItems.count { it.folderId == folder.id }
                    Text("$count item${if (count == 1) "" else "s"}", style = MaterialTheme.typography.labelSmall, color = muted)
                }
                IconButton(onClick = { onDeleteFolder(folder.id) }) {
                    Icon(Icons.Outlined.Delete, "Delete folder", tint = muted, modifier = Modifier.size(18.dp))
                }
            }
            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
        }

        if (itemsInFolder.isEmpty() && childFolders.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("This folder is empty. Downloads and synced items appear here.", style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }

        itemsIndexed(itemsInFolder, key = { _, item -> item.id }) { idx, item ->
            var menuOpen by remember { mutableStateOf(false) }
            val isDragging = dragState.draggingIndex == idx
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .dragReorderItem(idx, dragState)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isDragging) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                    .clickable { onPlay(item, itemsInFolder) }
                    .padding(vertical = 10.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.DragHandle,
                    "Hold & drag to reorder",
                    tint = if (isDragging) onBg else muted.copy(alpha = 0.55f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                ArtworkThumb(
                    title = item.name.substringBeforeLast('.'),
                    thumbnailUrl = item.thumbnailUrl,
                    miniThumbnailBase64 = item.miniThumbnailBase64,
                    isVideo = item.isVideo,
                    size = 44.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.name.substringBeforeLast('.'),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onBg,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MediaSourceDotBadge(item)
                        val meta = listOfNotNull(
                            item.extension.uppercase(),
                            formatFileBytes(item.sizeBytes).takeIf { item.sizeBytes > 0L },
                            item.albumName
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(
                                meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Outlined.MoreVert, "More actions", tint = muted)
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
                        DropdownMenuItem(
                            text = { Text("Add to Playlist…") },
                            leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, null) },
                            onClick = {
                                menuOpen = false
                                onOpenPlaylistSheet(item)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Rename File…") },
                            leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                            onClick = {
                                menuOpen = false
                                onRename(item)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Move to Folder…") },
                            leadingIcon = { Icon(Icons.Outlined.DriveFileMove, null) },
                            onClick = {
                                menuOpen = false
                                onOpenMoveSheet(item)
                            }
                        )
                        if (item.telegramRecord != null) {
                            DropdownMenuItem(
                                text = { Text("Open in Telegram") },
                                leadingIcon = { Icon(Icons.Outlined.Send, null) },
                                onClick = {
                                    menuOpen = false
                                    onOpenInTelegram(item)
                                }
                            )
                        }
                        if (item.file != null || item.contentUri != null) {
                            DropdownMenuItem(
                                text = { Text("Open File") },
                                leadingIcon = { Icon(Icons.Outlined.OpenInNew, null) },
                                onClick = {
                                    menuOpen = false
                                    onOpenFile(item)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Copy Path") },
                                leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                onClick = {
                                    menuOpen = false
                                    onCopyPath(item)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Sync to TeleTube Cloud") },
                                leadingIcon = { Icon(Icons.Outlined.CloudUpload, null) },
                                onClick = {
                                    menuOpen = false
                                    onUpload(item)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share") },
                                leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                onClick = {
                                    menuOpen = false
                                    onShare(item)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuOpen = false
                                onDelete(item)
                            }
                        )
                    }
                }
            }
            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
        }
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
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val active = uiState.playlists.firstOrNull { it.id == uiState.activePlaylistId }

    if (active != null) {
        val itemMap = uiState.allItems.associateBy { it.id }
        val tracks = active.trackIds.mapNotNull { itemMap[it] }
        val dragState = rememberDragReorderState(
            itemCountProvider = { tracks.size },
            onMove = { from, to -> onReorderPlaylist(active.id, from, to) },
            estimatedRowHeightPx = 152f
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "← ${active.name}",
                style = MaterialTheme.typography.titleMedium,
                color = onBg,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { onOpenPlaylist(null) }
            )
            if (tracks.isNotEmpty()) {
                TextButton(onClick = { onPlay(tracks.first(), tracks) }) {
                    Icon(Icons.Outlined.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Text("Play All")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp)
        ) {
            itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
                val isDragging = dragState.draggingIndex == idx
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .dragReorderItem(idx, dragState)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isDragging) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { onPlay(track, tracks) }
                        .padding(vertical = 10.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.DragHandle,
                        "Hold & drag to reorder",
                        tint = if (isDragging) onBg else muted.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    ArtworkThumb(
                        title = track.name.substringBeforeLast('.'),
                        thumbnailUrl = track.thumbnailUrl,
                        miniThumbnailBase64 = track.miniThumbnailBase64,
                        isVideo = track.isVideo,
                        size = 40.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            track.name.substringBeforeLast('.'),
                            style = MaterialTheme.typography.bodyMedium,
                            color = onBg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        MediaSourceDotBadge(track)
                    }
                    if (idx > 0) {
                        IconButton(onClick = { onReorderPlaylist(active.id, idx, idx - 1) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Outlined.ArrowUpward, "Move up", modifier = Modifier.size(16.dp), tint = muted)
                        }
                    }
                    if (idx < tracks.lastIndex) {
                        IconButton(onClick = { onReorderPlaylist(active.id, idx, idx + 1) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Outlined.ArrowDownward, "Move down", modifier = Modifier.size(16.dp), tint = muted)
                        }
                    }
                    IconButton(onClick = { onRemoveTrack(active.id, track.id) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Delete, "Remove", modifier = Modifier.size(16.dp), tint = muted)
                    }
                }
                HorizontalDivider(color = onBg.copy(alpha = 0.06f))
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        if (uiState.playlists.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No playlists yet. Tap + above to create one.", style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
        itemsIndexed(uiState.playlists, key = { _, p -> p.id }) { _, pl ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPlaylist(pl.id) }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.PlaylistPlay, null, tint = onBg)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(pl.name, style = MaterialTheme.typography.bodyMedium, color = onBg, fontWeight = FontWeight.Medium)
                    Text("${pl.trackIds.size} track${if (pl.trackIds.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = muted)
                }
                IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                    Icon(Icons.Outlined.Delete, "Delete playlist", tint = muted, modifier = Modifier.size(18.dp))
                }
            }
            HorizontalDivider(color = onBg.copy(alpha = 0.06f))
        }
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

@Composable
private fun MediaSourceDotBadge(item: LibraryEntry.MediaFile) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val (label, dotColor, textColor) = when {
        !item.isCloudOnly && item.telegramRecord != null -> Triple("Synced", Color(0xFF1DB954), Color(0xFF1DB954))
        item.isCloudOnly && item.telegramRecord != null -> Triple("Cloud", Color(0xFF2AABEE), Color(0xFF2AABEE))
        else -> Triple("Device", muted.copy(alpha = 0.65f), muted)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(dotColor, CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
