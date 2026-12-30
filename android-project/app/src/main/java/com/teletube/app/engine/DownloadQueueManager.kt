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

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var historyLoaded = false

    fun ensureContext(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (!historyLoaded) {
            historyLoaded = true
            val saved = TeleTubePreferences(ctx).getDownloadHistory()
            if (saved.isNotEmpty() && _jobs.value.isEmpty()) {
                _jobs.value = saved
            }
        }
    }

    private fun persistHistory(context: Context? = appContext) {
        val ctx = context ?: return
        TeleTubePreferences(ctx).saveDownloadHistory(_jobs.value)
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
        val maxConcurrent = prefs.getMaxConcurrentDownloads()

        if (prefs.getWifiOnlyDownloads() && !isOnWifi(context)) {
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
        updateJob(job.id) { it.copy(status = DownloadJobStatus.RUNNING, statusLine = "Starting download...") }
        val stagingDir = MediaStorage.createStagingDir(context)
        try {
            val request = DownloadEngine.buildJobRequest(job, stagingDir)
            DownloadEngine.executeRequest(context, request, job.id) { progress, etaSeconds, line ->
                val clean = line.lineSequence().lastOrNull()?.take(80).orEmpty()
                updateJob(job.id) {
                    it.copy(
                        status = DownloadJobStatus.RUNNING,
                        progressPercent = progress.coerceIn(0f, 100f),
                        etaSeconds = etaSeconds,
                        statusLine = clean.ifBlank { "${progress.toInt()}% downloaded" }
                    )
                }
                DownloadForegroundService.updateNotification(context)
            }

            val exportedFiles = MediaStorage.exportStagingFiles(context, stagingDir)
            if (exportedFiles.isEmpty()) {
                error("Download finished, but no output media file was found.")
            }

            val primary = exportedFiles.first()
            exportedFiles.forEach { exported ->
                val itemId = "local_${exported.fileName}"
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

        val result = TdLibManager.downloadFileToPath(fileId, target) { downloaded, total ->
            val now = System.currentTimeMillis()
            val dtSec = ((now - lastTimestamp) / 1000.0).coerceAtLeast(0.25)
            val speed = if (downloaded > lastBytes) ((downloaded - lastBytes) / dtSec).toLong() else 0L
            if (now - lastTimestamp >= 500L) {
                lastTimestamp = now
                lastBytes = downloaded
            }
            val pct = if (total > 0L) (downloaded * 100f / total).coerceIn(0f, 100f) else 0f
            val eta = if (speed > 0L && total > downloaded) (total - downloaded) / speed else -1L
            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.RUNNING,
                    progressPercent = pct,
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    bytesPerSec = if (speed > 0L) speed else it.bytesPerSec,
                    etaSeconds = eta,
                    statusLine = "Telegram · ${pct.toInt()}%"
                )
            }
            DownloadForegroundService.updateNotification(context)
        }

        result.onSuccess { file ->
            val exported = MediaStorage.exportStagingFiles(context, stagingDir)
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

    private fun updateJob(id: String, persist: Boolean = false, transform: (DownloadJob) -> DownloadJob) {
        _jobs.update { list -> list.map { if (it.id == id) transform(it) else it } }
        if (persist) persistHistory()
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
