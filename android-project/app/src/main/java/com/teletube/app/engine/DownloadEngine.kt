package com.teletube.app.engine

import android.content.Context
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.model.BatchFilterOptions
import com.teletube.app.model.BatchMediaTypeFilter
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

    data class ProgressSnapshot(
        val percent: Float,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val bytesPerSec: Long,
        val etaSeconds: Long,
        val phaseLine: String
    )

    private data class CacheEntry<T>(val value: T, val expiresAtMs: Long)

    private val searchProcessSeq = java.util.concurrent.atomic.AtomicLong(0L)
    @Volatile
    private var activeSearchProcessId: String? = null
    private const val SEARCH_CACHE_TTL_MS = 5 * 60 * 1000L
    private const val STREAM_CACHE_TTL_MS = 10 * 60 * 1000L

    private val playlistProgressRegex =
        Regex("""Downloading (?:item|video) (\d+) of (\d+)""", RegexOption.IGNORE_CASE)
    private val stdProgressRegex =
        Regex("""\[download]\s+([\d.]+)%\s+of\s+~?([\d.]+)\s*([KMG]?i?B)(?:\s+at\s+([\d.]+)\s*([KMG]?i?B)/s)?(?:\s+ETA\s+(\d+:\d+(?::\d+)?))?""", RegexOption.IGNORE_CASE)
    private val aria2ProgressRegex =
        Regex("""([\d.]+)([KMG]?i?B)/([\d.]+)([KMG]?i?B)\((\d+)%\).*?DL:([\d.]+)([KMG]?i?B)""", RegexOption.IGNORE_CASE)

    private val searchCache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry<List<SearchResult>>>()
    private val previewCache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry<MediaPreview>>()
    private val streamUrlCache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry<String>>()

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

    @Volatile
    private var lastAutoRepairAtMs: Long = 0L

    private const val AUTO_REPAIR_COOLDOWN_MS = 10 * 60 * 1000L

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

    fun isCancelledOrDestroyedError(t: Throwable?): Boolean {
        if (t is kotlinx.coroutines.CancellationException) return true
        val msg = generateSequence(t) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return msg.contains("cancel") ||
            msg.contains("destroyed") ||
            msg.contains("interrupted") ||
            msg.contains("sigkill") ||
            msg.contains("exit code 137")
    }

    fun isProcessIdConflictError(t: Throwable?): Boolean {
        val msg = generateSequence(t) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return msg.contains("process id") && msg.contains("already exist")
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
        return msg.contains("nsig") ||
            msg.contains("signature extraction") ||
            msg.contains("js player") ||
            msg.contains("update your yt-dlp") ||
            msg.contains("please update yt-dlp")
    }

    fun isRetryableExtractorError(t: Throwable?): Boolean {
        if (isOutdatedExtractorError(t)) return true
        val msg = generateSequence(t) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return msg.contains("http error 403") ||
            msg.contains("403: forbidden") ||
            msg.contains("sign in to confirm") ||
            msg.contains("player response") ||
            msg.contains("requested format is not available") ||
            msg.contains("unable to extract")
    }

    fun classifyError(t: Throwable?): EngineErrorInfo {
        if (isNotInitializedError(t)) {
            return EngineErrorInfo(
                message = "The extraction engine is still starting up. Wait a moment and retry.",
                likelyOutdated = false,
                initFailed = true
            )
        }
        if (isOutdatedExtractorError(t)) {
            return EngineErrorInfo(
                message = "YouTube player changed — tap Update Engine to install the latest extractor fix.",
                likelyOutdated = true,
                initFailed = false
            )
        }
        val raw = t?.message?.trim().orEmpty()
        val lower = raw.lowercase()
        val friendly = when {
            lower.contains("http error 403") || lower.contains("403: forbidden") ->
                "YouTube blocked that stream format (403). Try another preset or retry."
            lower.contains("sign in to confirm") ->
                "YouTube requested bot verification for this video. Try another result or update engine."
            lower.contains("requested format is not available") ->
                "Requested quality isn't available for this video. Try 720p, M4A, or MP3."
            lower.contains("private video") || lower.contains("video unavailable") ->
                "This video is private or unavailable."
            raw.isNotBlank() -> raw.take(180)
            else -> "Unable to process this media right now."
        }
        return EngineErrorInfo(
            message = friendly,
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

    private suspend fun tryAutoRepairEngineOnce(context: Context? = appContext): Boolean {
        val ctx = (context ?: appContext)?.applicationContext ?: return false
        val now = System.currentTimeMillis()
        if (now - lastAutoRepairAtMs < AUTO_REPAIR_COOLDOWN_MS) return false
        lastAutoRepairAtMs = now
        val (status, _) = updateEngine(ctx)
        return status == EngineUpdateState.UPDATED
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
                // Clear cached URLs/streams immediately so updated extractor rules take effect cleanly
                searchCache.clear()
                previewCache.clear()
                streamUrlCache.clear()

                var status = runCatching {
                    YoutubeDL.getInstance().updateYoutubeDL(ctx, YoutubeDL.UpdateChannel.STABLE)
                }.getOrNull()

                // If STABLE says ALREADY_UP_TO_DATE or errored, try NIGHTLY where daily YouTube fixes ship
                if (status == null || status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) {
                    val nightlyStatus = runCatching {
                        YoutubeDL.getInstance().updateYoutubeDL(ctx, YoutubeDL.UpdateChannel.NIGHTLY)
                    }.getOrNull()
                    if (nightlyStatus == YoutubeDL.UpdateStatus.DONE) {
                        status = nightlyStatus
                    } else if (status == null && nightlyStatus != null) {
                        status = nightlyStatus
                    }
                }

                val version = runCatching {
                    YoutubeDL.getInstance().versionName(ctx) ?: YoutubeDL.getInstance().version(ctx)
                }.getOrNull() ?: "Latest"
                lastEngineVersion = version
                initialized = true
                when (status) {
                    YoutubeDL.UpdateStatus.DONE ->
                        EngineUpdateState.UPDATED to "Extraction engine updated to $version."
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE ->
                        EngineUpdateState.ALREADY_UP_TO_DATE to "Extraction engine is up to date ($version)."
                    else ->
                        EngineUpdateState.FAILED to "Unable to reach engine update server. Check your connection."
                }
            } catch (t: Throwable) {
                EngineUpdateState.FAILED to (t.message ?: "Unable to update extraction engine.")
            }
        }

    suspend fun executeRequest(
        context: Context,
        request: YoutubeDLRequest,
        processId: String,
        fallbackRequestProvider: (() -> YoutubeDLRequest)? = null,
        onProgress: (progress: Float, etaSeconds: Long, line: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        registerContext(context)
        try {
            executeWithInitRetry(context) {
                YoutubeDL.getInstance().execute(request, processId, onProgress)
            }
        } catch (primaryErr: Throwable) {
            if (isCancelledOrDestroyedError(primaryErr)) throw primaryErr
            if (fallbackRequestProvider != null && isRetryableExtractorError(primaryErr)) {
                tryAutoRepairEngineOnce(context)
                val fallbackReq = fallbackRequestProvider()
                executeWithInitRetry(context) {
                    YoutubeDL.getInstance().execute(fallbackReq, processId, onProgress)
                }
            } else if (isOutdatedExtractorError(primaryErr) && tryAutoRepairEngineOnce(context)) {
                executeWithInitRetry(context) {
                    YoutubeDL.getInstance().execute(request, processId, onProgress)
                }
            } else {
                throw primaryErr
            }
        }
    }

    fun extractWebMediaUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        Regex("https?://[^\\s<>\"']+", RegexOption.IGNORE_CASE).find(trimmed)?.value?.let { found ->
            return found.trimEnd('.', ',', ')', ']', ';')
        }

        val schemeLess = Regex(
            "(?:^|\\s)((?:www\\.|m\\.|music\\.)?(?:youtube\\.com|youtu\\.be|open\\.spotify\\.com|soundcloud\\.com|instagram\\.com|tiktok\\.com)/[^\\s<>\"']+)",
            RegexOption.IGNORE_CASE
        ).find(trimmed)?.groupValues?.getOrNull(1)?.trimEnd('.', ',', ')', ']', ';')

        return schemeLess?.let { "https://$it" }
    }

    fun isYoutubeUrl(raw: String): Boolean {
        val url = extractWebMediaUrl(raw) ?: return false
        return url.contains("youtube.com", ignoreCase = true) ||
            url.contains("youtu.be/", ignoreCase = true)
    }

    fun cancelActiveSearch() {
        val prevId = activeSearchProcessId
        activeSearchProcessId = null
        if (!prevId.isNullOrBlank()) {
            runCatching {
                YoutubeDL.getInstance().destroyProcessById(prevId)
            }
        }
    }

    /**
     * Resolves full preview metadata INCLUDING direct online stream URLs and selectable file/format options
     * (MP3/M4A/MP4 resolutions with estimated file sizes) plus playlist entries for individual selection.
     * Uses a short-lived memory cache and pre-populates the direct stream cache for instant preview playback.
     */
    suspend fun analyzeUrl(url: String): Result<MediaPreview> = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        previewCache[trimmed]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let {
            return@withContext Result.success(it.value)
        }
        if (SpotifyMetadataResolver.isSpotifyUrl(trimmed)) {
            return@withContext SpotifyMetadataResolver.resolve(trimmed).also { res ->
                res.getOrNull()?.let { cachePreview(trimmed, it) }
            }
        }

        fun buildAnalyzeRequest(fallbackClient: Boolean): YoutubeDLRequest = YoutubeDLRequest(trimmed).apply {
            addOption("--dump-single-json")
            addOption("--no-warnings")
            addOption("--no-check-certificates")
            addOption("--no-check-formats")
            addOption(
                "--extractor-args",
                if (fallbackClient) "youtube:player_client=tv,web_embedded,mweb"
                else "youtube:player_client=android_vr,mweb,web_safari"
            )
            addOption("--socket-timeout", "10")
            addOption("--flat-playlist")
        }

        runCatching {
            val response = try {
                executeWithInitRetry { YoutubeDL.getInstance().execute(buildAnalyzeRequest(false)) }
            } catch (primaryErr: Throwable) {
                if (!isRetryableExtractorError(primaryErr)) throw primaryErr
                tryAutoRepairEngineOnce()
                executeWithInitRetry { YoutubeDL.getInstance().execute(buildAnalyzeRequest(true)) }
            }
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
            ).also { preview ->
                cachePreview(trimmed, preview)
            }
        }
    }

    private fun cachePreview(url: String, preview: MediaPreview) {
        val now = System.currentTimeMillis()
        if (previewCache.size > 24) previewCache.clear()
        previewCache[url] = CacheEntry(preview, now + SEARCH_CACHE_TTL_MS)
        preview.directStreamUrl?.takeIf { it.startsWith("http") }?.let {
            streamUrlCache["$url|video"] = CacheEntry(it, now + STREAM_CACHE_TTL_MS)
        }
        preview.directAudioUrl?.takeIf { it.startsWith("http") }?.let {
            streamUrlCache["$url|audio"] = CacheEntry(it, now + STREAM_CACHE_TTL_MS)
        }
    }

    /**
     * Resolves a direct online preview URL with in-memory caching so tapping Preview
     * reuses URLs already fetched during search/preview instead of running a second lookup.
     */
    suspend fun resolveDirectStream(url: String, audioOnly: Boolean): Result<String> =
        withContext(Dispatchers.IO) {
            val trimmed = url.trim()
            val cacheKey = "$trimmed|${if (audioOnly) "audio" else "video"}"
            streamUrlCache[cacheKey]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let {
                return@withContext Result.success(it.value)
            }
            previewCache[trimmed]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.value?.let { cached ->
                val direct = if (audioOnly) cached.directAudioUrl else cached.directStreamUrl
                if (!direct.isNullOrBlank()) {
                    streamUrlCache[cacheKey] = CacheEntry(direct, System.currentTimeMillis() + STREAM_CACHE_TTL_MS)
                    return@withContext Result.success(direct)
                }
            }
            fun buildStreamRequest(fallbackClient: Boolean): YoutubeDLRequest {
                val selector = if (audioOnly) {
                    if (fallbackClient) "bestaudio/best" else "bestaudio[ext=m4a]/bestaudio/best"
                } else {
                    if (fallbackClient) "best[height<=720]/best" else "best[ext=mp4][height<=720]/best[height<=720]/best"
                }
                return YoutubeDLRequest(trimmed).apply {
                    addOption("-g")
                    addOption("-f", selector)
                    addOption("--no-playlist")
                    addOption("--no-warnings")
                    addOption("--no-check-certificates")
                    addOption("--no-check-formats")
                    addOption(
                        "--extractor-args",
                        if (fallbackClient) "youtube:player_client=tv,web_embedded,mweb"
                        else "youtube:player_client=android_vr,mweb,web_safari"
                    )
                    addOption("--socket-timeout", "10")
                }
            }
            runCatching {
                val out = try {
                    executeWithInitRetry { YoutubeDL.getInstance().execute(buildStreamRequest(false)) }.out.trim()
                } catch (primaryErr: Throwable) {
                    if (!isRetryableExtractorError(primaryErr)) throw primaryErr
                    tryAutoRepairEngineOnce()
                    executeWithInitRetry { YoutubeDL.getInstance().execute(buildStreamRequest(true)) }.out.trim()
                }
                val firstLine = out.lineSequence().firstOrNull { it.startsWith("http") }
                require(!firstLine.isNullOrBlank()) { "Unable to open online preview stream." }
                if (streamUrlCache.size > 36) streamUrlCache.clear()
                streamUrlCache[cacheKey] = CacheEntry(firstLine, System.currentTimeMillis() + STREAM_CACHE_TTL_MS)
                firstLine
            }
        }

    private val youtubeJunkTerms = listOf(
        "reaction", "tiktok", "shorts", "#shorts", "1 hour", "10 hour", "hour loop",
        "8d audio", "slowed", "reverb", "nightcore", "sped up", "speed up",
        "karaoke", "8-bit", "ringtone", "chipmunk", "bass boosted", "mashup", "parody", "cover by"
    )

    private val youtubeOfficialTerms = listOf(
        "official audio", "official lyric", "audio", "- topic", "vevo", "official music video"
    )

    fun scoreYoutubeCandidate(
        query: String,
        candidate: SearchResult,
        targetDurationSec: Long? = null,
        preferAudio: Boolean = false
    ): Int {
        val q = query.trim().lowercase()
        val title = candidate.title.lowercase()
        val channel = candidate.channel.lowercase()
        val tokens = q.split(Regex("\\s+")).filter { it.length >= 2 }
        var score = 0

        if (title == q) score += 120
        else if (title.startsWith(q)) score += 85
        else if (title.contains(q)) score += 60
        if (channel.contains(q)) score += 25
        if (tokens.isNotEmpty()) {
            val titleHits = tokens.count { title.contains(it) }
            val channelHits = tokens.count { channel.contains(it) }
            if (titleHits == tokens.size) score += 40
            score += titleHits * 11 + channelHits * 6
        }

        // Official & studio upload boosts
        if (channel.endsWith(" - topic") || channel.contains(" - topic")) score += 55
        if (channel.contains("vevo")) score += 40
        if (preferAudio && title.contains("official audio")) score += 45
        else if (title.contains("official audio")) score += 32
        if (title.contains("official lyric")) score += 18
        if (title.contains("official video") || title.contains("official music video")) {
            score += if (preferAudio) 8 else 26
        }

        // Penalize YouTube junk unless the user explicitly searched for that term
        youtubeJunkTerms.forEach { junk ->
            if (title.contains(junk) && !q.contains(junk)) {
                score -= 70
            }
        }
        if (title.contains("live") && !q.contains("live") && preferAudio) score -= 24
        if (title.contains("remix") && !q.contains("remix") && preferAudio) score -= 20
        if (title.contains("acoustic") && !q.contains("acoustic") && preferAudio) score -= 18

        // Shorts / ultra-short clips penalty unless user wants shorts
        val dur = candidate.durationSeconds
        if (dur != null) {
            if (dur < 45L && !q.contains("short") && !q.contains("intro") && !q.contains("skit")) {
                score -= 80
            } else if (dur > 1800L && !q.contains("mix") && !q.contains("album") && !q.contains("full") && !q.contains("live")) {
                score -= 50
            }
            if (targetDurationSec != null && targetDurationSec > 0L) {
                val diff = kotlin.math.abs(dur - targetDurationSec)
                score += when {
                    diff <= 4L -> 70
                    diff <= 10L -> 45
                    diff <= 20L -> 20
                    diff <= 45L -> -15
                    else -> -55
                }
            }
        }

        return score
    }

    suspend fun resolveBestYoutubeMatch(
        track: SpotifyTrack,
        isVideo: Boolean
    ): Result<SearchResult?> = withContext(Dispatchers.IO) {
        val query = if (isVideo) track.videoSearchQuery else track.searchQuery
        val targetDur = track.durationMs?.takeIf { it > 0L }?.let { it / 1000L }
        searchMedia(query, limit = 8, applySmartRanking = false).map { candidates ->
            candidates.maxByOrNull { c ->
                scoreYoutubeCandidate(
                    query = listOf(track.artist, track.title).filter { it.isNotBlank() }.joinToString(" "),
                    candidate = c,
                    targetDurationSec = targetDur,
                    preferAudio = !isVideo
                )
            }
        }
    }

    private fun searchYoutubeHttpFast(query: String, limit: Int): List<SearchResult> {
        return runCatching {
            val encoded = java.net.URLEncoder.encode(query, "UTF-8")
            val url = "https://www.youtube.com/results?search_query=$encoded&sp=EgIQAQ%3D%3D&hl=en&gl=US"
            val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 7_500
                readTimeout = 8_500
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
                )
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                setRequestProperty("Cookie", "SOCS=CAI; PREF=hl=en&gl=US")
            }
            val html = try {
                if (conn.responseCode !in 200..299) return emptyList()
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
            val start = html.indexOf("var ytInitialData = ").takeIf { it >= 0 }
                ?: html.indexOf("ytInitialData = ").takeIf { it >= 0 }
                ?: html.indexOf("ytInitialData=").takeIf { it >= 0 }
                ?: html.indexOf("window[\"ytInitialData\"]").takeIf { it >= 0 }
                ?: return emptyList()
            val jsonOffset = html.indexOf('{', start)
            if (jsonOffset < 0) return emptyList()

            // Balanced brace scan to extract ytInitialData JSON safely
            var depth = 0
            var inStr = false
            var escaped = false
            var endIdx = -1
            val maxScan = (jsonOffset + 2_500_000).coerceAtMost(html.length)
            for (i in jsonOffset until maxScan) {
                val c = html[i]
                if (escaped) {
                    escaped = false
                    continue
                }
                if (inStr) {
                    if (c == '\\') escaped = true
                    else if (c == '"') inStr = false
                } else {
                    if (c == '"') inStr = true
                    else if (c == '{') depth++
                    else if (c == '}') {
                        depth--
                        if (depth == 0) {
                            endIdx = i + 1
                            break
                        }
                    }
                }
            }
            if (endIdx <= jsonOffset) return emptyList()
            val root = JSONObject(html.substring(jsonOffset, endIdx))
            val out = mutableListOf<SearchResult>()
            collectVideoRenderers(root, out, limit)
            out
        }.getOrDefault(emptyList())
    }

    private fun collectVideoRenderers(node: Any?, out: MutableList<SearchResult>, limit: Int) {
        if (out.size >= limit || node == null) return
        when (node) {
            is JSONObject -> {
                val vr = node.optJSONObject("videoRenderer")
                    ?: node.optJSONObject("videoWithContextRenderer")
                    ?: node.optJSONObject("compactVideoRenderer")
                if (vr != null) {
                    val id = vr.optString("videoId")
                    if (id.length >= 6) {
                        val title = extractRunsText(vr.optJSONObject("title"))
                            .ifBlank { extractRunsText(vr.optJSONObject("headline")) }
                        val channel = extractRunsText(vr.optJSONObject("ownerText"))
                            .ifBlank { extractRunsText(vr.optJSONObject("shortBylineText")) }
                            .ifBlank { extractRunsText(vr.optJSONObject("longBylineText")) }
                            .ifBlank { "YouTube" }
                        val durText = extractRunsText(vr.optJSONObject("lengthText"))
                        val durSec = parseEtaClock(durText).takeIf { it > 0L }
                        val thumb = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                            ?.let { arr -> if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url") else null }
                            ?.takeIf { it.startsWith("http") }
                            ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg"
                        if (title.isNotBlank()) {
                            out += SearchResult(
                                id = id,
                                title = title,
                                channel = channel,
                                durationSeconds = durSec,
                                thumbnailUrl = thumb,
                                url = "https://www.youtube.com/watch?v=$id"
                            )
                        }
                    }
                    if (out.size >= limit) return
                }
                val keys = node.keys()
                while (keys.hasNext() && out.size < limit) {
                    collectVideoRenderers(node.opt(keys.next()), out, limit)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (out.size >= limit) break
                    collectVideoRenderers(node.opt(i), out, limit)
                }
            }
        }
    }

    private fun extractRunsText(obj: JSONObject?): String {
        if (obj == null) return ""
        obj.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        val runs = obj.optJSONArray("runs") ?: return ""
        return buildString {
            for (i in 0 until runs.length()) {
                append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
        }.trim()
    }

    suspend fun searchMedia(
        query: String,
        limit: Int = 20,
        applySmartRanking: Boolean = true
    ): Result<List<SearchResult>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext Result.failure(IllegalArgumentException("Enter a song or video name to search."))
            val cacheKey = "${trimmed.lowercase()}|$limit|$applySmartRanking"
            searchCache[cacheKey]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let {
                return@withContext Result.success(it.value)
            }

            if (applySmartRanking) {
                cancelActiveSearch()
            }

            // Fast HTTP path first (~350ms, no Python process needed & immune to yt-dlp search breaks)
            val httpFast = searchYoutubeHttpFast(trimmed, limit)
            if (httpFast.isNotEmpty()) {
                val ranked = if (applySmartRanking) {
                    httpFast.distinctBy { it.id }.sortedByDescending { scoreYoutubeCandidate(trimmed, it) }
                } else {
                    httpFast.distinctBy { it.id }
                }
                if (searchCache.size > 32) searchCache.clear()
                searchCache[cacheKey] = CacheEntry(ranked, System.currentTimeMillis() + SEARCH_CACHE_TTL_MS)
                return@withContext Result.success(ranked)
            }

            runCatching {
                val request = YoutubeDLRequest("ytsearch$limit:$trimmed").apply {
                    addOption("--dump-single-json")
                    addOption("--flat-playlist")
                    addOption("--no-warnings")
                    addOption("--no-check-certificates")
                    addOption("--socket-timeout", "8")
                }
                val procId = "teletube_search_${searchProcessSeq.incrementAndGet()}"
                if (applySmartRanking) {
                    activeSearchProcessId = procId
                }
                val response = try {
                    executeWithInitRetry {
                        YoutubeDL.getInstance().execute(request, procId)
                    }
                } catch (err: Throwable) {
                    if (isProcessIdConflictError(err)) {
                        val retryId = "teletube_search_${searchProcessSeq.incrementAndGet()}"
                        if (applySmartRanking) activeSearchProcessId = retryId
                        executeWithInitRetry {
                            YoutubeDL.getInstance().execute(request, retryId)
                        }
                    } else {
                        throw err
                    }
                } finally {
                    if (activeSearchProcessId == procId) {
                        activeSearchProcessId = null
                    }
                }
                val raw = response.out.trim()
                val jsonStart = raw.indexOf('{')
                if (jsonStart < 0) return@runCatching emptyList()

                val json = JSONObject(raw.substring(jsonStart))
                val entries = json.optJSONArray("entries") ?: return@runCatching emptyList()
                val rawResults = mutableListOf<SearchResult>()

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

                    rawResults += SearchResult(
                        id = id,
                        title = title,
                        channel = channel,
                        durationSeconds = duration,
                        thumbnailUrl = thumb,
                        url = rawUrl
                    )
                }
                val results = if (applySmartRanking) {
                    rawResults
                        .distinctBy { it.id }
                        .sortedByDescending { scoreYoutubeCandidate(trimmed, it) }
                } else {
                    rawResults.distinctBy { it.id }
                }
                if (searchCache.size > 32) searchCache.clear()
                searchCache[cacheKey] = CacheEntry(results, System.currentTimeMillis() + SEARCH_CACHE_TTL_MS)
                results
            }
        }

    fun buildJobRequest(
        job: DownloadJob,
        outputDir: File,
        overrideTargetUrl: String? = null,
        useFallbackProfile: Boolean = false
    ): YoutubeDLRequest {
        val numberPrefix = job.playlistIndex?.takeIf { it > 0 }?.let { idx ->
            val padWidth = if ((job.playlistTotal ?: 0) >= 100) 3 else 2
            "${idx.toString().padStart(padWidth, '0')} - "
        }.orEmpty()
        val cleanTrackTitle = job.spotifyTrack?.title?.trim()?.takeIf { it.isNotBlank() }
        val outputTemplate = if (cleanTrackTitle != null) {
            val safeFileTitle = cleanTrackTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(110)
            "${outputDir.absolutePath}/${numberPrefix}$safeFileTitle.%(ext)s"
        } else {
            "${outputDir.absolutePath}/${numberPrefix}%(title).110B.%(ext)s"
        }
        val target = overrideTargetUrl?.takeIf { it.startsWith("http") }
            ?: job.urlOrRef.trim().takeIf { it.startsWith("http") && !it.contains("open.spotify.com", true) }
            ?: job.spotifyTrack?.let { track ->
                val q = if (job.isVideo) track.videoSearchQuery else track.searchQuery
                "ytsearch1:$q"
            }
            ?: job.urlOrRef.trim()

        return YoutubeDLRequest(target).apply {
            addOption("--no-mtime")
            addOption("--no-playlist")
            addOption("--newline")
            addOption("--progress")
            addOption("--no-quiet")
            addOption("--progress-delta", "0.15")
            addOption("--progress-template", "download:TTPROG|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s|%(progress._percent_str)s")
            addOption("--concurrent-fragments", if (useFallbackProfile) "4" else "6")
            addOption("--http-chunk-size", "2M")
            addOption("--buffer-size", "32K")
            addOption("--socket-timeout", "15")
            addOption("--no-check-certificates")
            val poToken = appContext?.let { runCatching { TeleTubePreferences(it).getYoutubePoToken() }.getOrNull() }
                ?.takeIf { it.isNotBlank() }
            val baseClientArg = if (useFallbackProfile) {
                "youtube:player_client=tv,web_embedded,mweb"
            } else {
                "youtube:player_client=android_vr,mweb,web_safari"
            }
            val extractorArgs = if (poToken != null) "$baseClientArg;po_token=web+$poToken" else baseClientArg
            addOption("--extractor-args", extractorArgs)
            addOption("--retries", "3")
            addOption("--fragment-retries", "3")
            if (job.sponsorBlockEnabled) {
                addOption("--sponsorblock-remove", "sponsor,selfpromo,interaction")
            }
            if (job.embedLyricsEnabled) {
                addOption("--write-auto-subs")
                addOption("--sub-langs", "en.*,hi.*")
                addOption("--embed-subs")
                addOption("--embed-metadata")
            }
            addOption("-o", outputTemplate)

            if (useFallbackProfile) {
                if (job.isVideo || job.preset.category == MediaCategory.VIDEO) {
                    addOption("-f", "best[ext=mp4]/best")
                    addOption("--merge-output-format", "mp4")
                } else {
                    addOption("-x")
                    addOption("--audio-format", job.preset.audioFormat ?: "mp3")
                    addOption("--audio-quality", job.preset.audioQuality ?: "320K")
                    addOption("--embed-thumbnail")
                    addOption("--add-metadata")
                }
            } else if (!job.customFormatId.isNullOrBlank()) {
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

            // Full embedded ID3/MP4 tags for clean Artist / Album / Track N/M / Year library grouping
            val metaParts = mutableListOf<String>()
            val artist = (job.artistName ?: job.spotifyTrack?.artist)?.trim()?.takeIf { it.isNotBlank() }
            val album = (job.albumName ?: job.spotifyTrack?.album)?.trim()?.takeIf { it.isNotBlank() }
            val year = (job.releaseYear ?: job.spotifyTrack?.releaseYear)?.trim()?.takeIf { it.length == 4 }
            val trackTitle = job.spotifyTrack?.title?.trim()?.takeIf { it.isNotBlank() }
            if (trackTitle != null) {
                metaParts += "-metadata title=\"${trackTitle.replace("\"", "'")}\""
            }
            if (artist != null) {
                val safeArtist = artist.replace("\"", "'")
                metaParts += "-metadata artist=\"$safeArtist\""
                metaParts += "-metadata album_artist=\"$safeArtist\""
            }
            if (album != null) {
                metaParts += "-metadata album=\"${album.replace("\"", "'")}\""
            }
            if (year != null) {
                metaParts += "-metadata date=\"$year\""
            }
            job.playlistIndex?.takeIf { it > 0 }?.let { idx ->
                val tot = job.playlistTotal?.takeIf { it >= idx }
                metaParts += if (tot != null) "-metadata track=$idx/$tot" else "-metadata track=$idx"
            }
            if (metaParts.isNotEmpty()) {
                addOption("--postprocessor-args", "ffmpeg:${metaParts.joinToString(" ")}")
            }

            // Native yt-dlp concurrent fragment hooks preserve real 100ms progress output cleanly
        }
    }

    suspend fun downloadDirectHttpAudio(
        url: String,
        outputFile: File,
        onProgress: (ProgressSnapshot) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TeleTube/2.3 Android")
            }
            try {
                val code = conn.responseCode
                require(code in 200..299) { "HTTP $code downloading track" }
                val total = conn.contentLengthLong.takeIf { it > 0L } ?: 0L
                outputFile.parentFile?.mkdirs()
                val buf = ByteArray(128 * 1024)
                var downloaded = 0L
                var lastEmit = 0L
                var windowStart = System.currentTimeMillis()
                var windowBytes = 0L
                var speedBps = 0L

                conn.inputStream.use { input ->
                    outputFile.outputStream().use { out ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            downloaded += read
                            windowBytes += read
                            val now = System.currentTimeMillis()
                            if (now - windowStart >= 250L) {
                                val dt = (now - windowStart).coerceAtLeast(1L)
                                speedBps = (windowBytes * 1000L / dt).coerceAtLeast(0L)
                                windowStart = now
                                windowBytes = 0L
                            }
                            if (now - lastEmit >= 110L) {
                                lastEmit = now
                                val pct = if (total > 0L) (downloaded * 100f / total).coerceIn(0f, 100f) else 25f
                                val eta = if (total > downloaded && speedBps > 0L) ((total - downloaded) / speedBps) else -1L
                                onProgress(
                                    ProgressSnapshot(
                                        percent = pct,
                                        bytesDownloaded = downloaded,
                                        totalBytes = total,
                                        bytesPerSec = speedBps,
                                        etaSeconds = eta,
                                        phaseLine = if (total > 0L) "Downloading · ${pct.toInt()}%" else "Downloading direct stream…"
                                    )
                                )
                            }
                        }
                    }
                }
                onProgress(
                    ProgressSnapshot(
                        percent = 100f,
                        bytesDownloaded = downloaded,
                        totalBytes = downloaded.coerceAtLeast(total),
                        bytesPerSec = speedBps,
                        etaSeconds = 0L,
                        phaseLine = "Saving to library…"
                    )
                )
                outputFile
            } finally {
                conn.disconnect()
            }
        }
    }

    fun parseProgressLine(line: String, fallbackPercent: Float, fallbackEta: Long): ProgressSnapshot? {
        val trimmed = line.trim()
        if (trimmed.isBlank()) return null

        val ttIdx = trimmed.indexOf("TTPROG|")
        if (ttIdx >= 0) {
            val parts = trimmed.substring(ttIdx).split('|')
            if (parts.size >= 7) {
                val dl = parts[1].toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
                val totalExact = parts[2].toDoubleOrNull()?.toLong()?.takeIf { it > 0L }
                val totalEst = parts[3].toDoubleOrNull()?.toLong()?.takeIf { it > 0L }
                val total = totalExact ?: totalEst ?: 0L
                val speed = parts[4].toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
                val eta = parts[5].toDoubleOrNull()?.toLong()?.takeIf { it >= 0L } ?: fallbackEta
                val pctFromStr = parts[6].replace("%", "").trim().toFloatOrNull()
                val pct = when {
                    pctFromStr != null -> pctFromStr
                    total > 0L -> (dl * 100f / total)
                    else -> fallbackPercent
                }.coerceIn(0f, 100f)
                return ProgressSnapshot(
                    percent = pct,
                    bytesDownloaded = dl,
                    totalBytes = total,
                    bytesPerSec = speed,
                    etaSeconds = eta,
                    phaseLine = if (pct >= 99.5f) "Finalizing file…" else "Downloading · ${pct.toInt()}%"
                )
            }
        }

        val m = stdProgressRegex.find(trimmed)
        if (m != null) {
            val pct = m.groupValues[1].toFloatOrNull()?.coerceIn(0f, 100f) ?: fallbackPercent
            val total = parseUnitBytes(m.groupValues[2], m.groupValues[3])
            val dl = if (total > 0L) (total * (pct / 100f)).toLong() else 0L
            val speed = if (m.groupValues[4].isNotBlank()) parseUnitBytes(m.groupValues[4], m.groupValues[5]) else 0L
            val eta = parseEtaClock(m.groupValues[6]).takeIf { it >= 0L } ?: fallbackEta
            return ProgressSnapshot(
                percent = pct,
                bytesDownloaded = dl,
                totalBytes = total,
                bytesPerSec = speed,
                etaSeconds = eta,
                phaseLine = if (pct >= 99.5f) "Finalizing file…" else "Downloading · ${pct.toInt()}%"
            )
        }

        val am = aria2ProgressRegex.find(trimmed)
        if (am != null) {
            val dl = parseUnitBytes(am.groupValues[1], am.groupValues[2])
            val total = parseUnitBytes(am.groupValues[3], am.groupValues[4])
            val pct = am.groupValues[5].toFloatOrNull()?.coerceIn(0f, 100f) ?: fallbackPercent
            val speed = parseUnitBytes(am.groupValues[6], am.groupValues[7])
            return ProgressSnapshot(
                percent = pct,
                bytesDownloaded = dl,
                totalBytes = total,
                bytesPerSec = speed,
                etaSeconds = fallbackEta,
                phaseLine = "Downloading · ${pct.toInt()}%"
            )
        }

        if (trimmed.contains("[youtube]", true) || trimmed.contains("[info]", true) || trimmed.contains("Destination:", true)) {
            return ProgressSnapshot(
                percent = fallbackPercent.coerceAtLeast(1f),
                bytesDownloaded = 0L,
                totalBytes = 0L,
                bytesPerSec = 0L,
                etaSeconds = fallbackEta,
                phaseLine = if (trimmed.contains("Destination:", true)) "Starting transfer…" else "Preparing stream…"
            )
        }

        if (trimmed.contains("[ExtractAudio]", true) || trimmed.contains("[ffmpeg]", true) || trimmed.contains("[Merger]", true)) {
            return ProgressSnapshot(
                percent = fallbackPercent.coerceAtLeast(96f),
                bytesDownloaded = 0L,
                totalBytes = 0L,
                bytesPerSec = 0L,
                etaSeconds = 0L,
                phaseLine = if (trimmed.contains("[ExtractAudio]", true)) "Converting audio…" else "Merging streams…"
            )
        }

        if (trimmed.contains("[Metadata]", true) || trimmed.contains("[EmbedThumbnail]", true)) {
            return ProgressSnapshot(
                percent = fallbackPercent.coerceAtLeast(98f),
                bytesDownloaded = 0L,
                totalBytes = 0L,
                bytesPerSec = 0L,
                etaSeconds = 0L,
                phaseLine = "Tagging album & artwork…"
            )
        }

        return null
    }

    private fun parseUnitBytes(numStr: String, unitStr: String): Long {
        val value = numStr.toDoubleOrNull() ?: return 0L
        return when (unitStr.uppercase()) {
            "GIB", "GB" -> (value * 1024 * 1024 * 1024).toLong()
            "MIB", "MB" -> (value * 1024 * 1024).toLong()
            "KIB", "KB" -> (value * 1024).toLong()
            else -> value.toLong()
        }.coerceAtLeast(0L)
    }

    private fun parseEtaClock(raw: String): Long {
        if (raw.isBlank()) return -1L
        val segs = raw.split(':').mapNotNull { it.toLongOrNull() }
        return when (segs.size) {
            2 -> segs[0] * 60 + segs[1]
            3 -> segs[0] * 3600 + segs[1] * 60 + segs[2]
            else -> -1L
        }
    }

    fun defaultSelectableFormats(durationSeconds: Long?): List<MediaFormatOption> {
        val dur = (durationSeconds ?: 210L).coerceAtLeast(30L)
        return listOf(
            MediaFormatOption(
                formatId = "preset_flac",
                label = "FLAC Lossless",
                extension = "flac",
                isVideo = false,
                resolution = "Lossless",
                approxSizeBytes = dur * 115_000L,
                streamUrl = null,
                preset = OutputPreset.AUDIO_FLAC
            ),
            MediaFormatOption(
                formatId = "preset_opus_160",
                label = "Opus 160 kbps",
                extension = "opus",
                isVideo = false,
                resolution = "Audio",
                approxSizeBytes = dur * 20_000L,
                streamUrl = null,
                preset = OutputPreset.AUDIO_OPUS_160
            ),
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
        picked += MediaFormatOption("preset_flac", "FLAC Lossless", "flac", false, "Lossless", dur * 115_000L, bestAudioUrl, OutputPreset.AUDIO_FLAC)
        picked += MediaFormatOption("preset_opus_160", "Opus 160 kbps", "opus", false, "Audio", dur * 20_000L, bestAudioUrl, OutputPreset.AUDIO_OPUS_160)
        picked += MediaFormatOption("preset_mp3_320", "MP3 320 kbps", "mp3", false, "Audio", dur * 40_000L, bestAudioUrl, OutputPreset.AUDIO_MP3_320)
        picked += MediaFormatOption("preset_m4a", "M4A Best Audio", "m4a", false, "Audio", audioSize ?: dur * 24_000L, bestAudioUrl, OutputPreset.AUDIO_M4A)
        picked += MediaFormatOption("preset_mp4_1080", "MP4 1080p HD", "mp4", true, "1080p", size1080 ?: dur * 420_000L, best1080Url, OutputPreset.VIDEO_1080P)
        picked += MediaFormatOption("preset_mp4_720", "MP4 720p", "mp4", true, "720p", size720 ?: dur * 210_000L, best720Url, OutputPreset.VIDEO_720P)
        picked += MediaFormatOption("preset_mp4_480", "MP4 480p Saver", "mp4", true, "480p", size480 ?: dur * 95_000L, best480Url, OutputPreset.VIDEO_480P)
        return picked
    }

    fun filterPlaylistEntries(
        entries: List<PlaylistEntryPreview>,
        options: BatchFilterOptions,
        existingTitlesLower: Set<String> = emptySet()
    ): List<PlaylistEntryPreview> {
        val include = options.includeKeyword.trim().lowercase()
        val exclude = options.excludeKeyword.trim().lowercase()
        return entries.filter { entry ->
            val titleLower = entry.title.lowercase()
            val channelLower = entry.channel.lowercase()
            val dur = entry.durationSeconds
            if (options.minDurationSeconds > 0L && dur != null && dur < options.minDurationSeconds) return@filter false
            if (options.maxDurationSeconds > 0L && dur != null && dur > options.maxDurationSeconds) return@filter false
            if (include.isNotBlank() && !titleLower.contains(include) && !channelLower.contains(include)) return@filter false
            if (exclude.isNotBlank() && (titleLower.contains(exclude) || channelLower.contains(exclude))) return@filter false
            if (options.hideAlreadyDownloaded && existingTitlesLower.any { it.contains(titleLower) || titleLower.contains(it) }) return@filter false
            if (options.mediaType == BatchMediaTypeFilter.AUDIO && titleLower.contains("4k video")) return@filter true
            true
        }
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
