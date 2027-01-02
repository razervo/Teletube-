package com.teletube.app.engine

import android.content.Context
import android.net.Uri
import com.teletube.app.model.TorrentFileEntry
import com.teletube.app.model.TorrentInspectionState
import com.teletube.app.model.TorrentSearchResult
import com.yausername.aria2c.Aria2c
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object TorrentEngine {

    data class ProgressUpdate(
        val percent: Float,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val bytesPerSec: Long,
        val etaSeconds: Long,
        val connections: Int,
        val seeders: Int,
        val phaseLine: String
    )

    private val mediaExtensions = setOf(
        "mp3", "m4a", "flac", "opus", "ogg", "wav", "aac",
        "mp4", "mkv", "webm", "mov", "avi"
    )

    private val defaultTrackers = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://tracker.bittor.pw:1337/announce",
        "udp://public.popcorn-tracker.org:6969/announce",
        "https://tracker.tamersunion.org:443/announce"
    )

    private val activeProcesses = ConcurrentHashMap<String, Process>()
    private val searchCache = ConcurrentHashMap<String, List<TorrentSearchResult>>()
    private val fileListCache = ConcurrentHashMap<String, List<TorrentFileEntry>>()

    private val summaryRegex = Regex(
        """\[#[^\s]+\s+([\d.]+)([KMG]?i?B)/([\d.]+)([KMG]?i?B)\((\d+)%\)\s+CN:(\d+)(?:\s+SD:(\d+))?.*?DL:([\d.]+)([KMG]?i?B)(?:\s+ETA:([^\]]+))?""",
        RegexOption.IGNORE_CASE
    )
    private val magnetNameRegex = Regex("""(?:^|[?&])dn=([^&]+)""", RegexOption.IGNORE_CASE)
    private val magnetHashRegex = Regex("""btih:([A-Fa-f0-9]{40}|[A-Za-z2-7]{32})""", RegexOption.IGNORE_CASE)

    fun isMagnetUri(raw: String): Boolean =
        raw.trim().startsWith("magnet:?", ignoreCase = true)

    fun isTorrentUrl(raw: String): Boolean {
        val clean = raw.trim().lowercase()
        return clean.startsWith("http") && (clean.endsWith(".torrent") || clean.contains(".torrent?"))
    }

    fun extractMagnetTitle(magnetUri: String): String {
        val encoded = magnetNameRegex.find(magnetUri)?.groupValues?.getOrNull(1)
        if (!encoded.isNullOrBlank()) {
            return runCatching {
                java.net.URLDecoder.decode(encoded, "UTF-8").trim()
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Torrent Download"
        }
        val hash = extractInfoHash(magnetUri)
        return if (hash.isNotBlank()) "Torrent ${hash.take(8)}" else "Torrent Download"
    }

    fun extractInfoHash(magnetUri: String): String =
        magnetHashRegex.find(magnetUri)?.groupValues?.getOrNull(1)?.lowercase().orEmpty()

    fun cancel(jobId: String) {
        activeProcesses.remove(jobId)?.let { proc ->
            runCatching { proc.destroyForcibly() }
        }
    }

    private fun resolveAria2Executable(context: Context): File? {
        runCatching { Aria2c.getInstance().init(context.applicationContext) }
        val candidates = listOf(
            File(context.applicationInfo.nativeLibraryDir, "libaria2c.so"),
            File(context.applicationInfo.nativeLibraryDir, "aria2c"),
            File(context.filesDir, "youtubedl-android/packages/aria2c/usr/bin/aria2c"),
            File(context.noBackupFilesDir, "youtubedl-android/packages/aria2c/usr/bin/aria2c")
        )
        candidates.firstOrNull { it.exists() && it.isFile }?.let { file ->
            if (!file.canExecute()) runCatching { file.setExecutable(true) }
            return file
        }
        val walked = sequenceOf(context.filesDir, context.noBackupFilesDir)
            .flatMap { root -> root.walkTopDown().maxDepth(6) }
            .firstOrNull { it.isFile && (it.name == "libaria2c.so" || it.name == "aria2c") }
        if (walked != null && !walked.canExecute()) {
            runCatching { walked.setExecutable(true) }
        }
        return walked
    }

    private fun findLibrarySearchDir(context: Context, binary: File): String {
        val paths = linkedSetOf(context.applicationInfo.nativeLibraryDir)
        binary.parentFile?.parentFile?.let { usr ->
            val lib = File(usr, "lib")
            if (lib.exists()) paths += lib.absolutePath
        }
        return paths.filter { it.isNotBlank() }.joinToString(":")
    }

    suspend fun searchTorrents(query: String, limit: Int = 20): Result<List<TorrentSearchResult>> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.length < 2) return@withContext Result.success(emptyList())
            val key = "${clean.lowercase()}|$limit"
            searchCache[key]?.let { return@withContext Result.success(it) }

            runCatching {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                // Categories 100 (Audio) and 200 (Video) — avoids unrelated software/spam
                val url = "https://apibay.org/q.php?q=$encoded&cat=100,200"
                val body = httpGetString(url, timeoutMs = 7_500)
                val arr = JSONArray(body)
                val results = mutableListOf<TorrentSearchResult>()
                for (i in 0 until arr.length()) {
                    if (results.size >= limit) break
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name").trim()
                    val hash = obj.optString("info_hash").trim().lowercase()
                    if (id.isBlank() || id == "0" || name.isBlank() || hash.length < 32 || hash.all { it == '0' }) {
                        continue
                    }
                    val size = obj.optString("size").toLongOrNull() ?: obj.optLong("size", 0L)
                    val seeders = obj.optString("seeders").toIntOrNull() ?: obj.optInt("seeders", 0)
                    val leechers = obj.optString("leechers").toIntOrNull() ?: obj.optInt("leechers", 0)
                    val numFiles = obj.optString("num_files").toIntOrNull() ?: obj.optInt("num_files", 0)
                    val cat = obj.optString("category")
                    val categoryHint = when {
                        cat.startsWith("1") -> "Audio"
                        cat.startsWith("2") -> "Video"
                        else -> "Media"
                    }
                    val trackerParams = defaultTrackers.joinToString("&") {
                        "tr=${URLEncoder.encode(it, "UTF-8")}"
                    }
                    val magnet = "magnet:?xt=urn:btih:$hash&dn=${URLEncoder.encode(name, "UTF-8")}&$trackerParams"
                    results += TorrentSearchResult(
                        id = "apibay_$id",
                        title = name,
                        infoHash = hash,
                        magnetUri = magnet,
                        totalSizeBytes = size,
                        seeders = seeders,
                        leechers = leechers,
                        indexer = "Torrent Index",
                        categoryHint = categoryHint,
                        fileCount = numFiles
                    )
                }
                val sorted = results.sortedByDescending { it.seeders }
                if (sorted.isNotEmpty()) {
                    if (searchCache.size > 24) searchCache.clear()
                    searchCache[key] = sorted
                }
                sorted
            }
        }

    suspend fun inspectSearchResult(context: Context, result: TorrentSearchResult): Result<TorrentInspectionState> =
        withContext(Dispatchers.IO) {
            fileListCache[result.infoHash]?.takeIf { it.isNotEmpty() }?.let { cached ->
                return@withContext Result.success(
                    TorrentInspectionState(
                        title = result.title,
                        infoHash = result.infoHash,
                        magnetOrPath = result.magnetUri,
                        totalSizeBytes = cached.sumOf { it.sizeBytes }.coerceAtLeast(result.totalSizeBytes),
                        files = cached
                    )
                )
            }

            // 1. Fast API file-list lookup for indexer results
            if (result.id.startsWith("apibay_")) {
                val rawId = result.id.removePrefix("apibay_")
                val apiFiles = runCatching { fetchApibayFileList(rawId) }.getOrNull().orEmpty()
                if (apiFiles.isNotEmpty()) {
                    fileListCache[result.infoHash] = apiFiles
                    return@withContext Result.success(
                        TorrentInspectionState(
                            title = result.title,
                            infoHash = result.infoHash,
                            magnetOrPath = result.magnetUri,
                            totalSizeBytes = apiFiles.sumOf { it.sizeBytes }.coerceAtLeast(result.totalSizeBytes),
                            files = apiFiles
                        )
                    )
                }
            }

            // 2. Fallback: fetch .torrent metadata via bundled aria2c DHT/PEX
            inspectMagnetWithAria2(context, result.magnetUri, fallbackTitle = result.title)
        }

    suspend fun inspectLocalTorrentUri(context: Context, uri: Uri): Result<TorrentInspectionState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not open the selected .torrent file.")
                val parsed = parseTorrentBytes(bytes)
                val destDir = File(context.cacheDir, "torrent_files").apply { mkdirs() }
                val savedFile = File(destDir, "${parsed.infoHash.ifBlank { System.currentTimeMillis().toString() }}.torrent")
                savedFile.writeBytes(bytes)
                if (parsed.infoHash.isNotBlank() && parsed.files.isNotEmpty()) {
                    fileListCache[parsed.infoHash] = parsed.files
                }
                parsed.copy(
                    magnetOrPath = savedFile.absolutePath,
                    isLocalTorrentFile = true
                )
            }
        }

    suspend fun inspectMagnetWithAria2(
        context: Context,
        magnetOrUrl: String,
        fallbackTitle: String? = null
    ): Result<TorrentInspectionState> = withContext(Dispatchers.IO) {
        val hash = extractInfoHash(magnetOrUrl)
        val title = fallbackTitle ?: extractMagnetTitle(magnetOrUrl)
        if (hash.isNotBlank()) {
            fileListCache[hash]?.takeIf { it.isNotEmpty() }?.let { cached ->
                return@withContext Result.success(
                    TorrentInspectionState(
                        title = title,
                        infoHash = hash,
                        magnetOrPath = magnetOrUrl,
                        totalSizeBytes = cached.sumOf { it.sizeBytes },
                        files = cached
                    )
                )
            }
        }

        if (isTorrentUrl(magnetOrUrl)) {
            val direct = runCatching {
                val bytes = httpGetBytes(magnetOrUrl, timeoutMs = 10_000)
                val parsed = parseTorrentBytes(bytes)
                val destDir = File(context.cacheDir, "torrent_files").apply { mkdirs() }
                val saved = File(destDir, "${parsed.infoHash.ifBlank { System.currentTimeMillis().toString() }}.torrent")
                saved.writeBytes(bytes)
                parsed.copy(magnetOrPath = saved.absolutePath, isLocalTorrentFile = true)
            }
            if (direct.isSuccess) return@withContext direct
        }

        val binary = resolveAria2Executable(context)
            ?: return@withContext Result.failure(IllegalStateException("Built-in aria2c engine is not initialized yet."))

        runCatching {
            val metaDir = File(context.cacheDir, "torrent_meta_${System.currentTimeMillis()}").apply { mkdirs() }
            try {
                val args = mutableListOf(
                    binary.absolutePath,
                    "--dir=${metaDir.absolutePath}",
                    "--bt-metadata-only=true",
                    "--bt-save-metadata=true",
                    "--enable-dht=true",
                    "--enable-peer-exchange=true",
                    "--bt-enable-lpd=true",
                    "--bt-stop-timeout=22",
                    "--bt-tracker=${defaultTrackers.joinToString(",")}",
                    "--allow-overwrite=true",
                    magnetOrUrl
                )
                val pb = ProcessBuilder(args).apply {
                    redirectErrorStream(true)
                    environment()["LD_LIBRARY_PATH"] = findLibrarySearchDir(context, binary)
                }
                val proc = pb.start()
                proc.inputStream.bufferedReader().use { r ->
                    while (r.readLine() != null) { /* drain */ }
                }
                proc.waitFor(24, TimeUnit.SECONDS)
                if (proc.isAlive) proc.destroyForcibly()

                val torrentFile = metaDir.listFiles()?.firstOrNull { it.extension.equals("torrent", ignoreCase = true) }
                    ?: error("No peers responded in time to resolve the torrent file list. You can still retry or open a .torrent file.")

                val bytes = torrentFile.readBytes()
                val parsed = parseTorrentBytes(bytes)
                val persistedDir = File(context.cacheDir, "torrent_files").apply { mkdirs() }
                val persisted = File(persistedDir, "${parsed.infoHash.ifBlank { System.currentTimeMillis().toString() }}.torrent")
                persisted.writeBytes(bytes)
                if (parsed.infoHash.isNotBlank() && parsed.files.isNotEmpty()) {
                    fileListCache[parsed.infoHash] = parsed.files
                }
                parsed.copy(
                    magnetOrPath = persisted.absolutePath,
                    isLocalTorrentFile = true
                )
            } finally {
                metaDir.deleteRecursively()
            }
        }
    }

    suspend fun downloadTorrentWithAria2(
        context: Context,
        jobId: String,
        magnetOrTorrentPath: String,
        stagingDir: File,
        selectedFileIndices: String?,
        onProgress: (ProgressUpdate) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val binary = resolveAria2Executable(context)
            ?: return@withContext Result.failure(IllegalStateException("Built-in aria2c engine is not ready yet."))

        runCatching {
            stagingDir.mkdirs()
            val args = mutableListOf(
                binary.absolutePath,
                "--dir=${stagingDir.absolutePath}",
                "--seed-time=0",
                "--follow-torrent=true",
                "--enable-dht=true",
                "--enable-peer-exchange=true",
                "--bt-enable-lpd=true",
                "--summary-interval=1",
                "--console-log-level=notice",
                "--bt-stop-timeout=120",
                "--bt-tracker=${defaultTrackers.joinToString(",")}",
                "--allow-overwrite=true",
                "--continue=true"
            )
            if (!selectedFileIndices.isNullOrBlank()) {
                args += "--select-file=$selectedFileIndices"
            }
            args += magnetOrTorrentPath

            val pb = ProcessBuilder(args).apply {
                redirectErrorStream(true)
                environment()["LD_LIBRARY_PATH"] = findLibrarySearchDir(context, binary)
            }
            val proc = pb.start()
            activeProcesses[jobId] = proc
            val tailLines = ArrayDeque<String>(12)
            try {
                proc.inputStream.bufferedReader().use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        val trimmed = line.trim()
                        if (trimmed.isBlank()) continue
                        if (tailLines.size >= 12) tailLines.removeFirst()
                        tailLines.addLast(trimmed)
                        parseAria2ProgressLine(trimmed)?.let(onProgress)
                    }
                }
                val code = proc.waitFor()
                if (code != 0) {
                    val reason = tailLines.lastOrNull { it.contains("error", true) || it.contains("exception", true) }
                        ?: "aria2c torrent transfer stopped (code $code)."
                    error(reason)
                }
            } finally {
                activeProcesses.remove(jobId)
                if (proc.isAlive) proc.destroyForcibly()
            }
        }
    }

    private fun parseAria2ProgressLine(line: String): ProgressUpdate? {
        val m = summaryRegex.find(line) ?: return null
        val dlNum = m.groupValues[1].toDoubleOrNull() ?: 0.0
        val dlUnit = m.groupValues[2]
        val totNum = m.groupValues[3].toDoubleOrNull() ?: 0.0
        val totUnit = m.groupValues[4]
        val pct = m.groupValues[5].toFloatOrNull() ?: 0f
        val conns = m.groupValues[6].toIntOrNull() ?: 0
        val seeds = m.groupValues[7].toIntOrNull() ?: 0
        val spdNum = m.groupValues[8].toDoubleOrNull() ?: 0.0
        val spdUnit = m.groupValues[9]
        val etaStr = m.groupValues[10]

        val dlBytes = toBytes(dlNum, dlUnit)
        val totalBytes = toBytes(totNum, totUnit)
        val speedBps = toBytes(spdNum, spdUnit)
        val etaSec = parseEta(etaStr)
        val peerNote = buildString {
            append("Downloading · ")
            if (seeds > 0) append("$seeds seeds") else append("$conns peers")
        }
        return ProgressUpdate(
            percent = pct.coerceIn(0f, 100f),
            bytesDownloaded = dlBytes,
            totalBytes = totalBytes,
            bytesPerSec = speedBps,
            etaSeconds = etaSec,
            connections = conns,
            seeders = seeds,
            phaseLine = peerNote
        )
    }

    private fun parseEta(raw: String): Long {
        if (raw.isBlank()) return -1L
        var total = 0L
        Regex("""(\d+)([hms])""").findAll(raw.lowercase()).forEach { match ->
            val v = match.groupValues[1].toLongOrNull() ?: 0L
            when (match.groupValues[2]) {
                "h" -> total += v * 3600L
                "m" -> total += v * 60L
                "s" -> total += v
            }
        }
        return if (total > 0L) total else -1L
    }

    private fun toBytes(num: Double, unit: String): Long {
        val factor = when (unit.lowercase()) {
            "gib", "gb" -> 1024.0 * 1024.0 * 1024.0
            "mib", "mb" -> 1024.0 * 1024.0
            "kib", "kb" -> 1024.0
            else -> 1.0
        }
        return (num * factor).toLong().coerceAtLeast(0L)
    }

    private fun fetchApibayFileList(rawId: String): List<TorrentFileEntry> {
        val body = httpGetString("https://apibay.org/f.php?id=$rawId", timeoutMs = 6_500)
        val arr = JSONArray(body)
        val out = mutableListOf<TorrentFileEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val pathName = when {
                obj.has("name") && obj.optJSONArray("name") != null ->
                    obj.optJSONArray("name")?.optString(0).orEmpty()
                else -> obj.optString("name")
            }.trim()
            if (pathName.isBlank()) continue
            val size = when {
                obj.has("size") && obj.optJSONArray("size") != null ->
                    obj.optJSONArray("size")?.optLong(0, 0L) ?: 0L
                else -> obj.optLong("size", 0L)
            }
            val fileName = pathName.substringAfterLast('/')
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val isMedia = ext in mediaExtensions
            out += TorrentFileEntry(
                index = i + 1,
                path = pathName,
                name = fileName,
                extension = ext.ifBlank { "file" },
                sizeBytes = size,
                isMedia = isMedia,
                selected = isMedia || out.isEmpty()
            )
        }
        return out
    }

    private fun httpGetString(urlStr: String, timeoutMs: Int): String =
        httpGetBytes(urlStr, timeoutMs).toString(Charsets.UTF_8)

    private fun httpGetBytes(urlStr: String, timeoutMs: Int): ByteArray {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TeleTube/3.0 Android")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code from $urlStr")
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    // --- Pure Kotlin BEncode Parser for .torrent file lists & SHA-1 info_hash ---

    private fun parseTorrentBytes(bytes: ByteArray): TorrentInspectionState {
        var pos = 0
        var infoStart = -1
        var infoEnd = -1

        fun readValue(captureInfo: Boolean = false): Any? {
            if (pos >= bytes.size) return null
            return when (val ch = bytes[pos].toInt().toChar()) {
                'i' -> {
                    pos++
                    val end = indexOfByte(bytes, 'e'.code.toByte(), pos)
                    if (end < 0) error("Invalid bencode integer")
                    val v = String(bytes, pos, end - pos, Charsets.US_ASCII).toLongOrNull() ?: 0L
                    pos = end + 1
                    v
                }
                'l' -> {
                    pos++
                    val list = mutableListOf<Any?>()
                    while (pos < bytes.size && bytes[pos] != 'e'.code.toByte()) {
                        list += readValue(false)
                    }
                    if (pos < bytes.size) pos++
                    list
                }
                'd' -> {
                    pos++
                    val map = LinkedHashMap<String, Any?>()
                    while (pos < bytes.size && bytes[pos] != 'e'.code.toByte()) {
                        val keyBytes = readValue(false) as? ByteArray ?: error("Invalid dict key")
                        val key = String(keyBytes, Charsets.UTF_8)
                        val vStart = pos
                        val value = readValue(false)
                        if (captureInfo && key == "info") {
                            infoStart = vStart
                            infoEnd = pos
                        }
                        map[key] = value
                    }
                    if (pos < bytes.size) pos++
                    map
                }
                else -> {
                    if (!ch.isDigit()) error("Invalid bencode token at $pos")
                    val colon = indexOfByte(bytes, ':'.code.toByte(), pos)
                    if (colon < 0) error("Invalid bencode byte string")
                    val len = String(bytes, pos, colon - pos, Charsets.US_ASCII).toIntOrNull() ?: 0
                    val start = colon + 1
                    val end = (start + len).coerceAtMost(bytes.size)
                    pos = end
                    bytes.copyOfRange(start, end)
                }
            }
        }

        val root = readValue(captureInfo = true) as? Map<*, *>
            ?: error("Not a valid .torrent file.")
        val info = root["info"] as? Map<*, *>
            ?: error("Torrent metadata missing info dictionary.")

        val infoHash = if (infoStart >= 0 && infoEnd > infoStart) {
            val digest = MessageDigest.getInstance("SHA-1").digest(bytes.copyOfRange(infoStart, infoEnd))
            digest.joinToString("") { "%02x".format(it) }
        } else ""

        val title = (info["name"] as? ByteArray)?.let { String(it, Charsets.UTF_8) }
            ?.takeIf { it.isNotBlank() } ?: "Torrent Package"

        val entries = mutableListOf<TorrentFileEntry>()
        val rawFiles = info["files"] as? List<*>
        if (rawFiles != null && rawFiles.isNotEmpty()) {
            rawFiles.forEachIndexed { idx, rawEntry ->
                val fMap = rawEntry as? Map<*, *> ?: return@forEachIndexed
                val size = (fMap["length"] as? Long) ?: 0L
                val pathParts = (fMap["path"] as? List<*>)
                    ?.mapNotNull { (it as? ByteArray)?.let { b -> String(b, Charsets.UTF_8) } }
                    .orEmpty()
                val relPath = pathParts.joinToString("/").ifBlank { "file_${idx + 1}" }
                val fileName = pathParts.lastOrNull() ?: relPath
                val ext = fileName.substringAfterLast('.', "").lowercase()
                val isMedia = ext in mediaExtensions
                entries += TorrentFileEntry(
                    index = idx + 1,
                    path = relPath,
                    name = fileName,
                    extension = ext.ifBlank { "file" },
                    sizeBytes = size,
                    isMedia = isMedia,
                    selected = isMedia || rawFiles.size == 1
                )
            }
        } else {
            val size = (info["length"] as? Long) ?: 0L
            val ext = title.substringAfterLast('.', "").lowercase()
            val isMedia = ext in mediaExtensions
            entries += TorrentFileEntry(
                index = 1,
                path = title,
                name = title,
                extension = ext.ifBlank { "file" },
                sizeBytes = size,
                isMedia = isMedia,
                selected = true
            )
        }

        // Fallback: if no audio/video files detected, keep all selected so user can still pick
        val finalFiles = if (entries.none { it.selected } && entries.isNotEmpty()) {
            entries.map { it.copy(selected = true) }
        } else {
            entries
        }

        return TorrentInspectionState(
            title = title,
            infoHash = infoHash,
            magnetOrPath = "",
            totalSizeBytes = finalFiles.sumOf { it.sizeBytes },
            files = finalFiles,
            isLoading = false
        )
    }

    private fun indexOfByte(arr: ByteArray, target: Byte, start: Int): Int {
        for (i in start until arr.size) {
            if (arr[i] == target) return i
        }
        return -1
    }
}
