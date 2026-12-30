package com.teletube.app.engine

import android.content.Context
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.EngineState
import com.teletube.app.model.EngineUpdateState
import com.teletube.app.model.MediaCategory
import com.teletube.app.model.MediaFormatOption
import com.teletube.app.model.MediaPreview
import com.teletube.app.model.MediaSourceType
import com.teletube.app.model.OutputPreset
import com.teletube.app.model.PlaylistEntryPreview
import com.teletube.app.model.SearchResult
import com.teletube.app.model.SpotifyTrack
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object DownloadEngine {

    data class EngineErrorInfo(
        val message: String,
        val likelyOutdated: Boolean,
        val initFailed: Boolean
    )

    private val playlistProgressRegex =
        Regex("""Downloading (?:item|video) (\d+) of (\d+)""", RegexOption.IGNORE_CASE)

    private val initMutex = Mutex()
    private val warmScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized: Boolean = false

    @Volatile
    private var lastEngineVersion: String? = null

    @Volatile
    private var ffmpegReady: Boolean = false

    @Volatile
    private var aria2cReady: Boolean = false

    fun registerContext(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    fun warmUpAsync(context: Context) {
        registerContext(context)
        warmScope.launch {
            initialize(context.applicationContext)
        }
    }

    suspend fun ensureInitialized(
        context: Context? = appContext,
        forceRetry: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val ctx = (context ?: appContext)?.applicationContext
            ?: return@withContext Result.failure(
                IllegalStateException("Extraction engine context is not ready yet. Restart TeleTube and try again.")
            )
        appContext = ctx

        initMutex.withLock {
            if (!forceRetry && initialized) {
                return@withLock Result.success(Unit)
            }
            try {
                YoutubeDL.getInstance().init(ctx)
                ffmpegReady = runCatching {
                    FFmpeg.getInstance().init(ctx)
                    true
                }.getOrDefault(ffmpegReady)
                aria2cReady = runCatching {
                    Aria2c.getInstance().init(ctx)
                    true
                }.getOrDefault(aria2cReady)
                lastEngineVersion = runCatching {
                    YoutubeDL.getInstance().versionName(ctx)
                        ?: YoutubeDL.getInstance().version(ctx)
                }.getOrNull() ?: lastEngineVersion ?: "Installed"
                initialized = true
                Result.success(Unit)
            } catch (t: Throwable) {
                // Some versions throw if init() is invoked more than once in the same process.
                if (t.message?.contains("already initialized", ignoreCase = true) == true) {
                    initialized = true
                    Result.success(Unit)
                } else {
                    initialized = false
                    Result.failure(t)
                }
            }
        }
    }

    fun isNotInitializedError(t: Throwable?): Boolean {
        val msg = generateSequence(t) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return msg.contains("instance not initialized") ||
            msg.contains("not initialized") ||
            msg.contains("youtubedl must be initialized") ||
            msg.contains("call init")
    }

    fun isOutdatedExtractorError(t: Throwable?): Boolean {
        val msg = generateSequence(t) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return msg.contains("http error 403") ||
            msg.contains("403: forbidden") ||
            msg.contains("sign in to confirm") ||
            msg.contains("nsig") ||
            msg.contains("signature extraction") ||
            msg.contains("unable to extract") ||
            msg.contains("player response") ||
            msg.contains("requested format is not available") ||
            msg.contains("unsupported url") ||
            msg.contains("uploader id") ||
            msg.contains("js player") ||
            msg.contains("outdated") ||
            msg.contains("update your yt-dlp") ||
            msg.contains("please update")
    }

    fun classifyError(t: Throwable?): EngineErrorInfo {
        if (isNotInitializedError(t)) {
            return EngineErrorInfo(
                message = "The extraction engine is still starting up. Tap retry or Update Engine if this continues.",
                likelyOutdated = true,
                initFailed = true
            )
        }
        if (isOutdatedExtractorError(t)) {
            return EngineErrorInfo(
                message = "Extraction engine looks outdated — tap Update Engine to refresh and try again.",
                likelyOutdated = true,
                initFailed = false
            )
        }
        return EngineErrorInfo(
            message = t?.message?.takeIf { it.isNotBlank() } ?: "Unable to process this media right now.",
            likelyOutdated = false,
            initFailed = false
        )
    }

    private suspend fun <T> executeWithInitRetry(
        context: Context? = appContext,
        block: suspend () -> T
    ): T {
        val initResult = ensureInitialized(context, forceRetry = false)
        if (initResult.isFailure) {
            val retryInit = ensureInitialized(context, forceRetry = true)
            if (retryInit.isFailure) {
                throw retryInit.exceptionOrNull()
                    ?: IllegalStateException("Failed to initialize extraction engine.")
            }
        }
        return try {
            block()
        } catch (t: Throwable) {
            if (isNotInitializedError(t)) {
                ensureInitialized(context, forceRetry = true).getOrThrow()
                block()
            } else {
                throw t
            }
        }
    }

    suspend fun initialize(context: Context): EngineState = withContext(Dispatchers.IO) {
        registerContext(context)
        val result = ensureInitialized(context.applicationContext, forceRetry = false)
        if (result.isSuccess) {
            EngineState.Ready(
                ytdlpVersion = lastEngineVersion ?: "Installed",
                ffmpegReady = ffmpegReady,
                aria2cReady = aria2cReady
            )
        } else {
            val err = result.exceptionOrNull()
            EngineState.Error(err?.message ?: "Failed to initialize extraction engine.")
        }
    }

    suspend fun updateEngine(context: Context): Pair<EngineUpdateState, String> =
        withContext(Dispatchers.IO) {
            registerContext(context)
            try {
                val ctx = context.applicationContext
                ensureInitialized(ctx, forceRetry = !initialized).getOrThrow()
                val status = YoutubeDL.getInstance().updateYoutubeDL(
                    ctx,
                    YoutubeDL.UpdateChannel.STABLE
                )
                val version = runCatching {
                    YoutubeDL.getInstance().versionName(ctx) ?: YoutubeDL.getInstance().version(ctx)
                }.getOrNull() ?: "Latest"
                lastEngineVersion = version
                initialized = true
                when (status) {
                    YoutubeDL.UpdateStatus.DONE ->
                        EngineUpdateState.UPDATED to "Extraction engine updated to $version."
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE ->
                        EngineUpdateState.ALREADY_UP_TO_DATE to "Extraction engine is already up to date ($version)."
                    else ->
                        EngineUpdateState.FAILED to "Engine update returned unexpected status."
                }
            } catch (t: Throwable) {
                EngineUpdateState.FAILED to (t.message ?: "Unable to update extraction engine.")
            }
        }

    suspend fun executeRequest(
        context: Context,
        request: YoutubeDLRequest,
        processId: String,
        onProgress: (progress: Float, etaSeconds: Long, line: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        registerContext(context)
        executeWithInitRetry(context) {
            YoutubeDL.getInstance().execute(request, processId, onProgress)
        }
    }

    /**
     * Resolves full preview metadata INCLUDING direct online stream URLs and selectable file/format options
     * (MP3/M4A/MP4 resolutions with estimated file sizes) plus playlist entries for individual selection.
     */
    suspend fun analyzeUrl(url: String): Result<MediaPreview> = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (SpotifyMetadataResolver.isSpotifyUrl(trimmed)) {
            return@withContext SpotifyMetadataResolver.resolve(trimmed)
        }

        runCatching {
            val request = YoutubeDLRequest(trimmed).apply {
                addOption("--dump-single-json")
                addOption("--no-warnings")
                addOption("--flat-playlist")
            }
            val response = executeWithInitRetry { YoutubeDL.getInstance().execute(request) }
            val raw = response.out.trim()
            val jsonStart = raw.indexOf('{')
            require(jsonStart >= 0) { "No metadata returned for this URL." }

            val json = JSONObject(raw.substring(jsonStart))
            val type = json.optString("_type", "video")
            val entries = json.optJSONArray("entries")
            val isPlaylist = type.equals("playlist", ignoreCase = true) || entries != null
            val duration = json.optLong("duration", -1L).takeIf { it > 0 }

            val playlistEntries = if (isPlaylist && entries != null) {
                parsePlaylistEntries(entries)
            } else {
                emptyList()
            }

            val thumbnail = json.optString("thumbnail").takeIf { it.isNotBlank() }
                ?: json.optJSONArray("thumbnails")?.let { arr ->
                    if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url")
                    else null
                }
                ?: playlistEntries.firstOrNull()?.thumbnailUrl

            val selectableFormats = if (!isPlaylist) {
                parseSelectableFormats(json.optJSONArray("formats"), duration)
            } else {
                defaultSelectableFormats(duration)
            }

            val directVideoStream = selectableFormats.firstOrNull { it.isVideo && !it.streamUrl.isNullOrBlank() }?.streamUrl
            val directAudioStream = selectableFormats.firstOrNull { !it.isVideo && !it.streamUrl.isNullOrBlank() }?.streamUrl

            MediaPreview(
                url = trimmed,
                title = json.optString("title").ifBlank { "Untitled media" },
                uploader = json.optString("uploader")
                    .ifBlank { json.optString("channel") }
                    .ifBlank { json.optString("extractor_key", "Unknown uploader") },
                thumbnailUrl = thumbnail,
                sourceType = if (isPlaylist) MediaSourceType.PLAYLIST else MediaSourceType.VIDEO,
                isPlaylist = isPlaylist,
                playlistCount = if (playlistEntries.isNotEmpty()) playlistEntries.size else json.optInt("playlist_count", 0),
                durationSeconds = duration,
                directStreamUrl = directVideoStream,
                directAudioUrl = directAudioStream,
                selectableFormats = selectableFormats,
                playlistEntries = playlistEntries
            )
        }
    }

    /**
     * Resolves a direct online preview URL on demand when the user taps Preview on any search result.
     */
    suspend fun resolveDirectStream(url: String, audioOnly: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val selector = if (audioOnly) "bestaudio[ext=m4a]/bestaudio" else "best[ext=mp4][height<=720]/best"
                val request = YoutubeDLRequest(url.trim()).apply {
                    addOption("-g")
                    addOption("-f", selector)
                    addOption("--no-playlist")
                    addOption("--no-warnings")
                }
                val out = executeWithInitRetry { YoutubeDL.getInstance().execute(request) }.out.trim()
                val firstLine = out.lineSequence().firstOrNull { it.startsWith("http") }
                require(!firstLine.isNullOrBlank()) { "Unable to open online preview stream." }
                firstLine
            }
        }

    suspend fun searchMedia(query: String, limit: Int = 5): Result<List<SearchResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim()
                require(trimmed.isNotBlank()) { "Enter a song or video name to search." }

                val request = YoutubeDLRequest("ytsearch$limit:$trimmed").apply {
                    addOption("--dump-single-json")
                    addOption("--flat-playlist")
                    addOption("--no-warnings")
                }
                val response = executeWithInitRetry { YoutubeDL.getInstance().execute(request) }
                val raw = response.out.trim()
                val jsonStart = raw.indexOf('{')
                if (jsonStart < 0) return@runCatching emptyList()

                val json = JSONObject(raw.substring(jsonStart))
                val entries = json.optJSONArray("entries") ?: return@runCatching emptyList()
                val results = mutableListOf<SearchResult>()

                for (i in 0 until entries.length()) {
                    val item = entries.optJSONObject(i) ?: continue
                    val id = item.optString("id").ifBlank { "res_$i" }
                    val title = item.optString("title")
                    if (title.isBlank()) continue
                    val channel = item.optString("channel")
                        .ifBlank { item.optString("uploader") }
                        .ifBlank { "Unknown channel" }
                    val duration = item.optLong("duration", -1L).takeIf { it > 0 }
                    val thumb = item.optString("thumbnail").takeIf { it.isNotBlank() }
                        ?: item.optJSONArray("thumbnails")?.let { arr ->
                            if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url")
                            else null
                        }
                        ?: if (id.length == 11) "https://i.ytimg.com/vi/$id/hqdefault.jpg" else null
                    val rawUrl = item.optString("url").takeIf { it.startsWith("http") }
                        ?: item.optString("webpage_url").takeIf { it.startsWith("http") }
                        ?: "https://www.youtube.com/watch?v=$id"

                    results += SearchResult(
                        id = id,
                        title = title,
                        channel = channel,
                        durationSeconds = duration,
                        thumbnailUrl = thumb,
                        url = rawUrl
                    )
                }
                results
            }
        }

    fun buildJobRequest(job: DownloadJob, outputDir: File): YoutubeDLRequest {
        val outputTemplate = "${outputDir.absolutePath}/%(title).120B.%(ext)s"
        val target = job.spotifyTrack?.let { track ->
            val q = if (job.isVideo) track.videoSearchQuery else track.searchQuery
            "ytsearch1:$q"
        } ?: job.urlOrRef.trim()

        return YoutubeDLRequest(target).apply {
            addOption("--no-mtime")
            addOption("--no-playlist")
            addOption("-o", outputTemplate)

            if (!job.customFormatId.isNullOrBlank()) {
                if (job.isVideo) {
                    addOption("-f", "${job.customFormatId}+bestaudio/best")
                    addOption("--merge-output-format", "mp4")
                } else {
                    addOption("-x")
                    addOption("--audio-format", job.preset.audioFormat ?: "mp3")
                    addOption("--audio-quality", job.preset.audioQuality ?: "320K")
                    addOption("--embed-thumbnail")
                    addOption("--add-metadata")
                }
            } else if (job.preset.category == MediaCategory.VIDEO) {
                job.preset.formatSelector?.let { addOption("-f", it) }
                addOption("--merge-output-format", "mp4")
            } else {
                addOption("-x")
                job.preset.audioFormat?.let { addOption("--audio-format", it) }
                job.preset.audioQuality?.let { addOption("--audio-quality", it) }
                addOption("--embed-thumbnail")
                addOption("--add-metadata")
            }

            if (job.useAria2c) {
                addOption("--downloader", "libaria2c.so")
                addOption("--downloader-args", "aria2c:-x 4 -s 4 -k 1M")
            }
        }
    }

    fun defaultSelectableFormats(durationSeconds: Long?): List<MediaFormatOption> {
        val dur = (durationSeconds ?: 210L).coerceAtLeast(30L)
        return listOf(
            MediaFormatOption(
                formatId = "preset_mp3_320",
                label = "MP3 320 kbps",
                extension = "mp3",
                isVideo = false,
                resolution = "Audio",
                approxSizeBytes = dur * 40_000L,
                streamUrl = null,
                preset = OutputPreset.AUDIO_MP3_320
            ),
            MediaFormatOption(
                formatId = "preset_m4a",
                label = "M4A Best Audio",
                extension = "m4a",
                isVideo = false,
                resolution = "Audio",
                approxSizeBytes = dur * 24_000L,
                streamUrl = null,
                preset = OutputPreset.AUDIO_M4A
            ),
            MediaFormatOption(
                formatId = "preset_mp4_1080",
                label = "MP4 1080p HD",
                extension = "mp4",
                isVideo = true,
                resolution = "1080p",
                approxSizeBytes = dur * 420_000L,
                streamUrl = null,
                preset = OutputPreset.VIDEO_1080P
            ),
            MediaFormatOption(
                formatId = "preset_mp4_720",
                label = "MP4 720p",
                extension = "mp4",
                isVideo = true,
                resolution = "720p",
                approxSizeBytes = dur * 210_000L,
                streamUrl = null,
                preset = OutputPreset.VIDEO_720P
            ),
            MediaFormatOption(
                formatId = "preset_mp4_480",
                label = "MP4 480p Saver",
                extension = "mp4",
                isVideo = true,
                resolution = "480p",
                approxSizeBytes = dur * 95_000L,
                streamUrl = null,
                preset = OutputPreset.VIDEO_480P
            )
        )
    }

    private fun parseSelectableFormats(formats: JSONArray?, durationSeconds: Long?): List<MediaFormatOption> {
        if (formats == null || formats.length() == 0) return defaultSelectableFormats(durationSeconds)
        val picked = mutableListOf<MediaFormatOption>()
        var bestAudioUrl: String? = null
        var best1080Url: String? = null
        var best720Url: String? = null
        var best480Url: String? = null
        var size1080: Long? = null
        var size720: Long? = null
        var size480: Long? = null
        var audioSize: Long? = null

        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val vcodec = f.optString("vcodec", "none")
            val acodec = f.optString("acodec", "none")
            val height = f.optInt("height", 0)
            val size = f.optLong("filesize", -1L).takeIf { it > 0 }
                ?: f.optLong("filesize_approx", -1L).takeIf { it > 0 }
            val streamUrl = f.optString("url").takeIf { it.startsWith("http") }

            if (vcodec == "none" && acodec != "none") {
                if (bestAudioUrl == null && streamUrl != null) bestAudioUrl = streamUrl
                if (size != null && (audioSize == null || size > audioSize)) audioSize = size
            } else if (vcodec != "none") {
                when {
                    height in 960..1150 -> {
                        if (streamUrl != null) best1080Url = streamUrl
                        if (size != null) size1080 = size
                    }
                    height in 640..800 -> {
                        if (streamUrl != null) best720Url = streamUrl
                        if (size != null) size720 = size
                    }
                    height in 400..520 -> {
                        if (streamUrl != null) best480Url = streamUrl
                        if (size != null) size480 = size
                    }
                }
            }
        }

        val dur = (durationSeconds ?: 210L).coerceAtLeast(30L)
        picked += MediaFormatOption("preset_mp3_320", "MP3 320 kbps", "mp3", false, "Audio", dur * 40_000L, bestAudioUrl, OutputPreset.AUDIO_MP3_320)
        picked += MediaFormatOption("preset_m4a", "M4A Best Audio", "m4a", false, "Audio", audioSize ?: dur * 24_000L, bestAudioUrl, OutputPreset.AUDIO_M4A)
        picked += MediaFormatOption("preset_mp4_1080", "MP4 1080p HD", "mp4", true, "1080p", size1080 ?: dur * 420_000L, best1080Url, OutputPreset.VIDEO_1080P)
        picked += MediaFormatOption("preset_mp4_720", "MP4 720p", "mp4", true, "720p", size720 ?: dur * 210_000L, best720Url, OutputPreset.VIDEO_720P)
        picked += MediaFormatOption("preset_mp4_480", "MP4 480p Saver", "mp4", true, "480p", size480 ?: dur * 95_000L, best480Url, OutputPreset.VIDEO_480P)
        return picked
    }

    private fun parsePlaylistEntries(entries: JSONArray): List<PlaylistEntryPreview> = buildList {
        for (i in 0 until entries.length()) {
            val e = entries.optJSONObject(i) ?: continue
            val id = e.optString("id").ifBlank { "pl_$i" }
            val title = e.optString("title").ifBlank { "Item ${i + 1}" }
            val url = e.optString("url").takeIf { it.startsWith("http") }
                ?: "https://www.youtube.com/watch?v=$id"
            val thumb = e.optString("thumbnail").takeIf { it.isNotBlank() }
                ?: if (id.length == 11) "https://i.ytimg.com/vi/$id/hqdefault.jpg" else null
            add(
                PlaylistEntryPreview(
                    id = id,
                    index = i + 1,
                    title = title,
                    channel = e.optString("channel").ifBlank { e.optString("uploader", "YouTube") },
                    durationSeconds = e.optLong("duration", -1L).takeIf { it > 0 },
                    url = url,
                    thumbnailUrl = thumb
                )
            )
        }
    }

    fun parsePlaylistProgress(line: String): Pair<Int, Int>? {
        val match = playlistProgressRegex.find(line) ?: return null
        val current = match.groupValues.getOrNull(1)?.toIntOrNull() ?: return null
        val total = match.groupValues.getOrNull(2)?.toIntOrNull() ?: return null
        return current to total
    }

    fun cancel(processId: String): Boolean {
        if (processId.isBlank()) return false
        return runCatching {
            YoutubeDL.getInstance().destroyProcessById(processId)
        }.getOrDefault(false)
    }
}
