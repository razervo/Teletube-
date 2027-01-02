package com.teletube.app.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobSource
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.EncryptionMode
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.LocalRetentionPolicy
import com.teletube.app.model.TelegramAuthState
import com.teletube.app.model.TransferPhase
import com.teletube.app.model.TransferTelemetry
import com.teletube.app.storage.CloudEncryptionManager
import com.teletube.app.storage.FileSplitter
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
 * Dual-lane high-speed transfer engine backing DownloadForegroundService and DownloadsScreen:
 * - Separate parallel download lane (up to 4 Wi-Fi / 2 cellular) and Telegram upload lane
 *   (up to 3 Wi-Fi / 2 cellular) so uploads never stall waiting behind downloads.
 * - Immediate upload dispatch as soon as any track finishes saving.
 * - Automatic priority boosting: lowers background streaming prefetch priority during bulk transfers.
 * - Real-time ~100ms progress emission with responsive EMA MB/s and honest phase labels.
 */
object DownloadQueueManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runningDownloads = ConcurrentHashMap<String, Job>()
    private val runningUploads = ConcurrentHashMap<String, Job>()

    private val _jobs = MutableStateFlow<List<DownloadJob>>(emptyList())
    val jobs: StateFlow<List<DownloadJob>> = _jobs.asStateFlow()

    private val _telemetry = MutableStateFlow(TransferTelemetry())
    val telemetry: StateFlow<TransferTelemetry> = _telemetry.asStateFlow()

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
                    refreshTelemetry()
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

    private fun refreshTelemetry() {
        val current = _jobs.value
        var dlCount = 0
        var upCount = 0
        var dlSpeed = 0L
        var upSpeed = 0L

        current.forEach { j ->
            val isActive = j.status == DownloadJobStatus.RUNNING || j.status == DownloadJobStatus.VERIFYING
            if (!isActive) return@forEach
            if (j.source == DownloadJobSource.TELEGRAM_UPLOAD) {
                upCount++
                upSpeed += j.bytesPerSec.coerceAtLeast(0L)
            } else {
                dlCount++
                dlSpeed += j.bytesPerSec.coerceAtLeast(0L)
            }
        }

        val boost = (dlCount + upCount) > 0
        TdLibManager.setBackgroundPrefetchPriority(boost)
        _telemetry.value = TransferTelemetry(
            activeDownloadCount = dlCount,
            activeUploadCount = upCount,
            downloadBytesPerSec = dlSpeed,
            uploadBytesPerSec = upSpeed,
            autoBoostActive = boost
        )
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

    /**
     * Keeps the Downloads tab genuinely synced with real local drive + Telegram Cloud files:
     * - Automatically prunes completed jobs whose underlying file no longer exists on either drive.
     * - Updates live sync labels (Device + Cloud, Device Only, Cloud Only) for matching items.
     */
    fun reconcileWithLibrary(existingItems: List<LibraryEntry.MediaFile>) {
        val byName = existingItems.associateBy { it.name.lowercase() }
        val byId = existingItems.associateBy { it.id }
        var changed = false
        _jobs.update { list ->
            val next = list.mapNotNull { job ->
                val isTerminalComplete = job.status == DownloadJobStatus.COMPLETED
                if (!isTerminalComplete) return@mapNotNull job

                val matched = job.fileName?.lowercase()?.let { byName[it] }
                    ?: byId[job.id]
                    ?: existingItems.firstOrNull {
                        it.name.substringBeforeLast('.').equals(job.title, ignoreCase = true)
                    }

                if (matched == null) {
                    changed = true
                    return@mapNotNull null
                }

                val hasCloud = matched.telegramRecord != null
                val hasLocal = !matched.isCloudOnly
                val syncedLine = when {
                    hasLocal && hasCloud -> "Synced · Device + Cloud"
                    hasCloud -> "Cloud Only · TeleTube Cloud"
                    else -> "Device Only · ${matched.displayPath ?: "Local"}"
                }
                if (job.statusLine != syncedLine || job.fileName != matched.name) {
                    changed = true
                    job.copy(
                        fileName = matched.name,
                        displayPath = matched.displayPath,
                        totalBytes = if (matched.sizeBytes > 0L) matched.sizeBytes else job.totalBytes,
                        statusLine = syncedLine
                    )
                } else job
            }
            next
        }
        if (changed) {
            persistHistory()
        }
    }

    fun enqueue(context: Context, job: DownloadJob) {
        ensureContext(context)
        _jobs.update { listOf(job) + it }
        refreshTelemetry()
        persistHistory(context)
        DownloadForegroundService.startOrRefresh(context)
        pumpQueue(context)
    }

    fun enqueueAll(context: Context, newJobs: List<DownloadJob>) {
        if (newJobs.isEmpty()) return
        ensureContext(context)
        // Preserve queue order so Track 01 starts before Track 02
        _jobs.update { newJobs.reversed() + it }
        refreshTelemetry()
        persistHistory(context)
        DownloadForegroundService.startOrRefresh(context)
        pumpQueue(context)
    }

    fun pause(jobId: String) {
        val job = _jobs.value.firstOrNull { it.id == jobId } ?: return
        runningDownloads.remove(jobId)?.cancel()
        runningUploads.remove(jobId)?.cancel()
        when (job.source) {
            DownloadJobSource.YOUTUBE_LINK -> DownloadEngine.cancel(jobId)
            DownloadJobSource.TORRENT_MAGNET -> TorrentEngine.cancel(jobId)
            DownloadJobSource.TELEGRAM_MEDIA -> job.telegramFileId?.let { TdLibManager.cancelDownload(it) }
            DownloadJobSource.TELEGRAM_UPLOAD -> TdLibManager.cancelActiveUpload(jobId)
        }
        updateJob(jobId, persist = true) {
            it.copy(
                status = DownloadJobStatus.PAUSED,
                phase = TransferPhase.QUEUED,
                bytesPerSec = 0L,
                statusLine = "Paused"
            )
        }
    }

    fun resume(context: Context, jobId: String) {
        ensureContext(context)
        updateJob(jobId, persist = true) {
            it.copy(
                status = DownloadJobStatus.QUEUED,
                phase = TransferPhase.QUEUED,
                statusLine = "Waiting in queue...",
                errorMessage = null
            )
        }
        DownloadForegroundService.startOrRefresh(context)
        pumpQueue(context)
    }

    fun cancel(jobId: String) {
        val job = _jobs.value.firstOrNull { it.id == jobId } ?: return
        runningDownloads.remove(jobId)?.cancel()
        runningUploads.remove(jobId)?.cancel()
        when (job.source) {
            DownloadJobSource.YOUTUBE_LINK -> DownloadEngine.cancel(jobId)
            DownloadJobSource.TORRENT_MAGNET -> TorrentEngine.cancel(jobId)
            DownloadJobSource.TELEGRAM_MEDIA -> job.telegramFileId?.let { TdLibManager.cancelDownload(it) }
            DownloadJobSource.TELEGRAM_UPLOAD -> TdLibManager.cancelActiveUpload(jobId)
        }
        updateJob(jobId, persist = true) {
            it.copy(
                status = DownloadJobStatus.CANCELLED,
                phase = TransferPhase.FAILED,
                bytesPerSec = 0L,
                statusLine = "Cancelled"
            )
        }
    }

    fun retry(context: Context, jobId: String) {
        ensureContext(context)
        updateJob(jobId, persist = true) {
            it.copy(
                status = DownloadJobStatus.QUEUED,
                phase = TransferPhase.QUEUED,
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

    fun retryAllFailed(context: Context) {
        ensureContext(context)
        var changed = false
        _jobs.update { list ->
            list.map { job ->
                if (job.status == DownloadJobStatus.FAILED) {
                    changed = true
                    job.copy(
                        status = DownloadJobStatus.QUEUED,
                        phase = TransferPhase.QUEUED,
                        progressPercent = 0f,
                        bytesDownloaded = 0L,
                        bytesPerSec = 0L,
                        etaSeconds = -1L,
                        errorMessage = null,
                        statusLine = "Queued for retry..."
                    )
                } else job
            }
        }
        if (changed) {
            refreshTelemetry()
            persistHistory(context)
            DownloadForegroundService.startOrRefresh(context)
            pumpQueue(context)
        }
    }

    fun removeJob(jobId: String) {
        runningDownloads.remove(jobId)?.cancel()
        runningUploads.remove(jobId)?.cancel()
        _jobs.update { list -> list.filterNot { it.id == jobId } }
        refreshTelemetry()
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
        refreshTelemetry()
        persistHistory()
    }

    fun hasActiveWork(): Boolean = _jobs.value.any {
        it.status == DownloadJobStatus.QUEUED ||
            it.status == DownloadJobStatus.RUNNING ||
            it.status == DownloadJobStatus.VERIFYING
    }

    @Synchronized
    private fun pumpQueue(context: Context) {
        val prefs = TeleTubePreferences(context)
        val configuredMax = prefs.getMaxConcurrentDownloads().coerceIn(1, 4)
        val onWifi = isOnWifi(context)
        val maxDownloads = if (onWifi) configuredMax else configuredMax.coerceAtMost(2)
        val maxUploads = if (onWifi) 3 else 2

        if (prefs.getWifiOnlyDownloads() && !onWifi) {
            _jobs.value
                .filter { it.status == DownloadJobStatus.QUEUED }
                .forEach { queued ->
                    updateJob(queued.id) { it.copy(statusLine = "Waiting for Wi-Fi...") }
                }
            return
        }

        val queuedJobs = _jobs.value.filter { it.status == DownloadJobStatus.QUEUED }

        // Lane 1: Downloads (YouTube / Catalog / Telegram media)
        val dlSlots = (maxDownloads - runningDownloads.size).coerceAtLeast(0)
        if (dlSlots > 0) {
            queuedJobs
                .filter { it.source != DownloadJobSource.TELEGRAM_UPLOAD && !runningDownloads.containsKey(it.id) }
                .takeLast(dlSlots)
                .forEach { job ->
                    val coroutine = scope.launch {
                        try {
                            when (job.source) {
                                DownloadJobSource.YOUTUBE_LINK -> executeYoutubeJob(context, prefs, job)
                                DownloadJobSource.TORRENT_MAGNET -> executeTorrentJob(context, prefs, job)
                                DownloadJobSource.TELEGRAM_MEDIA -> executeTelegramDownloadJob(context, prefs, job)
                                DownloadJobSource.TELEGRAM_UPLOAD -> Unit
                            }
                        } finally {
                            runningDownloads.remove(job.id)
                            refreshTelemetry()
                            DownloadForegroundService.startOrRefresh(context)
                            pumpQueue(context)
                        }
                    }
                    runningDownloads[job.id] = coroutine
                }
        }

        // Lane 2: Independent Telegram Cloud uploads (never stalled behind downloads!)
        val upSlots = (maxUploads - runningUploads.size).coerceAtLeast(0)
        if (upSlots > 0) {
            queuedJobs
                .filter { it.source == DownloadJobSource.TELEGRAM_UPLOAD && !runningUploads.containsKey(it.id) }
                .takeLast(upSlots)
                .forEach { job ->
                    val coroutine = scope.launch {
                        try {
                            executeTelegramUploadJob(context, prefs, job)
                        } finally {
                            runningUploads.remove(job.id)
                            refreshTelemetry()
                            DownloadForegroundService.startOrRefresh(context)
                            pumpQueue(context)
                        }
                    }
                    runningUploads[job.id] = coroutine
                }
        }

        refreshTelemetry()
    }

    private suspend fun executeYoutubeJob(
        context: Context,
        prefs: TeleTubePreferences,
        job: DownloadJob
    ) {
        var resolvedTargetUrl: String? = null
        val catalogTrack = job.spotifyTrack

        // For catalog / album / discography tracks, check Telegram Cloud first, then pick exact duration-matched official YouTube audio
        if (catalogTrack != null && (!job.urlOrRef.startsWith("http") || job.urlOrRef.contains("open.spotify.com", true))) {
            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.RUNNING,
                    phase = TransferPhase.MATCHING,
                    statusLine = "Matching cleanest source…"
                )
            }
            val targetDurationSec = catalogTrack.durationMs?.takeIf { it > 0L }?.let { it / 1000L }

            if (!job.isVideo && TdLibManager.authState.value is TelegramAuthState.Ready) {
                val tgHit = TdLibManager.findBestTelegramMatch(catalogTrack.artist, catalogTrack.title, targetDurationSec)
                if (tgHit != null) {
                    val numberPrefix = job.playlistIndex?.takeIf { it > 0 }?.let { idx ->
                        val pad = if ((job.playlistTotal ?: 0) >= 100) 3 else 2
                        "${idx.toString().padStart(pad, '0')} - "
                    }.orEmpty()
                    val safeTrackName = catalogTrack.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(100)
                    val tgMappedJob = job.copy(
                        source = DownloadJobSource.TELEGRAM_MEDIA,
                        telegramChatId = tgHit.chatId,
                        telegramMessageId = tgHit.messageId,
                        telegramFileId = tgHit.fileId,
                        fileName = "$numberPrefix$safeTrackName.${tgHit.extension.ifBlank { "mp3" }}",
                        totalBytes = tgHit.sizeBytes,
                        mimeType = tgHit.mimeType,
                        statusLine = "Matched in Telegram · Connecting…"
                    )
                    executeTelegramDownloadJob(context, prefs, tgMappedJob)
                    return
                }
            }

            resolvedTargetUrl = DownloadEngine.resolveBestYoutubeMatch(catalogTrack, job.isVideo)
                .getOrNull()?.url
        }

        updateJob(job.id) {
            it.copy(
                status = DownloadJobStatus.RUNNING,
                phase = TransferPhase.CONNECTING,
                statusLine = "Connecting…"
            )
        }
        val stagingDir = MediaStorage.createStagingDir(context)
        var lastPct = 0f
        var lastEta = -1L
        var lastBytes = 0L
        var lastTotal = job.totalBytes
        var lastSpeed = 0L
        var lastPhaseLine = "Connecting…"
        var lastPhase = TransferPhase.CONNECTING
        var lastSampleTime = System.currentTimeMillis()
        var lastSampleBytes = 0L
        val directHttpTarget = (resolvedTargetUrl ?: job.urlOrRef).trim()
        val isDirectHttpAudio = directHttpTarget.startsWith("http") && (
            directHttpTarget.contains("jamendo.com", ignoreCase = true) ||
                directHttpTarget.contains("archive.org/download/", ignoreCase = true) ||
                directHttpTarget.substringBefore('?').lowercase().let { clean ->
                    clean.endsWith(".mp3") || clean.endsWith(".m4a") || clean.endsWith(".ogg") || clean.endsWith(".flac")
                }
            )
        try {
            if (isDirectHttpAudio) {
                val urlExt = directHttpTarget.substringBefore('?').substringAfterLast('.', "mp3").lowercase()
                    .takeIf { it in setOf("mp3", "m4a", "ogg", "flac") } ?: "mp3"
                val safeTitle = job.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(110)
                val outFile = File(stagingDir, "$safeTitle.$urlExt")
                DownloadEngine.downloadDirectHttpAudio(directHttpTarget, outFile) { snap ->
                    val now = System.currentTimeMillis()
                    lastPct = snap.percent
                    lastBytes = snap.bytesDownloaded
                    lastTotal = snap.totalBytes
                    lastSpeed = snap.bytesPerSec
                    lastEta = snap.etaSeconds
                    lastPhaseLine = snap.phaseLine
                    lastPhase = if (lastPct >= 99f) TransferPhase.COPYING else TransferPhase.TRANSFERRING
                    if (shouldEmitProgress(job.id, now, force = lastPct >= 99f)) {
                        updateJob(job.id) {
                            it.copy(
                                status = DownloadJobStatus.RUNNING,
                                phase = lastPhase,
                                progressPercent = lastPct,
                                bytesDownloaded = lastBytes,
                                totalBytes = lastTotal,
                                bytesPerSec = lastSpeed,
                                etaSeconds = lastEta,
                                statusLine = lastPhaseLine
                            )
                        }
                        DownloadForegroundService.updateNotification(context, force = lastPct >= 99f)
                    }
                }.getOrThrow()
            } else {
                val request = DownloadEngine.buildJobRequest(job, stagingDir, overrideTargetUrl = resolvedTargetUrl)
                DownloadEngine.executeRequest(
                    context = context,
                    request = request,
                    processId = job.id,
                    fallbackRequestProvider = {
                        DownloadEngine.buildJobRequest(
                            job = job,
                            outputDir = stagingDir,
                            overrideTargetUrl = resolvedTargetUrl,
                            useFallbackProfile = true
                        )
                    }
                ) { progress, etaSeconds, line ->
                    val snap = DownloadEngine.parseProgressLine(
                        line,
                        progress.coerceAtLeast(lastPct),
                        if (etaSeconds >= 0L) etaSeconds else lastEta
                    )
                    val now = System.currentTimeMillis()
                    if (snap != null) {
                        lastPct = snap.percent.coerceAtLeast(lastPct)
                        if (snap.bytesDownloaded > 0L) lastBytes = snap.bytesDownloaded
                        if (snap.totalBytes > 0L) lastTotal = snap.totalBytes
                        if (snap.bytesPerSec > 0L) {
                            lastSpeed = if (lastSpeed == 0L) snap.bytesPerSec
                            else ((lastSpeed * 55 + snap.bytesPerSec * 45) / 100)
                            lastSampleTime = now
                            lastSampleBytes = lastBytes
                        } else if (lastBytes > lastSampleBytes && now - lastSampleTime >= 180L) {
                            val dt = (now - lastSampleTime).coerceAtLeast(1L)
                            val instant = ((lastBytes - lastSampleBytes) * 1000L / dt).coerceAtLeast(0L)
                            lastSpeed = if (lastSpeed == 0L) instant else ((lastSpeed * 55 + instant * 45) / 100)
                            lastSampleTime = now
                            lastSampleBytes = lastBytes
                        }
                        if (snap.etaSeconds >= 0L) lastEta = snap.etaSeconds
                        lastPhaseLine = snap.phaseLine
                        lastPhase = when {
                            lastPhaseLine.startsWith("Converting") || lastPhaseLine.startsWith("Merging") || lastPhaseLine.startsWith("Tagging") -> TransferPhase.COPYING
                            lastBytes > 0L || lastPct > 0.2f -> TransferPhase.TRANSFERRING
                            else -> TransferPhase.CONNECTING
                        }
                    } else if (progress > 0f) {
                        lastPct = progress.coerceIn(0f, 100f).coerceAtLeast(lastPct)
                        if (etaSeconds >= 0L) lastEta = etaSeconds
                        lastPhaseLine = "Downloading · ${lastPct.toInt()}%"
                        lastPhase = TransferPhase.TRANSFERRING
                    }
                    val isCritical = lastPct >= 99f || lastPhase == TransferPhase.COPYING
                    if (shouldEmitProgress(job.id, now, force = isCritical)) {
                        updateJob(job.id) {
                            it.copy(
                                status = DownloadJobStatus.RUNNING,
                                phase = lastPhase,
                                progressPercent = lastPct,
                                bytesDownloaded = lastBytes,
                                totalBytes = lastTotal,
                                bytesPerSec = lastSpeed,
                                etaSeconds = lastEta,
                                statusLine = lastPhaseLine
                            )
                        }
                        DownloadForegroundService.updateNotification(context, force = isCritical)
                    }
                }
            }

            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.RUNNING,
                    phase = TransferPhase.COPYING,
                    progressPercent = 99f,
                    bytesPerSec = 0L,
                    statusLine = "Saving to library…"
                )
            }

            val exportedFiles = MediaStorage.exportStagingFiles(context, stagingDir, job.subfolderName)
            if (exportedFiles.isEmpty()) {
                error("Download finished, but no output media file was found.")
            }

            val primary = exportedFiles.first()
            val queuedUploads = mutableListOf<DownloadJob>()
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
                    val directStageSource = stagingDir.walkTopDown()
                        .firstOrNull { it.isFile && it.length() == exported.sizeBytes }
                    val tempUploadFile = (directStageSource?.let {
                        MediaStorage.stageFileForUpload(context, it, exported.fileName)
                    }) ?: MediaStorage.materializeToTempFile(context, exported)
                    if (tempUploadFile != null) {
                        queuedUploads += DownloadJob(
                            id = "up_${System.currentTimeMillis()}_${exported.fileName.hashCode()}",
                            source = DownloadJobSource.TELEGRAM_UPLOAD,
                            title = exported.fileName.substringBeforeLast('.'),
                            urlOrRef = exported.displayPath,
                            isVideo = exported.fileName.endsWith(".mp4", true),
                            targetFolderId = job.targetFolderId,
                            subfolderName = job.subfolderName,
                            artistName = job.artistName,
                            albumName = job.albumName,
                            releaseYear = job.releaseYear,
                            batchId = job.batchId,
                            batchTitle = job.batchTitle,
                            cloudChannelTitle = prefs.getCloudChannelTitle(),
                            localFilePath = tempUploadFile.absolutePath,
                            contentUri = exported.contentUri.toString(),
                            displayPath = exported.displayPath,
                            mimeType = exported.mimeType,
                            fileName = exported.fileName,
                            thumbnailUrl = job.thumbnailUrl,
                            totalBytes = exported.sizeBytes,
                            phase = TransferPhase.QUEUED,
                            encryptionMode = if (prefs.getEncryptionDefaultEnabled() && !prefs.getEncryptionPassphrase().isNullOrBlank()) {
                                EncryptionMode.AES_256_GCM
                            } else {
                                job.encryptionMode
                            },
                            statusLine = "Queued for ${prefs.getCloudChannelTitle()}..."
                        )
                    }
                }
            }

            if (queuedUploads.isNotEmpty()) {
                _jobs.update { queuedUploads + it }
                // Dispatch upload lane immediately without waiting for download coroutine teardown!
                pumpQueue(context)
            }

            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.COMPLETED,
                    phase = TransferPhase.DONE,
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
            _events.value = "Saved ${primary.fileName}"
        } catch (t: Throwable) {
            if (_jobs.value.firstOrNull { it.id == job.id }?.status in setOf(DownloadJobStatus.CANCELLED, DownloadJobStatus.PAUSED)) return
            val info = DownloadEngine.classifyError(t)
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    phase = TransferPhase.FAILED,
                    bytesPerSec = 0L,
                    errorMessage = if (info.likelyOutdated) {
                        "YouTube player changed — tap Update Engine in Settings and retry."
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

    private suspend fun executeTorrentJob(
        context: Context,
        prefs: TeleTubePreferences,
        job: DownloadJob
    ) {
        val stagingDir = MediaStorage.createStagingDir(context)
        try {
            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.RUNNING,
                    phase = TransferPhase.CONNECTING,
                    statusLine = "Connecting torrent peers via DHT…"
                )
            }
            var lastSpeed = 0L
            val result = TorrentEngine.downloadTorrentWithAria2(
                context = context,
                jobId = job.id,
                magnetOrTorrentPath = job.urlOrRef,
                stagingDir = stagingDir,
                selectedFileIndices = job.selectedFileIndices
            ) { snap ->
                val now = System.currentTimeMillis()
                lastSpeed = if (snap.bytesPerSec > 0L) snap.bytesPerSec else lastSpeed
                val isCritical = snap.percent >= 99f
                if (shouldEmitProgress(job.id, now, force = isCritical)) {
                    updateJob(job.id) {
                        it.copy(
                            status = DownloadJobStatus.RUNNING,
                            phase = TransferPhase.TRANSFERRING,
                            progressPercent = snap.percent,
                            bytesDownloaded = snap.bytesDownloaded.coerceAtLeast(it.bytesDownloaded),
                            totalBytes = snap.totalBytes.coerceAtLeast(it.totalBytes),
                            bytesPerSec = lastSpeed,
                            etaSeconds = snap.etaSeconds,
                            statusLine = snap.phaseLine
                        )
                    }
                    DownloadForegroundService.updateNotification(context, force = isCritical)
                }
            }
            if (result.isFailure) {
                if (_jobs.value.firstOrNull { it.id == job.id }?.status in setOf(DownloadJobStatus.CANCELLED, DownloadJobStatus.PAUSED)) return
                throw result.exceptionOrNull() ?: IllegalStateException("Torrent download failed.")
            }

            updateJob(job.id) {
                it.copy(
                    status = DownloadJobStatus.RUNNING,
                    phase = TransferPhase.COPYING,
                    progressPercent = 99f,
                    bytesPerSec = 0L,
                    statusLine = "Exporting media to Library…"
                )
            }

            val exportedFiles = MediaStorage.exportStagingFiles(context, stagingDir, job.subfolderName)
            if (exportedFiles.isEmpty()) {
                error("Torrent finished, but no supported audio or video files were found in the selection.")
            }

            val primary = exportedFiles.first()
            val queuedUploads = mutableListOf<DownloadJob>()
            exportedFiles.forEach { exported ->
                val itemId = "local_${exported.fileName}"
                if (!job.targetFolderId.isNullOrBlank()) {
                    prefs.setItemFolder(itemId, job.targetFolderId)
                }
                if ((prefs.getAutoUploadToSavedMessages() || !job.cloudChannelTitle.isNullOrBlank()) && TdLibManager.authState.value is TelegramAuthState.Ready) {
                    val directStageSource = stagingDir.walkTopDown()
                        .firstOrNull { it.isFile && it.length() == exported.sizeBytes }
                    val tempUploadFile = (directStageSource?.let {
                        MediaStorage.stageFileForUpload(context, it, exported.fileName)
                    }) ?: MediaStorage.materializeToTempFile(context, exported)
                    if (tempUploadFile != null) {
                        queuedUploads += DownloadJob(
                            id = "up_${System.currentTimeMillis()}_${exported.fileName.hashCode()}",
                            source = DownloadJobSource.TELEGRAM_UPLOAD,
                            title = exported.fileName.substringBeforeLast('.'),
                            urlOrRef = exported.displayPath,
                            isVideo = exported.mimeType.startsWith("video/"),
                            targetFolderId = job.targetFolderId,
                            subfolderName = job.subfolderName,
                            cloudChannelTitle = prefs.getCloudChannelTitle(),
                            localFilePath = tempUploadFile.absolutePath,
                            contentUri = exported.contentUri.toString(),
                            displayPath = exported.displayPath,
                            mimeType = exported.mimeType,
                            fileName = exported.fileName,
                            totalBytes = exported.sizeBytes,
                            phase = TransferPhase.QUEUED,
                            statusLine = "Queued for ${prefs.getCloudChannelTitle()}..."
                        )
                    }
                }
            }

            if (queuedUploads.isNotEmpty()) {
                _jobs.update { queuedUploads + it }
                pumpQueue(context)
            }

            val totalExportedBytes = exportedFiles.sumOf { it.sizeBytes }
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.COMPLETED,
                    phase = TransferPhase.DONE,
                    progressPercent = 100f,
                    totalBytes = totalExportedBytes,
                    bytesDownloaded = totalExportedBytes,
                    bytesPerSec = 0L,
                    etaSeconds = 0L,
                    contentUri = primary.contentUri.toString(),
                    localFilePath = primary.localFile?.absolutePath,
                    displayPath = primary.displayPath,
                    mimeType = primary.mimeType,
                    fileName = primary.fileName,
                    completedAt = System.currentTimeMillis(),
                    statusLine = if (exportedFiles.size > 1) {
                        "Saved ${exportedFiles.size} media files"
                    } else {
                        "Saved to ${primary.displayPath}"
                    }
                )
            }
            _events.value = if (exportedFiles.size > 1) {
                "Imported ${exportedFiles.size} files from torrent"
            } else {
                "Saved ${primary.fileName}"
            }
        } catch (t: Throwable) {
            if (_jobs.value.firstOrNull { it.id == job.id }?.status in setOf(DownloadJobStatus.CANCELLED, DownloadJobStatus.PAUSED)) return
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    phase = TransferPhase.FAILED,
                    bytesPerSec = 0L,
                    errorMessage = t.message?.takeIf { m -> m.isNotBlank() } ?: "Torrent download failed.",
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
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    phase = TransferPhase.FAILED,
                    errorMessage = "Missing Telegram file ID."
                )
            }
            return
        }
        updateJob(job.id) {
            it.copy(
                status = DownloadJobStatus.RUNNING,
                phase = TransferPhase.CONNECTING,
                statusLine = "Connecting to Telegram..."
            )
        }

        val stagingDir = MediaStorage.createStagingDir(context)
        val ext = job.fileName?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() }
            ?: if (job.isVideo) "mp4" else "mp3"
        val baseTitle = job.fileName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: job.title
        val safeName = baseTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(100).ifBlank { "telegram_media" }
        val target = File(stagingDir, "$safeName.$ext")
        var lastTimestamp = System.currentTimeMillis()
        var lastBytes = 0L
        var smoothedSpeed = 0L

        val result = TdLibManager.downloadFileToPath(
            fileId = fileId,
            destinationFile = target,
            onCopying = { copied, total ->
                val pct = if (total > 0L) (95f + (copied * 5f / total)).coerceIn(95f, 100f) else 98f
                updateJob(job.id) {
                    it.copy(
                        status = DownloadJobStatus.RUNNING,
                        phase = TransferPhase.COPYING,
                        progressPercent = pct,
                        bytesPerSec = 0L,
                        etaSeconds = 0L,
                        statusLine = "Saving file…"
                    )
                }
            }
        ) { downloaded, total ->
            val now = System.currentTimeMillis()
            val dtMs = now - lastTimestamp
            if (dtMs >= 180L && downloaded > lastBytes) {
                val instantSpeed = ((downloaded - lastBytes) * 1000L / dtMs.coerceAtLeast(1L)).coerceAtLeast(0L)
                smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed else ((smoothedSpeed * 55 + instantSpeed * 45) / 100)
                lastTimestamp = now
                lastBytes = downloaded
            }
            val pct = if (total > 0L) (downloaded * 95f / total).coerceIn(0f, 95f) else 0f
            val eta = if (smoothedSpeed > 0L && total > downloaded) (total - downloaded) / smoothedSpeed else -1L
            val isComplete = total > 0L && downloaded >= total
            if (shouldEmitProgress(job.id, now, force = isComplete)) {
                updateJob(job.id) {
                    it.copy(
                        status = DownloadJobStatus.RUNNING,
                        phase = if (downloaded > 0L) TransferPhase.TRANSFERRING else TransferPhase.CONNECTING,
                        progressPercent = pct,
                        bytesDownloaded = downloaded,
                        totalBytes = total,
                        bytesPerSec = smoothedSpeed,
                        etaSeconds = eta,
                        statusLine = if (downloaded > 0L) "Telegram · ${(downloaded * 100L / total.coerceAtLeast(1L)).coerceIn(0, 100)}%" else "Connecting to Telegram…"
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
            val size = primary?.sizeBytes ?: file.length()
            if (prefs.getAutoUploadToSavedMessages() && TdLibManager.authState.value is TelegramAuthState.Ready) {
                val tempUploadFile = MediaStorage.stageFileForUpload(context, file, fileName)
                    ?: primary?.let { MediaStorage.materializeToTempFile(context, it) }
                val uploadJob = DownloadJob(
                    id = "up_${System.currentTimeMillis()}_${fileName.hashCode()}",
                    source = DownloadJobSource.TELEGRAM_UPLOAD,
                    title = fileName.substringBeforeLast('.'),
                    urlOrRef = displayPath,
                    isVideo = job.isVideo,
                    targetFolderId = job.targetFolderId,
                    subfolderName = job.subfolderName,
                    artistName = job.artistName,
                    albumName = job.albumName,
                    releaseYear = job.releaseYear,
                    batchId = job.batchId,
                    batchTitle = job.batchTitle,
                    telegramChatId = job.telegramChatId,
                    telegramMessageId = job.telegramMessageId,
                    cloudChannelTitle = prefs.getCloudChannelTitle(),
                    localFilePath = tempUploadFile?.absolutePath,
                    contentUri = primary?.contentUri?.toString(),
                    displayPath = displayPath,
                    mimeType = primary?.mimeType ?: MediaStorage.mimeTypeFor(ext),
                    fileName = fileName,
                    thumbnailUrl = job.thumbnailUrl,
                    totalBytes = size,
                    phase = TransferPhase.QUEUED,
                    statusLine = "Syncing to ${prefs.getCloudChannelTitle()}..."
                )
                _jobs.update { listOf(uploadJob) + it }
                // Dispatch upload lane immediately!
                pumpQueue(context)
            }
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.COMPLETED,
                    phase = TransferPhase.DONE,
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
            _events.value = "Saved $fileName"
        }.onFailure { err ->
            if (_jobs.value.firstOrNull { it.id == job.id }?.status in setOf(DownloadJobStatus.CANCELLED, DownloadJobStatus.PAUSED)) return
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    phase = TransferPhase.FAILED,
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
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    phase = TransferPhase.FAILED,
                    errorMessage = "Local file not found for cloud sync."
                )
            }
            return
        }

        updateJob(job.id) {
            it.copy(
                status = DownloadJobStatus.RUNNING,
                phase = TransferPhase.CONNECTING,
                statusLine = "Boosted upload to $targetLabel…"
            )
        }
        var lastSampleTime = System.currentTimeMillis()
        var lastBytes = 0L
        var smoothedSpeed = 0L
        var uploadFile = localFile
        var uploadFileName = fileName
        var tempEncryptedFile: File? = null
        val tempSplitDir = File(context.cacheDir, "split_staging/${job.id}")

        if (uploadFile != null && job.encryptionMode == EncryptionMode.AES_256_GCM) {
            val passphrase = prefs.getEncryptionPassphrase()
            if (!passphrase.isNullOrBlank()) {
                updateJob(job.id) {
                    it.copy(statusLine = "Encrypting with AES-256-GCM…")
                }
                val encDir = File(context.cacheDir, "decrypt_staging").apply { mkdirs() }
                val encTarget = File(encDir, "${uploadFile.name}.ttenc")
                val encRes = CloudEncryptionManager.encryptFile(uploadFile, encTarget, passphrase)
                if (encRes.isSuccess) {
                    tempEncryptedFile = encTarget
                    uploadFile = encTarget
                    uploadFileName = "$fileName.ttenc"
                }
            }
        }

        if (uploadFile != null && prefs.getAutoSplitEnabled() && FileSplitter.needsSplitting(uploadFile)) {
            updateJob(job.id) {
                it.copy(statusLine = "Splitting into 1.9 GiB parts…")
            }
            val splitRes = runCatching {
                FileSplitter.splitFile(
                    source = uploadFile,
                    outputDir = tempSplitDir,
                    encrypted = job.encryptionMode == EncryptionMode.AES_256_GCM
                ) { partIdx, partCount, _ ->
                    updateJob(job.id) {
                        it.copy(
                            splitPartIndex = partIdx,
                            splitPartCount = partCount,
                            statusLine = "Splitting part $partIdx of $partCount…"
                        )
                    }
                }
            }.getOrNull()
            if (splitRes != null && splitRes.second.size > 1) {
                val (manifest, parts) = splitRes
                parts.forEachIndexed { idx, partFile ->
                    updateJob(job.id) {
                        it.copy(
                            splitPartIndex = idx + 1,
                            splitPartCount = parts.size,
                            statusLine = "Uploading part ${idx + 1} of ${parts.size} to $targetLabel…"
                        )
                    }
                    TdLibManager.copyOrUploadToCloudChannel(
                        localFile = partFile,
                        fileName = "$uploadFileName.part${(idx + 1).toString().padStart(3, '0')}",
                        isVideo = false,
                        sizeBytes = partFile.length(),
                        sourceChatId = null,
                        sourceMessageId = null,
                        folderId = job.targetFolderId,
                        trackingKey = "${job.id}_p${idx + 1}"
                    ) { _, _ -> }
                }
                tempEncryptedFile?.delete()
                tempSplitDir.deleteRecursively()
                updateJob(job.id, persist = true) {
                    it.copy(
                        status = DownloadJobStatus.COMPLETED,
                        phase = TransferPhase.DONE,
                        progressPercent = 100f,
                        bytesDownloaded = manifest.totalSizeBytes,
                        totalBytes = manifest.totalSizeBytes,
                        splitPartIndex = manifest.parts.size,
                        splitPartCount = manifest.parts.size,
                        cloudChannelTitle = targetLabel,
                        completedAt = System.currentTimeMillis(),
                        statusLine = "Saved ${manifest.parts.size} parts to $targetLabel"
                    )
                }
                _events.value = "Uploaded ${manifest.parts.size}-part archive to $targetLabel"
                return
            }
        }

        val result = TdLibManager.copyOrUploadToCloudChannel(
            localFile = uploadFile,
            fileName = uploadFileName,
            isVideo = if (job.encryptionMode == EncryptionMode.AES_256_GCM) false else job.isVideo,
            sizeBytes = job.totalBytes.takeIf { it > 0L } ?: uploadFile?.length() ?: 0L,
            sourceChatId = job.telegramChatId,
            sourceMessageId = job.telegramMessageId,
            folderId = job.targetFolderId,
            trackingKey = job.id
        ) { uploaded, total ->
            val now = System.currentTimeMillis()
            val dtMs = now - lastSampleTime
            if (dtMs >= 180L && uploaded > lastBytes) {
                val instantSpeed = ((uploaded - lastBytes) * 1000L / dtMs.coerceAtLeast(1L)).coerceAtLeast(0L)
                smoothedSpeed = if (smoothedSpeed == 0L) instantSpeed else ((smoothedSpeed * 55 + instantSpeed * 45) / 100)
                lastSampleTime = now
                lastBytes = uploaded
            }
            val pct = if (total > 0L) (uploaded * 100f / total).coerceIn(0f, 100f) else 0f
            val eta = if (smoothedSpeed > 0L && total > uploaded) (total - uploaded) / smoothedSpeed else -1L
            val isVerifying = total > 0L && uploaded >= total
            if (shouldEmitProgress(job.id, now, force = isVerifying)) {
                updateJob(job.id) {
                    it.copy(
                        status = if (isVerifying) DownloadJobStatus.VERIFYING else DownloadJobStatus.RUNNING,
                        phase = when {
                            isVerifying -> TransferPhase.VERIFYING
                            uploaded > 0L -> TransferPhase.TRANSFERRING
                            else -> TransferPhase.CONNECTING
                        },
                        progressPercent = pct,
                        bytesDownloaded = uploaded,
                        totalBytes = total,
                        bytesPerSec = smoothedSpeed,
                        etaSeconds = eta,
                        statusLine = if (isVerifying) "Verifying in $targetLabel…" else "Uploading · ${pct.toInt()}%"
                    )
                }
                DownloadForegroundService.updateNotification(context, force = isVerifying)
            }
        }

        result.onSuccess { (record, channelInfo) ->
            // Preserve album, folder, and playlist associations on the cloud record ID before local copy is removed
            val localItemId = "local_$fileName"
            val resolvedAlbum = job.albumName?.takeIf { it.isNotBlank() }
                ?: prefs.getItemAlbumMap()[localItemId]
            val resolvedFolder = job.targetFolderId?.takeIf { it.isNotBlank() }
                ?: prefs.getItemFolderMap()[localItemId]
            if (!resolvedAlbum.isNullOrBlank()) {
                prefs.setItemAlbum(record.id, resolvedAlbum)
            }
            if (!resolvedFolder.isNullOrBlank()) {
                prefs.setItemFolder(record.id, resolvedFolder)
            }

            val autoDeleteRequested = prefs.getRetentionPolicy() == LocalRetentionPolicy.AUTO_DELETE_AFTER_VERIFIED_UPLOAD
            val shouldDelete = record.verified && autoDeleteRequested
            val savedContentUri = job.contentUri
            val savedLocalPath = job.localFilePath
            val initialStatusText = when {
                shouldDelete -> "Saved to ${channelInfo.title} · clearing local…"
                !record.verified && autoDeleteRequested -> "Saved to ${channelInfo.title} · kept local (unverified size)"
                else -> "Saved to ${channelInfo.title}"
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
                            cloudChannelTitle = channelInfo.title,
                            contentUri = if (shouldDelete) null else existing.contentUri,
                            localFilePath = if (shouldDelete) null else existing.localFilePath,
                            displayPath = if (shouldDelete) "Saved in ${channelInfo.title}" else existing.displayPath
                        )
                    } else existing
                }
            }
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.COMPLETED,
                    phase = TransferPhase.DONE,
                    progressPercent = 100f,
                    bytesDownloaded = it.totalBytes.coerceAtLeast(record.sizeBytes),
                    bytesPerSec = 0L,
                    etaSeconds = 0L,
                    telegramChatId = record.chatId,
                    telegramMessageId = record.messageId,
                    cloudChannelTitle = channelInfo.title,
                    contentUri = if (shouldDelete) null else it.contentUri,
                    localFilePath = if (shouldDelete) null else it.localFilePath,
                    displayPath = if (shouldDelete) "Saved in ${channelInfo.title}" else it.displayPath,
                    completedAt = System.currentTimeMillis(),
                    statusLine = initialStatusText
                )
            }

            if (shouldDelete) {
                // Deferred background delete frees the upload queue slot immediately and refreshes Library once gone
                scope.launch(Dispatchers.IO) {
                    val removed = MediaStorage.deleteLocalCopy(context, savedContentUri, savedLocalPath)
                    MediaStorage.cleanupUploadStagingFile(localFile)
                    if (removed) {
                        val updatedPlaylists = prefs.getPlaylists().map { p ->
                            if (p.trackIds.contains(localItemId) && !p.trackIds.contains(record.id)) {
                                p.copy(
                                    trackIds = p.trackIds.map { tid -> if (tid == localItemId) record.id else tid },
                                    updatedAt = System.currentTimeMillis()
                                )
                            } else p
                        }
                        prefs.savePlaylists(updatedPlaylists)
                    }
                    val finalStatus = if (removed) {
                        "Saved to ${channelInfo.title} · local copy deleted"
                    } else {
                        "Saved to ${channelInfo.title} · couldn't delete local copy"
                    }
                    if (!removed) {
                        _jobs.update { list ->
                            list.map { existing ->
                                val matchesParent = existing.id != job.id &&
                                    existing.status == DownloadJobStatus.COMPLETED &&
                                    !existing.fileName.isNullOrBlank() &&
                                    existing.fileName.equals(fileName, ignoreCase = true)
                                if (matchesParent) {
                                    existing.copy(
                                        contentUri = savedContentUri,
                                        localFilePath = savedLocalPath,
                                        displayPath = job.displayPath ?: existing.displayPath
                                    )
                                } else existing
                            }
                        }
                    }
                    updateJob(job.id, persist = true) { cur ->
                        cur.copy(
                            contentUri = if (removed) null else savedContentUri,
                            localFilePath = if (removed) null else savedLocalPath,
                            displayPath = if (removed) "Saved in ${channelInfo.title}" else (job.displayPath ?: cur.displayPath),
                            statusLine = finalStatus
                        )
                    }
                    _events.value = finalStatus
                }
            } else {
                scope.launch(Dispatchers.IO) {
                    MediaStorage.cleanupUploadStagingFile(localFile)
                }
                _events.value = initialStatusText
            }
        }.onFailure { err ->
            scope.launch(Dispatchers.IO) {
                MediaStorage.cleanupUploadStagingFile(localFile)
            }
            if (_jobs.value.firstOrNull { it.id == job.id }?.status in setOf(DownloadJobStatus.CANCELLED, DownloadJobStatus.PAUSED)) return
            updateJob(job.id, persist = true) {
                it.copy(
                    status = DownloadJobStatus.FAILED,
                    phase = TransferPhase.FAILED,
                    bytesPerSec = 0L,
                    etaSeconds = -1L,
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
        return if (nowMs - prev >= 100L) {
            lastEmitMs[jobId] = nowMs
            true
        } else false
    }

    private fun updateJob(id: String, persist: Boolean = false, transform: (DownloadJob) -> DownloadJob) {
        _jobs.update { list -> list.map { if (it.id == id) transform(it) else it } }
        refreshTelemetry()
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
