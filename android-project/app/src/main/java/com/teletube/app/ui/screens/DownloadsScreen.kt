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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teletube.app.model.DeleteScope
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.LibraryEntry
import com.teletube.app.ui.components.ArtworkThumb
import com.teletube.app.ui.components.DeleteMediaDialog
import com.teletube.app.ui.components.formatEtaSec
import com.teletube.app.ui.components.formatFileBytes
import com.teletube.app.ui.components.formatSpeedBps

@Composable
fun DownloadsScreen(
    jobs: List<DownloadJob>,
    libraryItems: List<LibraryEntry.MediaFile>,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRetry: (String) -> Unit,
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
                    text = "Saved to Downloads/TeleTube",
                    style = MaterialTheme.typography.labelSmall,
                    color = muted
                )
            }
            if (historyJobs.isNotEmpty()) {
                TextButton(onClick = onClearCompleted) {
                    Text("Clear done", color = muted)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = onOpenFolder,
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open Downloads Folder", fontWeight = FontWeight.Medium)
        }

        Spacer(Modifier.height(14.dp))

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
                        text = "No downloads yet",
                        style = MaterialTheme.typography.titleSmall,
                        color = onBg,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Live progress, speed, and direct storage file links will appear here.",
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeJobs.isNotEmpty()) {
                item {
                    Text(
                        text = "Active (${activeJobs.size})",
                        style = MaterialTheme.typography.labelMedium,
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
private fun ActiveDownloadCard(
    job: DownloadJob,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit
) {
    val surface = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.secondary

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
                    Text(
                        text = job.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${job.source.label} · ${job.statusLine}",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (job.status == DownloadJobStatus.PAUSED) {
                    IconButton(onClick = onResume) {
                        Icon(Icons.Outlined.PlayArrow, "Resume", tint = onSurface)
                    }
                } else {
                    IconButton(onClick = onPause) {
                        Icon(Icons.Outlined.Pause, "Pause", tint = onSurface)
                    }
                }
                IconButton(onClick = onCancel) {
                    Icon(Icons.Outlined.Close, "Cancel", tint = muted)
                }
            }

            Spacer(Modifier.height(10.dp))
            val isConnecting = (job.status == DownloadJobStatus.RUNNING || job.status == DownloadJobStatus.VERIFYING) &&
                job.progressPercent <= 0.5f && job.bytesDownloaded == 0L
            if (isConnecting) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = onSurface.copy(alpha = 0.08f)
                )
            } else {
                LinearProgressIndicator(
                    progress = { (job.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (job.status == DownloadJobStatus.PAUSED) muted else accent,
                    trackColor = onSurface.copy(alpha = 0.08f)
                )
            }
            Spacer(Modifier.height(6.dp))

            val sizeText = when {
                job.totalBytes > 0L -> "${formatFileBytes(job.bytesDownloaded)} / ${formatFileBytes(job.totalBytes)}"
                job.bytesDownloaded > 0L -> formatFileBytes(job.bytesDownloaded)
                isConnecting -> "Connecting…"
                else -> "${job.progressPercent.toInt()}%"
            }
            val speedText = formatSpeedBps(job.bytesPerSec)
            val etaText = if (job.status == DownloadJobStatus.RUNNING) formatEtaSec(job.etaSeconds) else ""
            val metaLine = listOf(sizeText, speedText, etaText).filter { it.isNotBlank() }.joinToString(" · ")
            val tnumStyle = MaterialTheme.typography.labelSmall.merge(TextStyle(fontFeatureSettings = "tnum"))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(metaLine, style = tnumStyle, color = muted)
                Text(
                    text = if (isConnecting) "—" else "${job.progressPercent.toInt()}%",
                    style = tnumStyle,
                    color = onSurface,
                    fontWeight = FontWeight.SemiBold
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
                            job.totalBytes.takeIf { it > 0L }?.let { formatFileBytes(it) },
                            job.source.label
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isDone -> accent
                            isFailed -> MaterialTheme.colorScheme.error
                            else -> muted
                        }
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
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = onSurface.copy(alpha = 0.06f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hasFileLink) {
                            TextButton(onClick = onPlay, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Icon(Icons.Outlined.PlayArrow, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Play", style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(onClick = onOpenFile, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Open File", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (hasTelegramLink) {
                            TextButton(onClick = onOpenInTelegram, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Icon(Icons.Outlined.Send, null, tint = accent, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open in Telegram", color = accent, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    if (hasFileLink) {
                        Row {
                            IconButton(onClick = onCopyPath, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.ContentCopy, "Copy path", tint = muted, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.Share, "Share", tint = muted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
