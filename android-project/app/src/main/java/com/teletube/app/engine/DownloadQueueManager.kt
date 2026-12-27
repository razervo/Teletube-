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
import com.yausername.youtubedl_android.YoutubeDL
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
 * Shared in-process queue backing DownloadForegroundService so both YouTube/link conversions
 * and Telegram MP3/video downloads + Saved Messages uploads continue seamlessly in the background.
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

    fun ensureContext(context: Context) {
        appContext = context.applicationContext
    }

    fun enqueue(context: Context, job: DownloadJob) {
        ensureContext(context)
        _jobs.update { listOf(job) + it }
        DownloadForegroundService.startOrRefresh(context)
        pumpQueue(context)
    }

    fun enqueueAll(context: Context, newJobs: List<DownloadJob>) {
        if (newJobs.isEmpty()) return
        ensureContext(context)
        _jobs.update { newJobs + it }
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
        updateJob(jobId) { it.copy(status = DownloadJobStatus.PAUSED, statusLine = "Paused") }
    }

    fun resume(context: Context, jobId: String) {
        ensureContext(context)
        updateJob(jobId) { it.copy(status = DownloadJobStatus.QUEUED, statusLine = "Waiting in queue...", errorMessage = null) }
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
        updateJob(jobId) { it.copy(status = DownloadJobStatus.CANCELLED, statusLine = "Cancelled") }
    }

    fun retry(context: Context, jobId: String) {
        ensureContext(context)
        updateJob(jobId) {
            it.copy(
                status = DownloadJobStatus.QUEUED,
                progressPercent = 0f,
                errorMessage = null,
                statusLine = "Queued for retry..."
            )
        }
        DownloadForegroundService.startOrRefresh(context)
        pumpQueue(context)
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
            .takeLast(slots) // FIFO order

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
            YoutubeDL.getInstance().execute(request, job.id) { progress, etaSeconds, line ->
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

            exportedFiles.forEach { exported ->
                val itemId = "local_${exported.name}"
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

                // Optionally auto-upload to Saved Messages via TDLib
                if (prefs.getAutoUploadToSavedMessages() && TdLibManager.authState.value is TelegramAuthState.Ready) {
                    val uploadJob = DownloadJob(
                        id = "up_${System.currentTimeMillis()}_${exported.name.hashCode()}",
                        source = DownloadJobSource.TELEGRAM_UPLOAD,
                        title = exported.nameWithoutExtension,
                        urlOrRef = exported.absolutePath,
                        isVideo = exported.extension.equals("mp4", true),
                        targetFolderId = job.targetFolderId,
                        localFilePath = exported.absolutePath,
                        statusLine = "Queued for Saved Messages..."
                    )
                    _jobs.update { listOf(uploadJob) + it }
                }
            }

            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.COMPLETED,
                    progressPercent = 100f,
                    statusLine = "Saved to Downloads/TeleTube"
                )
            }
            _events.value = "Downloaded ${job.title}"
        } catch (t: Throwable) {
            if (_jobs.value.firstOrNull { it.id == job.id }?.status == DownloadJobStatus.CANCELLED) return
            if (_jobs.value.firstOrNull { it.id == job.id }?.status == DownloadJobStatus.PAUSED) return
            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    errorMessage = t.message ?: "Download failed.",
                    statusLine = "Failed"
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
            updateJob(job.id) { it.copy(status = DownloadJobStatus.FAILED, errorMessage = "Missing Telegram file ID.") }
            return
        }
        updateJob(job.id) { it.copy(status = DownloadJobStatus.RUNNING, statusLine = "Downloading from Telegram...") }

        val stagingDir = MediaStorage.createStagingDir(context)
        val ext = if (job.isVideo) "mp4" else "mp3"
        val safeName = job.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(90)
        val target = File(stagingDir, "$safeName.$ext")

        val result = TdLibManager.downloadFileToPath(fileId, target) { downloaded, total ->
            val pct = if (total > 0L) (downloaded * 100f / total).coerceIn(0f, 100f) else 0f
            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.RUNNING,
                    progressPercent = pct,
                    bytesDownloaded = downloaded,
                    totalBytes = total,
                    statusLine = "Telegram · ${pct.toInt()}%"
                )
            }
            DownloadForegroundService.updateNotification(context)
        }

        result.onSuccess { file ->
            val exported = MediaStorage.exportStagingFiles(context, stagingDir)
            val savedFile = exported.firstOrNull() ?: file
            val itemId = "local_${savedFile.name}"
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
            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.COMPLETED,
                    progressPercent = 100f,
                    statusLine = "Saved to Downloads/TeleTube"
                )
            }
            _events.value = "Saved ${job.title} from Telegram"
        }.onFailure { err ->
            if (_jobs.value.firstOrNull { it.id == job.id }?.status in setOf(DownloadJobStatus.CANCELLED, DownloadJobStatus.PAUSED)) return
            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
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
        val localFile = job.localFilePath?.let { File(it) }
        if (localFile == null || !localFile.exists()) {
            updateJob(job.id) { it.copy(status = DownloadJobStatus.FAILED, errorMessage = "Local file not found.") }
            return
        }

        updateJob(job.id) { it.copy(status = DownloadJobStatus.RUNNING, statusLine = "Uploading to Saved Messages...") }
        val result = TdLibManager.uploadToSavedMessages(
            localFile = localFile,
            isVideo = job.isVideo,
            folderId = job.targetFolderId
        ) { uploaded, total ->
            val pct = if (total > 0L) (uploaded * 100f / total).coerceIn(0f, 100f) else 0f
            updateJob(job.id) {
                it.copy(
                    status = if (pct >= 99f) DownloadJobStatus.VERIFYING else DownloadJobStatus.RUNNING,
                    progressPercent = pct,
                    bytesDownloaded = uploaded,
                    totalBytes = total,
                    statusLine = if (pct >= 99f) "Verifying upload..." else "Uploading · ${pct.toInt()}%"
                )
            }
            DownloadForegroundService.updateNotification(context)
        }

        result.onSuccess { record ->
            val shouldDelete = record.verified &&
                prefs.getRetentionPolicy() == LocalRetentionPolicy.AUTO_DELETE_AFTER_VERIFIED_UPLOAD
            val statusText = if (shouldDelete && localFile.delete()) {
                "Verified in Saved Messages · local copy deleted"
            } else {
                "Verified in Saved Messages · local copy kept"
            }
            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.COMPLETED,
                    progressPercent = 100f,
                    statusLine = statusText
                )
            }
            _events.value = statusText
        }.onFailure { err ->
            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    errorMessage = err.message ?: "Saved Messages upload failed.",
                    statusLine = "Upload failed (local copy kept)"
                )
            }
        }
    }

    private fun updateJob(id: String, transform: (DownloadJob) -> DownloadJob) {
        _jobs.update { list -> list.map { if (it.id == id) transform(it) else it } }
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
