package com.teletube.app.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobSource
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.LocalRetentionPolicy
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.storage.MediaStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared in-process queue backing DownloadForegroundService and the dedicated Downloads tab:
 * - Persists completed, failed, and paused download history across app restarts.
 * - Tracks real byte progress, transfer speed (bytes/sec), and ETA.
 * - Captures real MediaStore content:// URIs and Downloads/TeleTube display paths for instant file links.
 */
object DownloadQueueManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runningJobs = ConcurrentHashMap<String, Job>()

    private val _jobs = MutableStateFlow<List<DownloadJob>>(emptyList())
    val jobs: StateFlow<List<DownloadJob>> = _jobs.asStateFlow()

    private val _events = MutableStateFlow<String?>(null)
    val lastEvent: StateFlow<String?> = _events.asStateFlow()

    private val lastEmitMs = ConcurrentHashMap<String, Long>()
    private var persistJob: Job? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var historyLoaded = false

    fun ensureContext(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (!historyLoaded) {
            historyLoaded = true
            scope.launch {
                val saved = TeleTubePreferences(ctx).getDownloadHistory()
                if (saved.isNotEmpty() && _jobs.value.isEmpty()) {
                    _jobs.value = saved
                }
            }
        }
    }

    private fun persistHistory(context: Context? = appContext) {
        val ctx = context ?: return
        persistJob?.cancel()
        persistJob = scope.launch {
            kotlinx.coroutines.delay(250L)
            TeleTubePreferences(ctx).saveDownloadHistory(_jobs.value)
        }
    }

    fun updateItemRenameInHistory(oldFileName: String, newFileName: String, newDisplayPath: String) {
        val newTitle = newFileName.substringBeforeLast('.')
        _jobs.update { list ->
            list.map { job ->
                if (!job.fileName.isNullOrBlank() && job.fileName.equals(oldFileName, ignoreCase = true)) {
                    job.copy(
                        fileName = newFileName,
                        title = newTitle,
                        displayPath = newDisplayPath,
                        statusLine = if (job.status == DownloadJobStatus.COMPLETED) "Saved to $newDisplayPath" else job.statusLine
                    )
                } else job
            }
        }
        persistHistory()
    }

    fun enqueue(context: Context, job: DownloadJob) {
        ensureContext(context)
        _jobs.update { listOf(job) + it }
        persistHistory(context)
        DownloadForegroundService.startOrRefresh(context)
        pumpQueue(context)
    }

    fun enqueueAll(context: Context, newJobs: List<DownloadJob>) {
        if (newJobs.isEmpty()) return
        ensureContext(context)
        _jobs.update { newJobs + it }
        persistHistory(context)
        DownloadForegroundService.startOrRefresh(context)
        pumpQueue(context)
    }

    fun pause(jobId: String) {
        val job = _jobs.value.firstOrNull { it.id == jobId } ?: return
        runningJobs.remove(jobId)?.cancel()
        when (job.source) {
            DownloadJobSource.YOUTUBE_LINK -> DownloadEngine.cancel(jobId)
            DownloadJobSource.TELEGRAM_MEDIA -> job.telegramFileId?.let { TdLibManager.cancelDownload(it) }
            DownloadJobSource.TELEGRAM_UPLOAD -> Unit
        }
        updateJob(jobId, persist = true) { it.copy(status = DownloadJobStatus.PAUSED, bytesPerSec = 0L, statusLine = "Paused") }
    }

    fun resume(context: Context, jobId: String) {
        ensureContext(context)
        updateJob(jobId, persist = true) {
            it.copy(status = DownloadJobStatus.QUEUED, statusLine = "Waiting in queue...", errorMessage = null)
        }
        DownloadForegroundService.startOrRefresh(context)
        pumpQueue(context)
    }

    fun cancel(jobId: String) {
        val job = _jobs.value.firstOrNull { it.id == jobId } ?: return
        runningJobs.remove(jobId)?.cancel()
        when (job.source) {
            DownloadJobSource.YOUTUBE_LINK -> DownloadEngine.cancel(jobId)
            DownloadJobSource.TELEGRAM_MEDIA -> job.telegramFileId?.let { TdLibManager.cancelDownload(it) }
            DownloadJobSource.TELEGRAM_UPLOAD -> Unit
        }
        updateJob(jobId, persist = true) { it.copy(status = DownloadJobStatus.CANCELLED, bytesPerSec = 0L, statusLine = "Cancelled") }
    }

    fun retry(context: Context, jobId: String) {
        ensureContext(context)
        updateJob(jobId, persist = true) {
            it.copy(
                status = DownloadJobStatus.QUEUED,
                progressPercent = 0f,
                bytesDownloaded = 0L,
                bytesPerSec = 0L,
                etaSeconds = -1L,
                errorMessage = null,
                statusLine = "Queued for retry..."
            )
        }
        DownloadForegroundService.startOrRefresh(context)
        pumpQueue(context)
    }

    fun removeJob(jobId: String) {
        runningJobs.remove(jobId)?.cancel()
        _jobs.update { list -> list.filterNot { it.id == jobId } }
        persistHistory()
    }

    fun clearCompleted() {
        _jobs.update { list ->
            list.filter {
                it.status == DownloadJobStatus.QUEUED ||
                    it.status == DownloadJobStatus.RUNNING ||
                    it.status == DownloadJobStatus.VERIFYING ||
                    it.status == DownloadJobStatus.PAUSED
            }
        }
        persistHistory()
    }

    fun hasActiveWork(): Boolean = _jobs.value.any {
        it.status == DownloadJobStatus.QUEUED ||
            it.status == DownloadJobStatus.RUNNING ||
            it.status == DownloadJobStatus.VERIFYING
    }

    private fun pumpQueue(context: Context) {
        val prefs = TeleTubePreferences(context)
        val configuredMax = prefs.getMaxConcurrentDownloads()
        val onWifi = isOnWifi(context)
        val maxConcurrent = if (onWifi) configuredMax else configuredMax.coerceAtMost(2)

        if (prefs.getWifiOnlyDownloads() && !onWifi) {
            _jobs.value
                .filter { it.status == DownloadJobStatus.QUEUED }
                .forEach { queued ->
                    updateJob(queued.id) { it.copy(statusLine = "Waiting for Wi-Fi...") }
                }
            return
        }

        val activeCount = runningJobs.size
        val slots = (maxConcurrent - activeCount).coerceAtLeast(0)
        if (slots == 0) return

        val toStart = _jobs.value
            .filter { it.status == DownloadJobStatus.QUEUED && !runningJobs.containsKey(it.id) }
            .takeLast(slots)

        toStart.forEach { job ->
            val coroutine = scope.launch {
                try {
                    when (job.source) {
                        DownloadJobSource.YOUTUBE_LINK -> executeYoutubeJob(context, prefs, job)
                        DownloadJobSource.TELEGRAM_MEDIA -> executeTelegramDownloadJob(context, prefs, job)
                        DownloadJobSource.TELEGRAM_UPLOAD -> executeTelegramUploadJob(context, prefs, job)
                    }
                } finally {
                    runningJobs.remove(job.id)
                    DownloadForegroundService.startOrRefresh(context)
                    pumpQueue(context)
                }
            }
            runningJobs[job.id] = coroutine
        }
    }

    private suspend fun executeYoutubeJob(
        context: Context,
        prefs: TeleTubePreferences,
        job: DownloadJob
    ) {
        updateJob(job.id) { it.copy(status = DownloadJobStatus.RUNNING, statusLine = "Connecting…") }
        val stagingDir = MediaStorage.createStagingDir(context)
        var lastPct = 0f
        var lastEta = -1L
        var lastBytes = 0L
        var lastTotal = job.totalBytes
        var lastSpeed = 0L
        var lastPhase = "Connecting…"
        var lastSampleTime = System.currentTimeMillis()
        try {
            val request = DownloadEngine.buildJobRequest(job, stagingDir)
            DownloadEngine.executeRequest(context, request, job.id) { progress, etaSeconds, line ->
                val snap = DownloadEngine.parseProgressLine(line, progress.coerceAtLeast(lastPct), if (etaSeconds >= 0L) etaSeconds else lastEta)
                val now = System.currentTimeMillis()
                if (snap != null) {
                    lastPct = snap.percent
                    if (snap.bytesDownloaded > 0L) lastBytes = snap.bytesDownloaded
                    if (snap.totalBytes > 0L) lastTotal = snap.totalBytes
                    if (snap.bytesPerSec > 0L) {
                        lastSpeed = snap.bytesPerSec
                    } else if (lastBytes > 0L && now - lastSampleTime >= 500L) {
                        lastSampleTime = now
                    }
                    if (snap.etaSeconds >= 0L) lastEta = snap.etaSeconds
                    lastPhase = snap.phaseLine
                } else if (progress > 0f) {
                    lastPct = progress.coerceIn(0f, 100f)
                    if (etaSeconds >= 0L) lastEta = etaSeconds
                    lastPhase = "Downloading · ${lastPct.toInt()}%"
                }
                val isCritical = lastPct >= 99f || lastPhase.startsWith("Converting") || lastPhase.startsWith("Merging") || lastPhase.startsWith("Tagging")
                if (shouldEmitProgress(job.id, now, force = isCritical)) {
                    updateJob(job.id) {
                        it.copy(
                            status = DownloadJobStatus.RUNNING,
                            progressPercent = lastPct,
                            bytesDownloaded = lastBytes,
                            totalBytes = lastTotal,
                            bytesPerSec = lastSpeed,
                            etaSeconds = lastEta,
                            statusLine = lastPhase
                        )
                    }
                    DownloadForegroundService.updateNotification(context, force = isCritical)
                }
            }

            val exportedFiles = MediaStorage.exportStagingFiles(context, stagingDir, job.subfolderName)
            if (exportedFiles.isEmpty()) {
                error("Download finished, but no output media file was found.")
            }

            val primary = exportedFiles.first()
            exportedFiles.forEach { exported ->
                val itemId = "local_${exported.fileName}"
                if (!job.targetFolderId.isNullOrBlank()) {
                    prefs.setItemFolder(itemId, job.targetFolderId)
                }
                if (!job.albumName.isNullOrBlank()) {
                    prefs.setItemAlbum(itemId, job.albumName)
                }
                if (!job.targetPlaylistId.isNullOrBlank()) {
                    val playlists = prefs.getPlaylists().map { p ->
                        if (p.id == job.targetPlaylistId && !p.trackIds.contains(itemId)) {
                            p.copy(trackIds = p.trackIds + itemId, updatedAt = System.currentTimeMillis())
                        } else {
                            p
                        }
                    }
                    prefs.savePlaylists(playlists)
                }

                if (prefs.getAutoUploadToSavedMessages() && TdLibManager.authState.value is TelegramAuthState.Ready) {
                    val tempUploadFile = MediaStorage.materializeToTempFile(context, exported)
                    if (tempUploadFile != null) {
                        val uploadJob = DownloadJob(
                            id = "up_${System.currentTimeMillis()}_${exported.fileName.hashCode()}",
                            source = DownloadJobSource.TELEGRAM_UPLOAD,
                            title = exported.fileName.substringBeforeLast('.'),
                            urlOrRef = exported.displayPath,
                            isVideo = exported.fileName.endsWith(".mp4", true),
                            targetFolderId = job.targetFolderId,
                            cloudChannelTitle = prefs.getCloudChannelTitle(),
                            localFilePath = tempUploadFile.absolutePath,
                            contentUri = exported.contentUri.toString(),
                            displayPath = exported.displayPath,
                            mimeType = exported.mimeType,
                            fileName = exported.fileName,
                            totalBytes = exported.sizeBytes,
                            statusLine = "Queued for ${prefs.getCloudChannelTitle()}..."
                        )
                        _jobs.update { listOf(uploadJob) + it }
                    }
                }
            }

            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.COMPLETED,
                    progressPercent = 100f,
                    totalBytes = primary.sizeBytes,
                    bytesDownloaded = primary.sizeBytes,
                    bytesPerSec = 0L,
                    etaSeconds = 0L,
                    contentUri = primary.contentUri.toString(),
                    localFilePath = primary.localFile?.absolutePath,
                    displayPath = primary.displayPath,
                    mimeType = primary.mimeType,
                    fileName = primary.fileName,
                    completedAt = System.currentTimeMillis(),
                    statusLine = "Saved to ${primary.displayPath}"
                )
            }
            _events.value = "Saved ${primary.fileName} · Open in Downloads"
        } catch (t: Throwable) {
            if (_jobs.value.firstOrNull { it.id == job.id }?.status in setOf(DownloadJobStatus.CANCELLED, DownloadJobStatus.PAUSED)) return
            val info = DownloadEngine.classifyError(t)
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    bytesPerSec = 0L,
                    errorMessage = if (info.likelyOutdated) {
                        "Extraction engine looks outdated — open Search or Settings and tap Update Engine, then retry."
                    } else {
                        info.message
                    },
                    statusLine = if (info.likelyOutdated) "Update Engine & retry" else "Failed"
                )
            }
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    private suspend fun executeTelegramDownloadJob(
        context: Context,
        prefs: TeleTubePreferences,
        job: DownloadJob
    ) {
        val fileId = job.telegramFileId ?: run {
            updateJob(job.id, persist = true) {
                it.copy(status = DownloadJobStatus.FAILED, errorMessage = "Missing Telegram file ID.")
            }
            return
        }
        updateJob(job.id) { it.copy(status = DownloadJobStatus.RUNNING, statusLine = "Connecting to Telegram...") }

        val stagingDir = MediaStorage.createStagingDir(context)
        val ext = if (job.isVideo) "mp4" else "mp3"
        val safeName = job.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(90).ifBlank { "telegram_media" }
        val target = File(stagingDir, "$safeName.$ext")
        var lastTimestamp = System.currentTimeMillis()
        var lastBytes = 0L
        var smoothedSpeed = 0L

        val result = TdLibManager.downloadFileToPath(fileId, target) { downloaded, total ->
            val now = System.currentTimeMillis()
            val dtMs = now - lastTimestamp
            if (dtMs >= 350L && downloaded > lastBytes) {
                val instantSpeed = ((downloaded - lastBytes) * 1000L / dtMs.coerceAtLeast(1L)).coerceAtLeast(0L)
                smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed else ((smoothedSpeed * 6 + instantSpeed * 4) / 10)
                lastTimestamp = now
                lastBytes = downloaded
            }
            val pct = if (total > 0L) (downloaded * 100f / total).coerceIn(0f, 100f) else 0f
            val eta = if (smoothedSpeed > 0L && total > downloaded) (total - downloaded) / smoothedSpeed else -1L
            val isComplete = total > 0L && downloaded >= total
            if (shouldEmitProgress(job.id, now, force = isComplete)) {
                updateJob(job.id) {
                    it.copy(
                        status = DownloadJobStatus.RUNNING,
                        progressPercent = pct,
                        bytesDownloaded = downloaded,
                        totalBytes = total,
                        bytesPerSec = smoothedSpeed,
                        etaSeconds = eta,
                        statusLine = if (pct > 0f) "Telegram · ${pct.toInt()}%" else "Connecting to Telegram…"
                    )
                }
                DownloadForegroundService.updateNotification(context, force = isComplete)
            }
        }

        result.onSuccess { file ->
            val exported = MediaStorage.exportStagingFiles(context, stagingDir, job.subfolderName)
            val primary = exported.firstOrNull()
            val fileName = primary?.fileName ?: file.name
            val displayPath = primary?.displayPath ?: "Downloads/TeleTube/$fileName"
            val itemId = "local_$fileName"
            if (!job.targetFolderId.isNullOrBlank()) {
                prefs.setItemFolder(itemId, job.targetFolderId)
            }
            if (!job.targetPlaylistId.isNullOrBlank()) {
                val playlists = prefs.getPlaylists().map { p ->
                    if (p.id == job.targetPlaylistId && !p.trackIds.contains(itemId)) {
                        p.copy(trackIds = p.trackIds + itemId, updatedAt = System.currentTimeMillis())
                    } else {
                        p
                    }
                }
                prefs.savePlaylists(playlists)
            }
            val size = primary?.sizeBytes ?: file.length()
            if (prefs.getAutoUploadToSavedMessages() && TdLibManager.authState.value is TelegramAuthState.Ready) {
                val tempUploadFile = primary?.let { MediaStorage.materializeToTempFile(context, it) }
                val uploadJob = DownloadJob(
                    id = "up_${System.currentTimeMillis()}_${fileName.hashCode()}",
                    source = DownloadJobSource.TELEGRAM_UPLOAD,
                    title = fileName.substringBeforeLast('.'),
                    urlOrRef = displayPath,
                    isVideo = job.isVideo,
                    targetFolderId = job.targetFolderId,
                    telegramChatId = job.telegramChatId,
                    telegramMessageId = job.telegramMessageId,
                    cloudChannelTitle = prefs.getCloudChannelTitle(),
                    localFilePath = tempUploadFile?.absolutePath,
                    contentUri = primary?.contentUri?.toString(),
                    displayPath = displayPath,
                    mimeType = primary?.mimeType ?: MediaStorage.mimeTypeFor(ext),
                    fileName = fileName,
                    totalBytes = size,
                    statusLine = "Syncing to ${prefs.getCloudChannelTitle()}..."
                )
                _jobs.update { listOf(uploadJob) + it }
            }
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.COMPLETED,
                    progressPercent = 100f,
                    bytesDownloaded = size,
                    totalBytes = size,
                    bytesPerSec = 0L,
                    etaSeconds = 0L,
                    contentUri = primary?.contentUri?.toString(),
                    localFilePath = primary?.localFile?.absolutePath,
                    displayPath = displayPath,
                    mimeType = primary?.mimeType ?: MediaStorage.mimeTypeFor(ext),
                    fileName = fileName,
                    completedAt = System.currentTimeMillis(),
                    statusLine = "Saved to $displayPath"
                )
            }
            _events.value = "Saved $fileName · Syncing to ${prefs.getCloudChannelTitle()}"
        }.onFailure { err ->
            if (_jobs.value.firstOrNull { it.id == job.id }?.status in setOf(DownloadJobStatus.CANCELLED, DownloadJobStatus.PAUSED)) return
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    bytesPerSec = 0L,
                    errorMessage = err.message ?: "Telegram download failed.",
                    statusLine = "Failed"
                )
            }
        }
        stagingDir.deleteRecursively()
    }

    private suspend fun executeTelegramUploadJob(
        context: Context,
        prefs: TeleTubePreferences,
        job: DownloadJob
    ) {
        val localFile = job.localFilePath?.let { File(it) }?.takeIf { it.exists() }
        val fileName = job.fileName ?: localFile?.name ?: "${job.title}.${if (job.isVideo) "mp4" else "mp3"}"
        val targetLabel = prefs.getCloudChannelTitle()

        if (localFile == null && (job.telegramChatId == null || job.telegramMessageId == null)) {
            updateJob(job.id, persist = true) {
                it.copy(status = DownloadJobStatus.FAILED, errorMessage = "Local file not found for cloud sync.")
            }
            return
        }

        updateJob(job.id) { it.copy(status = DownloadJobStatus.RUNNING, statusLine = "Syncing to $targetLabel...") }
        val result = TdLibManager.copyOrUploadToCloudChannel(
            localFile = localFile,
            fileName = fileName,
            isVideo = job.isVideo,
            sizeBytes = job.totalBytes.takeIf { it > 0L } ?: localFile?.length() ?: 0L,
            sourceChatId = job.telegramChatId,
            sourceMessageId = job.telegramMessageId,
            folderId = job.targetFolderId
        ) { uploaded, total ->
            val pct = if (total > 0L) (uploaded * 100f / total).coerceIn(0f, 100f) else 0f
            updateJob(job.id) {
                it.copy(
                    status = if (pct >= 99f) DownloadJobStatus.VERIFYING else DownloadJobStatus.RUNNING,
                    progressPercent = pct,
                    bytesDownloaded = uploaded,
                    totalBytes = total,
                    statusLine = if (pct >= 99f) "Verifying in $targetLabel..." else "Uploading · ${pct.toInt()}%"
                )
            }
            DownloadForegroundService.updateNotification(context)
        }

        result.onSuccess { (record, channelInfo) ->
            val shouldDelete = record.verified &&
                prefs.getRetentionPolicy() == LocalRetentionPolicy.AUTO_DELETE_AFTER_VERIFIED_UPLOAD
            val statusText = if (shouldDelete) {
                val removed = MediaStorage.deleteLocalCopy(context, job.contentUri, job.localFilePath)
                if (removed) "Saved to ${channelInfo.title} · local copy deleted"
                else "Saved to ${channelInfo.title} · local copy kept"
            } else {
                "Saved to ${channelInfo.title}"
            }
            if (localFile != null && localFile.absolutePath.contains("UploadStaging")) {
                localFile.delete()
            }
            // Attach Telegram post link back to matching completed download history item too
            _jobs.update { list ->
                list.map { existing ->
                    val matchesParent = existing.id != job.id &&
                        existing.status == DownloadJobStatus.COMPLETED &&
                        !existing.fileName.isNullOrBlank() &&
                        existing.fileName.equals(fileName, ignoreCase = true)
                    if (matchesParent) {
                        existing.copy(
                            telegramChatId = record.chatId,
                            telegramMessageId = record.messageId,
                            cloudChannelTitle = channelInfo.title
                        )
                    } else existing
                }
            }
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.COMPLETED,
                    progressPercent = 100f,
                    bytesPerSec = 0L,
                    telegramChatId = record.chatId,
                    telegramMessageId = record.messageId,
                    cloudChannelTitle = channelInfo.title,
                    completedAt = System.currentTimeMillis(),
                    statusLine = statusText
                )
            }
            _events.value = statusText
        }.onFailure { err ->
            if (localFile != null && localFile.absolutePath.contains("UploadStaging")) {
                localFile.delete()
            }
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    bytesPerSec = 0L,
                    errorMessage = err.message ?: "$targetLabel sync failed.",
                    statusLine = "Cloud sync failed (local copy kept)"
                )
            }
        }
    }

    private fun shouldEmitProgress(jobId: String, nowMs: Long, force: Boolean = false): Boolean {
        if (force) {
            lastEmitMs[jobId] = nowMs
            return true
        }
        val prev = lastEmitMs[jobId] ?: 0L
        return if (nowMs - prev >= 180L) {
            lastEmitMs[jobId] = nowMs
            true
        } else false
    }

    private fun updateJob(id: String, persist: Boolean = false, transform: (DownloadJob) -> DownloadJob) {
        _jobs.update { list -> list.map { if (it.id == id) transform(it) else it } }
        if (persist) {
            lastEmitMs.remove(id)
            persistHistory()
        }
    }

    private fun isOnWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun clearEvent() {
        _events.value = null
    }
}
