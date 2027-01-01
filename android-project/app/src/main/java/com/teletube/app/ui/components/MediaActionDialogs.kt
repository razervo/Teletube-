package com.teletube.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teletube.app.model.CustomPlaylist
import com.teletube.app.model.DeleteScope
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.MediaFolder

/**
 * Always-ask delete confirmation modal offering explicit Local, Telegram Cloud, or Both choices.
 * Keeps the dialog consistent everywhere while clearly disabling unavailable scopes.
 */
@Composable
fun DeleteMediaDialog(
    item: LibraryEntry.MediaFile,
    onDismiss: () -> Unit,
    onConfirmDelete: (DeleteScope) -> Unit
) {
    val hasLocal = (item.file?.exists() == true) || item.contentUri != null || !item.isCloudOnly
    val hasCloud = item.telegramRecord != null
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val errorColor = MaterialTheme.colorScheme.error
    val onSurface = MaterialTheme.colorScheme.onSurface

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Delete File",
                fontWeight = FontWeight.Bold,
                color = onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = item.name.substringBeforeLast('.'),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Choose where to delete this file:",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted
                )
                Spacer(Modifier.height(2.dp))

                DeleteOptionRow(
                    icon = { Icon(Icons.Outlined.PhoneAndroid, null, tint = if (hasLocal) onSurface else muted.copy(alpha = 0.45f), modifier = Modifier.size(20.dp)) },
                    title = "Delete local copy",
                    subtitle = if (hasLocal) "Removes file from this phone only" else "Not saved locally on this phone",
                    enabled = hasLocal,
                    destructive = false,
                    onClick = {
                        onConfirmDelete(DeleteScope.LOCAL)
                        onDismiss()
                    }
                )
                DeleteOptionRow(
                    icon = { Icon(Icons.Outlined.CloudOff, null, tint = if (hasCloud) onSurface else muted.copy(alpha = 0.45f), modifier = Modifier.size(20.dp)) },
                    title = "Delete from Telegram Cloud",
                    subtitle = if (hasCloud) "Deletes the synced message in TeleTube Cloud" else "Not synced to Telegram Cloud yet",
                    enabled = hasCloud,
                    destructive = false,
                    onClick = {
                        onConfirmDelete(DeleteScope.CLOUD)
                        onDismiss()
                    }
                )
                DeleteOptionRow(
                    icon = { Icon(Icons.Outlined.DeleteForever, null, tint = if (hasLocal || hasCloud) errorColor else muted.copy(alpha = 0.45f), modifier = Modifier.size(20.dp)) },
                    title = "Delete both",
                    subtitle = if (hasLocal && hasCloud) "Removes from phone and Telegram Cloud" else "Removes the available copy everywhere",
                    enabled = hasLocal || hasCloud,
                    destructive = true,
                    onClick = {
                        onConfirmDelete(DeleteScope.BOTH)
                        onDismiss()
                    }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = muted)
            }
        }
    )
}

@Composable
private fun DeleteOptionRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    enabled: Boolean,
    destructive: Boolean,
    onClick: () -> Unit
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val errorColor = MaterialTheme.colorScheme.error
    val bg = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        destructive -> errorColor.copy(alpha = 0.1f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val border = when {
        !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        destructive -> errorColor.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.outline
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    !enabled -> muted.copy(alpha = 0.6f)
                    destructive -> errorColor
                    else -> onSurface
                }
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = muted.copy(alpha = if (enabled) 0.9f else 0.5f)
            )
        }
    }
}

@Composable
fun RenameMediaDialog(
    item: LibraryEntry.MediaFile,
    onDismiss: () -> Unit,
    onConfirmRename: (String) -> Unit
) {
    var nameText by remember(item.id) { mutableStateOf(item.name.substringBeforeLast('.')) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val cleanedValid = nameText.trim().isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Rename File", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    label = { Text("File name") },
                    singleLine = true,
                    supportingText = { Text("Extension .${item.extension.lowercase()} is preserved", color = muted) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = cleanedValid,
                onClick = {
                    onConfirmRename(nameText.trim())
                    onDismiss()
                }
            ) {
                Text("Rename", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = muted) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    item: LibraryEntry.MediaFile,
    playlists: List<CustomPlaylist>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onCreatePlaylist: (String) -> String?
) {
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    val accent = MaterialTheme.colorScheme.secondary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Add to Playlist", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    newName = ""
                    showCreate = true
                }) {
                    Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Playlist")
                }
            }
            Text(
                item.name.substringBeforeLast('.'),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            if (playlists.isEmpty()) {
                Text(
                    "No playlists yet. Tap \"New Playlist\" to create one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        val alreadyIn = pl.trackIds.contains(item.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectPlaylist(pl.id)
                                    onDismiss()
                                }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.PlaylistPlay, null, tint = if (alreadyIn) accent else muted)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "${pl.name} (${pl.trackIds.size})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (alreadyIn) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (alreadyIn) {
                                Icon(Icons.Outlined.Check, contentDescription = "Added", tint = accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Playlist name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newName.trim().isNotBlank(),
                    onClick = {
                        val created = onCreatePlaylist(newName.trim())
                        if (created != null) {
                            onSelectPlaylist(created)
                            onDismiss()
                        }
                        showCreate = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Cancel", color = muted) }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveToFolderSheet(
    item: LibraryEntry.MediaFile,
    folders: List<MediaFolder>,
    onDismiss: () -> Unit,
    onSelectFolder: (String?) -> Unit,
    onCreateFolder: (String) -> String?
) {
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    val accent = MaterialTheme.colorScheme.secondary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Move to Folder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    newName = ""
                    showCreate = true
                }) {
                    Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Folder")
                }
            }
            Text(
                item.name.substringBeforeLast('.'),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                item {
                    val isRoot = item.folderId == null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSelectFolder(null)
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Folder, null, tint = if (isRoot) accent else muted)
                        Spacer(Modifier.width(12.dp))
                        Text("Downloads Root", modifier = Modifier.weight(1f), fontWeight = if (isRoot) FontWeight.SemiBold else FontWeight.Normal)
                        if (isRoot) Icon(Icons.Outlined.Check, null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                }
                items(folders, key = { it.id }) { folder ->
                    val selected = item.folderId == folder.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSelectFolder(folder.id)
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Folder, null, tint = if (selected) accent else muted)
                        Spacer(Modifier.width(12.dp))
                        Text(folder.name, modifier = Modifier.weight(1f), fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                        if (selected) Icon(Icons.Outlined.Check, null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Folder name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newName.trim().isNotBlank(),
                    onClick = {
                        val created = onCreateFolder(newName.trim())
                        if (created != null) {
                            onSelectFolder(created)
                            onDismiss()
                        }
                        showCreate = false
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Cancel", color = muted) }
            }
        )
    }
}

@Composable
fun BulkDeleteMediaDialog(
    selectedCount: Int,
    hasLocalAny: Boolean,
    hasCloudAny: Boolean,
    onDismiss: () -> Unit,
    onConfirmDelete: (DeleteScope) -> Unit
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val errorColor = MaterialTheme.colorScheme.error
    val onSurface = MaterialTheme.colorScheme.onSurface

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Delete $selectedCount Selected Item${if (selectedCount == 1) "" else "s"}",
                fontWeight = FontWeight.Bold,
                color = onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose where to remove the selected files:",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted
                )
                Spacer(Modifier.height(2.dp))
                DeleteOptionRow(
                    icon = { Icon(Icons.Outlined.PhoneAndroid, null, tint = if (hasLocalAny) onSurface else muted.copy(alpha = 0.45f), modifier = Modifier.size(20.dp)) },
                    title = "Delete local copies",
                    subtitle = if (hasLocalAny) "Removes device copies only" else "None selected have local device files",
                    enabled = hasLocalAny,
                    destructive = false,
                    onClick = {
                        onConfirmDelete(DeleteScope.LOCAL)
                        onDismiss()
                    }
                )
                DeleteOptionRow(
                    icon = { Icon(Icons.Outlined.CloudOff, null, tint = if (hasCloudAny) onSurface else muted.copy(alpha = 0.45f), modifier = Modifier.size(20.dp)) },
                    title = "Delete from Telegram Cloud",
                    subtitle = if (hasCloudAny) "Deletes synced posts in TeleTube Cloud" else "None selected are in Telegram Cloud",
                    enabled = hasCloudAny,
                    destructive = false,
                    onClick = {
                        onConfirmDelete(DeleteScope.CLOUD)
                        onDismiss()
                    }
                )
                DeleteOptionRow(
                    icon = { Icon(Icons.Outlined.DeleteForever, null, tint = errorColor, modifier = Modifier.size(20.dp)) },
                    title = "Delete everywhere",
                    subtitle = "Removes from device and Telegram Cloud",
                    enabled = true,
                    destructive = true,
                    onClick = {
                        onConfirmDelete(DeleteScope.BOTH)
                        onDismiss()
                    }
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = muted)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileDetailsSheet(
    item: LibraryEntry.MediaFile,
    folderPathLabel: String,
    onDismiss: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenFolder: () -> Unit,
    onCopyPath: () -> Unit,
    onShare: () -> Unit,
    onUpload: () -> Unit,
    onOpenInTelegram: () -> Unit
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val sourceLabel = when {
        !item.isCloudOnly && item.telegramRecord != null -> "Synced (Device + Telegram Cloud)"
        item.isCloudOnly && item.telegramRecord != null -> "Telegram Cloud Only"
        else -> "Device Storage Only"
    }
    val formattedDate = remember(item.lastModified) {
        runCatching {
            SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault()).format(Date(item.lastModified))
        }.getOrDefault("Unknown")
    }
    val durationLabel = item.durationSeconds?.takeIf { it > 0L }?.let { sec ->
        val m = sec / 60L
        val s = sec % 60L
        String.format(Locale.US, "%d:%02d", m, s)
    }
    val pathValue = item.displayPath ?: item.file?.absolutePath ?: "TeleTube Cloud"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "File Info & Storage",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = onSurface
            )
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            HorizontalDivider(color = onSurface.copy(alpha = 0.08f))

            DetailRow("Source", sourceLabel)
            DetailRow("Library Folder", folderPathLabel)
            DetailRow("Format", "${item.extension.uppercase()} · ${item.mimeType}")
            DetailRow("Size", if (item.sizeBytes > 0L) formatFileBytes(item.sizeBytes) else "Stream / Unknown")
            if (durationLabel != null) DetailRow("Duration", durationLabel)
            DetailRow("Modified", formattedDate)
            item.telegramRecord?.let { rec ->
                DetailRow("Telegram Post", "Chat ${rec.chatId} · Msg #${rec.messageId}")
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Storage Path", style = MaterialTheme.typography.labelSmall, color = muted)
                    Text(
                        text = pathValue,
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onCopyPath) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy path", tint = muted, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        onDismiss()
                        onOpenFile()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open File")
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenFolder()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Folder")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (item.file != null || item.contentUri != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onShare()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                    if (item.telegramRecord == null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onUpload()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.CloudUpload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Cloud")
                        }
                    }
                }
                if (item.telegramRecord != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenInTelegram()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Send, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Telegram")
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
