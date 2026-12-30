package com.teletube.app.player

import android.content.Context
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.model.LibraryEntry
import com.teletube.app.model.LyricLine
import com.teletube.app.model.TrackLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Resolves synced (.lrc) or plain-text lyrics from:
 * 1. Sidecar .lrc file next to local media (instant offline)
 * 2. Cached lyrics in TeleTubePreferences
 * 3. Public LRCLIB HTTPS API (no API key required)
 */
object LyricsRepository {

    private val lrcLineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?](.*)""")
    private val noiseRegex = Regex(
        """(?i)\s*(\(|\[)\s*(official\s*(music\s*)?(video|audio|lyric(s)?|visualizer)|lyrics?|hd|4k|hq|remaster(ed)?|feat\.?[^)\]]*|ft\.?[^)\]]*)\s*(\)|\])"""
    )
    private val trackNumberPrefixRegex = Regex("""^\d{1,3}\s*[-._]\s*""")

    suspend fun loadLyrics(context: Context, item: LibraryEntry.MediaFile): TrackLyrics? =
        withContext(Dispatchers.IO) {
            val prefs = TeleTubePreferences(context)

            // 1. Check sidecar .lrc file beside local audio/video
            item.file?.let { mediaFile ->
                val sidecar = File(mediaFile.parentFile, "${mediaFile.nameWithoutExtension}.lrc")
                if (sidecar.exists() && sidecar.canRead()) {
                    val raw = runCatching { sidecar.readText(Charsets.UTF_8) }.getOrNull()
                    val parsed = raw?.let { parseLrcOrPlain(item.id, it, "Local .lrc") }
                    if (parsed != null) return@withContext parsed
                }
            }

            // 2. Check cached lyrics
            prefs.getCachedLyrics(item.id)?.let { cached ->
                val parsed = parseLrcOrPlain(item.id, cached, "Saved")
                if (parsed != null) return@withContext parsed
            }

            // 3. Query public LRCLIB API
            val (artist, title) = extractArtistAndTitle(item.name.substringBeforeLast('.'), item.sourceChannelTitle)
            if (title.isBlank()) return@withContext null

            val remote = fetchFromLrcLibGet(artist, title, item.durationSeconds)
                ?: fetchFromLrcLibSearch(if (artist.isNotBlank()) "$artist $title" else title)

            if (remote != null) {
                val (rawContent, synced) = remote
                val parsed = parseLrcOrPlain(
                    trackId = item.id,
                    raw = rawContent,
                    source = if (synced) "LRCLIB · Synced" else "LRCLIB"
                )
                if (parsed != null) {
                    prefs.saveCachedLyrics(item.id, rawContent)
                    return@withContext parsed
                }
            }
            null
        }

    private fun extractArtistAndTitle(rawName: String, channelHint: String?): Pair<String, String> {
        val cleaned = rawName
            .replace(trackNumberPrefixRegex, "")
            .replace(noiseRegex, "")
            .replace("_", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val parts = cleaned.split(Regex("""\s+[-–—]\s+"""), limit = 2)
        return if (parts.size == 2 && parts[0].length in 2..40) {
            parts[0].trim() to parts[1].trim()
        } else {
            val safeArtist = channelHint
                ?.takeIf {
                    it.isNotBlank() &&
                        !it.equals("TeleTube Cloud", true) &&
                        !it.equals("Saved Messages", true) &&
                        !it.equals("Telegram", true) &&
                        !it.equals("Local file", true)
                }
                ?.removeSuffix(" - Topic")
                ?.trim()
                .orEmpty()
            safeArtist to cleaned
        }
    }

    private fun fetchFromLrcLibGet(
        artist: String,
        title: String,
        durationSec: Long?
    ): Pair<String, Boolean>? = runCatching {
        val params = buildList {
            add("track_name=${enc(title)}")
            if (artist.isNotBlank()) add("artist_name=${enc(artist)}")
            if (durationSec != null && durationSec > 0L) add("duration=$durationSec")
        }.joinToString("&")
        val body = httpGet("https://lrclib.net/api/get?$params") ?: return@runCatching null
        val json = JSONObject(body)
        extractFromLrcJson(json)
    }.getOrNull()

    private fun fetchFromLrcLibSearch(query: String): Pair<String, Boolean>? = runCatching {
        val body = httpGet("https://lrclib.net/api/search?q=${enc(query)}") ?: return@runCatching null
        val arr = JSONArray(body)
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val extracted = extractFromLrcJson(obj)
            if (extracted != null) return@runCatching extracted
        }
        null
    }.getOrNull()

    private fun extractFromLrcJson(obj: JSONObject): Pair<String, Boolean>? {
        val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() }
        if (synced != null) return synced to true
        val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() }
        if (plain != null) return plain to false
        return null
    }

    fun parseLrcOrPlain(trackId: String, raw: String, source: String): TrackLyrics? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        val syncedLines = mutableListOf<LyricLine>()
        val rawLines = trimmed.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        for (line in rawLines) {
            val match = lrcLineRegex.matchEntire(line) ?: continue
            val min = match.groupValues[1].toLongOrNull() ?: continue
            val sec = match.groupValues[2].toLongOrNull() ?: continue
            val fracStr = match.groupValues[3]
            val fracMs = when (fracStr.length) {
                0 -> 0L
                1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                else -> (fracStr.take(3).toLongOrNull() ?: 0L)
            }
            val text = match.groupValues[4].trim()
            if (text.isNotBlank()) {
                syncedLines += LyricLine(
                    timestampMs = min * 60_000L + sec * 1_000L + fracMs,
                    text = text
                )
            }
        }

        return if (syncedLines.isNotEmpty()) {
            TrackLyrics(
                trackId = trackId,
                isSynced = true,
                source = source,
                lines = syncedLines.sortedBy { it.timestampMs }
            )
        } else {
            TrackLyrics(
                trackId = trackId,
                isSynced = false,
                source = source,
                lines = rawLines.map { LyricLine(timestampMs = -1L, text = it) }
            )
        }
    }

    private fun httpGet(urlString: String): String? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "TeleTube-Android/2.0 (Lyrics Lookup)")
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
