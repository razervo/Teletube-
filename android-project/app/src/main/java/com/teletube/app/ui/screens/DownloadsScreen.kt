package com.teletube.app.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletube.app.model.DeleteScope
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobSource
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.TransferPhase
import com.teletube.app.model.TransferTelemetry
import com.teletube.app.ui.components.ArtworkThumb
import com.teletube.app.ui.components.DeleteMediaDialog
import com.teletube.app.ui.components.formatEtaSec
import com.teletube.app.ui.components.formatFileBytes
import com.teletube.app.ui.components.formatSpeedBps

@Composable
fun DownloadsScreen(
    jobs: List<DownloadJob>,
    telemetry: TransferTelemetry,
    libraryItems: List<LibraryEntry.MediaFile>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
    onRetryAllFailed: () -> Unit,
    onRemove: (String) -> Unit,
    onDeleteItemWithScope: (LibraryEntry.MediaFile, DeleteScope) -> Unit,
    onClearCompleted: () -> Unit,
    onPlayJob: (DownloadJob) -> Unit,
    onOpenFile: (DownloadJob) -> Unit,
    onOpenFolder: () -> Unit,
    onCopyPath: (DownloadJob) -> Unit,
    onShareJob: (DownloadJob) -> Unit,
    onOpenInTelegram: (DownloadJob) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<Pair<DownloadJob, LibraryEntry.MediaFile>?>(null) }
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val activeJobs = jobs.filter {
        it.status == DownloadJobStatus.RUNNING ||
            it.status == DownloadJobStatus.QUEUED ||
            it.status == DownloadJobStatus.VERIFYING ||
            it.status == DownloadJobStatus.PAUSED
    }
    val historyJobs = jobs.filter {
        it.status == DownloadJobStatus.COMPLETED ||
            it.status == DownloadJobStatus.FAILED ||
            it.status == DownloadJobStatus.CANCELLED
    }
    val failedCount = historyJobs.count { it.status == DownloadJobStatus.FAILED }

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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Downloads",
                    style = MaterialTheme.typography.headlineSmall,
                    color = onBg,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = "Saved to Downloads/TeleTube/Artist/Album",
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (historyJobs.isNotEmpty()) {
                TextButton(onClick = onClearCompleted) {
                    Text("Clear done", color = muted)
                }
            }
        }

        // Real-Time Dual-Lane Transfer Strip
        if (activeJobs.isNotEmpty() || telemetry.autoBoostActive) {
            Spacer(Modifier.height(10.dp))
            LiveTransferTelemetryStrip(telemetry = telemetry)
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenFolder,
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Open Folder", fontWeight = FontWeight.Medium, maxLines = 1)
            }
            if (failedCount > 0) {
                OutlinedButton(
                    onClick = onRetryAllFailed,
                    modifier = Modifier.height(42.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Retry $failedCount", maxLines = 1)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (jobs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.DownloadDone,
                        contentDescription = null,
                        tint = muted.copy(alpha = 0.6f),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "No transfers yet",
                        style = MaterialTheme.typography.titleSmall,
                        color = onBg,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Parallel download & Telegram cloud upload lanes with live MB/s will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted
                    )
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (activeJobs.isNotEmpty()) {
                item {
                    val dlActive = activeJobs.count { it.source != DownloadJobSource.TELEGRAM_UPLOAD }
                    val upActive = activeJobs.count { it.source == DownloadJobSource.TELEGRAM_UPLOAD }
                    Text(
                        text = "Active (${activeJobs.size}) · $dlActive down · $upActive cloud up",
                        style = MaterialTheme.typography.labelMedium.merge(TextStyle(fontFeatureSettings = "tnum")),
                        color = muted,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(activeJobs, key = { it.id }) { job ->
                    ActiveDownloadCard(
                        job = job,
                        onPause = { onPause(job.id) },
                        onResume = { onResume(job.id) },
                        onCancel = { onCancel(job.id) }
                    )
                }
            }

            if (historyJobs.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(if (activeJobs.isNotEmpty()) 6.dp else 0.dp))
                    Text(
                        text = "History (${historyJobs.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = muted,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(historyJobs, key = { it.id }) { job ->
                    HistoryDownloadCard(
                        job = job,
                        onPlay = { onPlayJob(job) },
                        onOpenFile = { onOpenFile(job) },
                        onCopyPath = { onCopyPath(job) },
                        onShare = { onShareJob(job) },
                        onOpenInTelegram = { onOpenInTelegram(job) },
                        onRetry = { onRetry(job.id) },
                        onRemove = {
                            val matching = if (job.status == DownloadJobStatus.COMPLETED) {
                                libraryItems.firstOrNull { item ->
                                    (job.fileName != null && item.name == job.fileName) ||
                                        (job.contentUri != null && item.contentUri?.toString() == job.contentUri) ||
                                        (job.telegramChatId != null && job.telegramMessageId != null &&
                                            item.telegramRecord?.chatId == job.telegramChatId &&
                                            item.telegramRecord?.messageId == job.telegramMessageId)
                                }
                            } else null
                            if (matching != null) {
                                pendingDelete = job to matching
                            } else {
                                onRemove(job.id)
                            }
                        }
                    )
                }
            }
        }
    }

    pendingDelete?.let { (job, media) ->
        DeleteMediaDialog(
            item = media,
            onDismiss = { pendingDelete = null },
            onConfirmDelete = { scope ->
                onDeleteItemWithScope(media, scope)
                if (scope == DeleteScope.BOTH || (scope == DeleteScope.LOCAL && media.telegramRecord == null) || (scope == DeleteScope.CLOUD && media.isCloudOnly)) {
                    onRemove(job.id)
                }
                pendingDelete = null
            }
        )
    }
}

@Composable
private fun LiveTransferTelemetryStrip(telemetry: TransferTelemetry) {
    val accent = MaterialTheme.colorScheme.secondary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val downloadTint = Color(0xFF10B981)
    val tnum = MaterialTheme.typography.labelMedium.merge(TextStyle(fontFeatureSettings = "tnum"))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.ArrowDownward, contentDescription = null, tint = downloadTint, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = formatSpeedBps(telemetry.downloadBytesPerSec).ifBlank { "0 KB/s" },
                    style = tnum,
                    color = onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.ArrowUpward, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = formatSpeedBps(telemetry.uploadBytesPerSec).ifBlank { "0 KB/s" },
                    style = tnum,
                    color = onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Bolt, contentDescription = null, tint = if (telemetry.autoBoostActive) accent else muted, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(3.dp))
            Text(
                text = if (telemetry.autoBoostActive) "Auto-Boost" else "Idle",
                style = MaterialTheme.typography.labelSmall,
                color = if (telemetry.autoBoostActive) accent else muted,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ActiveDownloadCard(
    job: DownloadJob,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    val surface = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val isUpload = job.source == DownloadJobSource.TELEGRAM_UPLOAD
    val downloadColor = Color(0xFF10B981)
    val uploadColor = MaterialTheme.colorScheme.secondary
    val verifyColor = Color(0xFFF59E0B)
    val activeColor = when {
        job.phase == TransferPhase.VERIFYING || job.phase == TransferPhase.COPYING -> verifyColor
        isUpload -> uploadColor
        else -> downloadColor
    }

    val badgeLabel = when {
        job.status == DownloadJobStatus.PAUSED -> "PAUSED"
        job.status == DownloadJobStatus.QUEUED -> if (isUpload) "UPLOAD QUEUED" else "QUEUED"
        job.phase == TransferPhase.MATCHING -> "MATCHING"
        job.phase == TransferPhase.COPYING -> "SAVING"
        job.phase == TransferPhase.VERIFYING -> "VERIFYING"
        isUpload -> "UPLOADING"
        job.source == DownloadJobSource.TORRENT_MAGNET -> "TORRENT"
        else -> "DOWNLOADING"
    }

    val targetProgress = (job.progressPercent / 100f).coerceIn(0f, 1f)
    val smoothProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "job_progress_${job.id}"
    )

    val breadcrumb = listOfNotNull(
        job.artistName?.takeIf { it.isNotBlank() },
        job.albumName?.takeIf { it.isNotBlank() }
    ).joinToString(" / ")

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkThumb(
                    title = job.title,
                    thumbnailUrl = job.thumbnailUrl,
                    isVideo = job.isVideo,
                    size = 44.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(activeColor.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.5.sp),
                                color = if (job.status == DownloadJobStatus.PAUSED) muted else activeColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (breadcrumb.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = breadcrumb,
                                style = MaterialTheme.typography.labelSmall,
                                color = muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = job.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = job.statusLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (job.status == DownloadJobStatus.PAUSED) {
                    IconButton(onClick = onResume, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.PlayArrow, "Resume", tint = onSurface)
                    }
                } else {
                    IconButton(onClick = onPause, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Pause, "Pause", tint = onSurface)
                    }
                }
                IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Close, "Cancel", tint = muted)
                }
            }

            Spacer(Modifier.height(10.dp))
            val isConnecting = (job.status == DownloadJobStatus.RUNNING || job.status == DownloadJobStatus.VERIFYING) &&
                job.progressPercent <= 0.5f && job.bytesDownloaded == 0L &&
                job.phase in setOf(TransferPhase.CONNECTING, TransferPhase.MATCHING)
            if (isConnecting) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = activeColor,
                    trackColor = onSurface.copy(alpha = 0.08f)
                )
            } else {
                LinearProgressIndicator(
                    progress = { smoothProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (job.status == DownloadJobStatus.PAUSED) muted else activeColor,
                    trackColor = onSurface.copy(alpha = 0.08f)
                )
            }
            Spacer(Modifier.height(6.dp))

            val sizeText = when {
                job.totalBytes > 0L -> "${formatFileBytes(job.bytesDownloaded)} / ${formatFileBytes(job.totalBytes)}"
                job.bytesDownloaded > 0L -> formatFileBytes(job.bytesDownloaded)
                isConnecting -> if (job.phase == TransferPhase.MATCHING) "Finding best audio…" else "Connecting…"
                else -> "${job.progressPercent.toInt()}%"
            }
            val speedText = formatSpeedBps(job.bytesPerSec)
            val etaText = if (job.status == DownloadJobStatus.RUNNING) formatEtaSec(job.etaSeconds) else ""
            val metaLine = listOf(sizeText, speedText, etaText).filter { it.isNotBlank() }.joinToString(" · ")
            val tnumStyle = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum"))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(metaLine, style = tnumStyle, color = if (speedText.isNotBlank()) onSurface else muted)
                Text(
                    text = if (isConnecting) "—" else "${(smoothProgress * 100f).toInt()}%",
                    style = tnumStyle,
                    color = activeColor,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun HistoryDownloadCard(
    job: DownloadJob,
    onPlay: () -> Unit,
    onOpenFile: () -> Unit,
    onCopyPath: () -> Unit,
    onShare: () -> Unit,
    onOpenInTelegram: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit
) {
    val surface = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.secondary
    val isDone = job.status == DownloadJobStatus.COMPLETED
    val isFailed = job.status == DownloadJobStatus.FAILED
    val hasFileLink = isDone && (!job.contentUri.isNullOrBlank() || !job.localFilePath.isNullOrBlank())
    val hasTelegramLink = isDone && job.telegramChatId != null && job.telegramMessageId != null
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = hasFileLink) { onPlay() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkThumb(
                    title = job.title,
                    thumbnailUrl = job.thumbnailUrl,
                    isVideo = job.isVideo,
                    size = 44.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            job.status.label,
                            if (job.source == DownloadJobSource.TORRENT_MAGNET) "Torrent" else null,
                            job.artistName,
                            job.albumName,
                            job.totalBytes.takeIf { it > 0L }?.let { formatFileBytes(it) }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isDone -> accent
                            isFailed -> MaterialTheme.colorScheme.error
                            else -> muted
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isFailed || job.status == DownloadJobStatus.CANCELLED) {
                    IconButton(onClick = onRetry) {
                        Icon(Icons.Outlined.Refresh, "Retry", tint = onSurface)
                    }
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Outlined.DeleteOutline, "Remove from history", tint = muted, modifier = Modifier.size(20.dp))
                }
            }

            if (isFailed && !job.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = job.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (hasTelegramLink) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.CloudDone,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Saved in ${job.cloudChannelTitle ?: "TeleTube Cloud"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (hasFileLink || hasTelegramLink) {
                if (hasFileLink) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = job.displayPath ?: job.fileName ?: "Downloads/TeleTube",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = onSurface.copy(alpha = 0.06f))
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasFileLink) {
                        TextButton(onClick = onPlay, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Outlined.PlayArrow, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        TextButton(onClick = onOpenInTelegram, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.Outlined.Send, null, tint = accent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Open in Telegram", color = accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Outlined.MoreVert, "More actions", tint = muted, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (hasFileLink) {
                                DropdownMenuItem(
                                    text = { Text("Open File") },
                                    leadingIcon = { Icon(Icons.Outlined.OpenInNew, null) },
                                    onClick = {
                                        menuOpen = false
                                        onOpenFile()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Copy Path") },
                                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                                    onClick = {
                                        menuOpen = false
                                        onCopyPath()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Share") },
                                    leadingIcon = { Icon(Icons.Outlined.Share, null) },
                                    onClick = {
                                        menuOpen = false
                                        onShare()
                                    }
                                )
                            }
                            if (hasTelegramLink) {
                                DropdownMenuItem(
                                    text = { Text("Open in Telegram") },
                                    leadingIcon = { Icon(Icons.Outlined.Send, null, tint = accent) },
                                    onClick = {
                                        menuOpen = false
                                        onOpenInTelegram()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
