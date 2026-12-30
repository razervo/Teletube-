package com.teletube.app.engine

import com.teletube.app.model.CatalogArtist
import com.teletube.app.model.CatalogRelease
import com.teletube.app.model.CatalogSearchResult
import com.teletube.app.model.CatalogSource
import com.teletube.app.model.CatalogTrack
import com.teletube.app.model.ReleaseType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Keyless official music catalog resolver powering clean Artist, Album, EP, Single,
 * and Track discovery plus full discography browsing:
 * - Primary: Deezer Public API (explicit album/ep/single record_type, high-res covers).
 * - Fallback: Apple iTunes Search & Lookup API (600x600 artwork, full discographies).
 */
object MusicCatalogResolver {

    private const val DEEZER_BASE = "https://api.deezer.com"
    private const val ITUNES_BASE = "https://itunes.apple.com"
    private const val CONNECT_TIMEOUT_MS = 7_500
    private const val READ_TIMEOUT_MS = 9_500
    private const val CACHE_TTL_MS = 10 * 60 * 1000L

    private data class CacheEntry<T>(val value: T, val expiresAtMs: Long)

    private val searchCache = ConcurrentHashMap<String, CacheEntry<CatalogSearchResult>>()
    private val discographyCache = ConcurrentHashMap<String, CacheEntry<List<CatalogRelease>>>()
    private val albumTracksCache = ConcurrentHashMap<String, CacheEntry<List<CatalogTrack>>>()

    suspend fun searchCatalog(query: String): Result<CatalogSearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(CatalogSearchResult())
        val key = trimmed.lowercase()
        searchCache[key]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let {
            return@withContext Result.success(it.value)
        }

        val deezerResult = runCatching { searchDeezer(trimmed) }.getOrNull()
        val hasDeezerHits = deezerResult != null &&
            (deezerResult.artists.isNotEmpty() || deezerResult.albums.isNotEmpty() || deezerResult.tracks.isNotEmpty())

        val finalResult = if (hasDeezerHits && deezerResult != null) {
            deezerResult
        } else {
            runCatching { searchItunes(trimmed) }.getOrElse { err ->
                return@withContext if (deezerResult != null) Result.success(deezerResult)
                else Result.failure(err)
            }
        }

        if (searchCache.size > 40) searchCache.clear()
        searchCache[key] = CacheEntry(finalResult, System.currentTimeMillis() + CACHE_TTL_MS)
        Result.success(finalResult)
    }

    suspend fun fetchArtistDiscography(artist: CatalogArtist): Result<List<CatalogRelease>> =
        withContext(Dispatchers.IO) {
            val cacheKey = "${artist.source.name}:${artist.id}"
            discographyCache[cacheKey]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let {
                return@withContext Result.success(it.value)
            }

            val result = when (artist.source) {
                CatalogSource.DEEZER -> runCatching { fetchDeezerDiscography(artist) }
                    .recoverCatching { fetchItunesDiscographyByName(artist.name) }
                CatalogSource.ITUNES -> runCatching { fetchItunesDiscographyById(artist) }
            }

            result.onSuccess { list ->
                if (discographyCache.size > 40) discographyCache.clear()
                discographyCache[cacheKey] = CacheEntry(list, System.currentTimeMillis() + CACHE_TTL_MS)
            }
            result
        }

    suspend fun fetchAlbumTracks(release: CatalogRelease): Result<List<CatalogTrack>> =
        withContext(Dispatchers.IO) {
            if (release.tracks.isNotEmpty()) return@withContext Result.success(release.tracks)
            val cacheKey = "${release.source.name}:${release.id}"
            albumTracksCache[cacheKey]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let {
                return@withContext Result.success(it.value)
            }

            val result = when (release.source) {
                CatalogSource.DEEZER -> runCatching { fetchDeezerAlbumTracks(release) }
                    .recoverCatching { fetchItunesAlbumTracksBySearch(release) }
                CatalogSource.ITUNES -> runCatching { fetchItunesAlbumTracksById(release) }
            }

            result.onSuccess { list ->
                if (albumTracksCache.size > 60) albumTracksCache.clear()
                albumTracksCache[cacheKey] = CacheEntry(list, System.currentTimeMillis() + CACHE_TTL_MS)
            }
            result
        }

    // --- Deezer Public API (Primary) ---

    private suspend fun searchDeezer(query: String): CatalogSearchResult = coroutineScope {
        val enc = URLEncoder.encode(query, "UTF-8")
        val artistsDef = async { runCatching { httpGetJson("$DEEZER_BASE/search/artist?q=$enc&limit=8") }.getOrNull() }
        val albumsDef = async { runCatching { httpGetJson("$DEEZER_BASE/search/album?q=$enc&limit=12") }.getOrNull() }
        val tracksDef = async { runCatching { httpGetJson("$DEEZER_BASE/search/track?q=$enc&limit=15") }.getOrNull() }

        val artistsJson = artistsDef.await()
        val albumsJson = albumsDef.await()
        val tracksJson = tracksDef.await()

        val artists = parseDeezerArtists(artistsJson?.optJSONArray("data"))
        val albums = parseDeezerSearchAlbums(albumsJson?.optJSONArray("data"))
        val tracks = parseDeezerTracks(tracksJson?.optJSONArray("data"))

        CatalogSearchResult(
            artists = artists,
            albums = albums,
            tracks = tracks,
            sourceLabel = "Deezer Catalog"
        )
    }

    private fun parseDeezerArtists(arr: JSONArray?): List<CatalogArtist> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optLong("id", 0L)
                val name = o.optString("name").trim()
                if (id <= 0L || name.isBlank()) continue
                val art = o.optString("picture_big").takeIf { it.startsWith("http") }
                    ?: o.optString("picture_medium").takeIf { it.startsWith("http") }
                add(
                    CatalogArtist(
                        id = id.toString(),
                        source = CatalogSource.DEEZER,
                        name = name,
                        artworkUrl = art,
                        fanCount = o.optLong("nb_fan", 0L),
                        albumCount = o.optInt("nb_album", 0)
                    )
                )
            }
        }
    }

    private fun parseDeezerSearchAlbums(arr: JSONArray?): List<CatalogRelease> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optLong("id", 0L)
                val title = o.optString("title").trim()
                if (id <= 0L || title.isBlank()) continue
                val artistObj = o.optJSONObject("artist")
                val artistId = artistObj?.optLong("id", 0L)?.takeIf { it > 0L }?.toString().orEmpty()
                val artistName = artistObj?.optString("name")?.trim().orEmpty().ifBlank { "Various Artists" }
                val type = parseDeezerReleaseType(o.optString("record_type"), o.optInt("nb_tracks", 0))
                val art = o.optString("cover_xl").takeIf { it.startsWith("http") }
                    ?: o.optString("cover_big").takeIf { it.startsWith("http") }
                    ?: o.optString("cover_medium").takeIf { it.startsWith("http") }
                val year = o.optString("release_date").take(4).takeIf { it.length == 4 }
                add(
                    CatalogRelease(
                        id = id.toString(),
                        source = CatalogSource.DEEZER,
                        artistId = artistId,
                        artistName = artistName,
                        title = title,
                        type = type,
                        releaseYear = year,
                        artworkUrl = art,
                        trackCount = o.optInt("nb_tracks", 0)
                    )
                )
            }
        }
    }

    private fun parseDeezerTracks(arr: JSONArray?): List<CatalogTrack> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optLong("id", 0L)
                val title = o.optString("title").trim()
                if (id <= 0L || title.isBlank()) continue
                val artistObj = o.optJSONObject("artist")
                val albumObj = o.optJSONObject("album")
                val art = albumObj?.optString("cover_big")?.takeIf { it.startsWith("http") }
                    ?: albumObj?.optString("cover_medium")?.takeIf { it.startsWith("http") }
                add(
                    CatalogTrack(
                        id = "dz_$id",
                        source = CatalogSource.DEEZER,
                        trackNumber = o.optInt("track_position", i + 1).coerceAtLeast(1),
                        discNumber = o.optInt("disk_number", 1).coerceAtLeast(1),
                        title = title,
                        artist = artistObj?.optString("name")?.trim().orEmpty().ifBlank { "Unknown Artist" },
                        albumTitle = albumObj?.optString("title")?.trim().orEmpty(),
                        releaseYear = o.optString("release_date").take(4).takeIf { it.length == 4 },
                        durationSeconds = o.optLong("duration", 0L).coerceAtLeast(0L),
                        artworkUrl = art,
                        explicit = o.optBoolean("explicit_lyrics", false)
                    )
                )
            }
        }
    }

    private fun fetchDeezerDiscography(artist: CatalogArtist): List<CatalogRelease> {
        val json = httpGetJson("$DEEZER_BASE/artist/${artist.id}/albums?limit=100")
        val data = json.optJSONArray("data") ?: return emptyList()
        val parsed = buildList {
            for (i in 0 until data.length()) {
                val o = data.optJSONObject(i) ?: continue
                val id = o.optLong("id", 0L)
                val title = o.optString("title").trim()
                if (id <= 0L || title.isBlank()) continue
                val recType = o.optString("record_type")
                if (recType.equals("compile", ignoreCase = true)) continue
                val art = o.optString("cover_xl").takeIf { it.startsWith("http") }
                    ?: o.optString("cover_big").takeIf { it.startsWith("http") }
                    ?: o.optString("cover_medium").takeIf { it.startsWith("http") }
                val year = o.optString("release_date").take(4).takeIf { it.length == 4 }
                add(
                    CatalogRelease(
                        id = id.toString(),
                        source = CatalogSource.DEEZER,
                        artistId = artist.id,
                        artistName = artist.name,
                        title = title,
                        type = parseDeezerReleaseType(recType, 0),
                        releaseYear = year,
                        artworkUrl = art,
                        trackCount = 0
                    )
                )
            }
        }
        return dedupeAndSortReleases(parsed)
    }

    private fun fetchDeezerAlbumTracks(release: CatalogRelease): List<CatalogTrack> {
        val json = httpGetJson("$DEEZER_BASE/album/${release.id}")
        val year = json.optString("release_date").take(4).takeIf { it.length == 4 } ?: release.releaseYear
        val art = json.optString("cover_big").takeIf { it.startsWith("http") } ?: release.artworkUrl
        val albumTitle = json.optString("title").trim().ifBlank { release.title }
        val albumArtist = json.optJSONObject("artist")?.optString("name")?.trim()?.ifBlank { release.artistName }
            ?: release.artistName
        val tracksArr = json.optJSONObject("tracks")?.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until tracksArr.length()) {
                val o = tracksArr.optJSONObject(i) ?: continue
                val id = o.optLong("id", 0L)
                val title = o.optString("title").trim()
                if (id <= 0L || title.isBlank()) continue
                val trackArtist = o.optJSONObject("artist")?.optString("name")?.trim()?.ifBlank { albumArtist }
                    ?: albumArtist
                add(
                    CatalogTrack(
                        id = "dz_$id",
                        source = CatalogSource.DEEZER,
                        trackNumber = o.optInt("track_position", i + 1).coerceAtLeast(1),
                        discNumber = o.optInt("disk_number", 1).coerceAtLeast(1),
                        title = title,
                        artist = trackArtist,
                        albumTitle = albumTitle,
                        releaseYear = year,
                        durationSeconds = o.optLong("duration", 0L).coerceAtLeast(0L),
                        artworkUrl = art,
                        explicit = o.optBoolean("explicit_lyrics", false)
                    )
                )
            }
        }.sortedWith(compareBy({ it.discNumber }, { it.trackNumber }))
    }

    private fun parseDeezerReleaseType(raw: String, trackCount: Int): ReleaseType = when (raw.lowercase()) {
        "album" -> ReleaseType.ALBUM
        "ep" -> ReleaseType.EP
        "single" -> ReleaseType.SINGLE
        else -> when {
            trackCount >= 7 -> ReleaseType.ALBUM
            trackCount in 4..6 -> ReleaseType.EP
            else -> ReleaseType.SINGLE
        }
    }

    // --- Apple iTunes Search & Lookup API (Automatic Fallback) ---

    private suspend fun searchItunes(query: String): CatalogSearchResult = coroutineScope {
        val enc = URLEncoder.encode(query, "UTF-8")
        val artistsDef = async { runCatching { httpGetJson("$ITUNES_BASE/search?term=$enc&media=music&entity=musicArtist&limit=6") }.getOrNull() }
        val albumsDef = async { runCatching { httpGetJson("$ITUNES_BASE/search?term=$enc&media=music&entity=album&limit=12") }.getOrNull() }
        val tracksDef = async { runCatching { httpGetJson("$ITUNES_BASE/search?term=$enc&media=music&entity=song&limit=15") }.getOrNull() }

        val artists = parseItunesArtists(artistsDef.await()?.optJSONArray("results"))
        val albums = parseItunesAlbums(albumsDef.await()?.optJSONArray("results"))
        val tracks = parseItunesTracks(tracksDef.await()?.optJSONArray("results"))

        CatalogSearchResult(
            artists = artists,
            albums = albums,
            tracks = tracks,
            sourceLabel = "Apple Music Catalog"
        )
    }

    private fun parseItunesArtists(arr: JSONArray?): List<CatalogArtist> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optLong("artistId", 0L)
                val name = o.optString("artistName").trim()
                if (id <= 0L || name.isBlank()) continue
                add(
                    CatalogArtist(
                        id = id.toString(),
                        source = CatalogSource.ITUNES,
                        name = name,
                        artworkUrl = null
                    )
                )
            }
        }
    }

    private fun parseItunesAlbums(arr: JSONArray?): List<CatalogRelease> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (!o.optString("wrapperType").equals("collection", ignoreCase = true) && o.optLong("collectionId", 0L) <= 0L) continue
                val id = o.optLong("collectionId", 0L)
                val title = o.optString("collectionName").trim()
                if (id <= 0L || title.isBlank()) continue
                val trackCount = o.optInt("trackCount", 0)
                val type = when {
                    title.contains(" - Single", ignoreCase = true) || trackCount in 1..3 -> ReleaseType.SINGLE
                    title.contains(" - EP", ignoreCase = true) || trackCount in 4..6 -> ReleaseType.EP
                    else -> ReleaseType.ALBUM
                }
                val cleanTitle = title.removeSuffix(" - Single").removeSuffix(" - EP").trim()
                add(
                    CatalogRelease(
                        id = id.toString(),
                        source = CatalogSource.ITUNES,
                        artistId = o.optLong("artistId", 0L).toString(),
                        artistName = o.optString("artistName").trim().ifBlank { "Various Artists" },
                        title = cleanTitle.ifBlank { title },
                        type = type,
                        releaseYear = o.optString("releaseDate").take(4).takeIf { it.length == 4 },
                        artworkUrl = upgradeItunesArt(o.optString("artworkUrl100")),
                        trackCount = trackCount
                    )
                )
            }
        }
    }

    private fun parseItunesTracks(arr: JSONArray?): List<CatalogTrack> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("wrapperType").isNotBlank() && !o.optString("wrapperType").equals("track", ignoreCase = true)) continue
                val id = o.optLong("trackId", 0L)
                val title = o.optString("trackName").trim()
                if (id <= 0L || title.isBlank()) continue
                add(
                    CatalogTrack(
                        id = "it_$id",
                        source = CatalogSource.ITUNES,
                        trackNumber = o.optInt("trackNumber", i + 1).coerceAtLeast(1),
                        discNumber = o.optInt("discNumber", 1).coerceAtLeast(1),
                        title = title,
                        artist = o.optString("artistName").trim().ifBlank { "Unknown Artist" },
                        albumTitle = o.optString("collectionName").trim().removeSuffix(" - Single").removeSuffix(" - EP"),
                        releaseYear = o.optString("releaseDate").take(4).takeIf { it.length == 4 },
                        durationSeconds = (o.optLong("trackTimeMillis", 0L) / 1000L).coerceAtLeast(0L),
                        artworkUrl = upgradeItunesArt(o.optString("artworkUrl100")),
                        explicit = o.optString("trackExplicitness").equals("explicit", ignoreCase = true)
                    )
                )
            }
        }
    }

    private fun fetchItunesDiscographyById(artist: CatalogArtist): List<CatalogRelease> {
        val json = httpGetJson("$ITUNES_BASE/lookup?id=${artist.id}&entity=album&limit=120")
        return dedupeAndSortReleases(parseItunesAlbums(json.optJSONArray("results")))
    }

    private fun fetchItunesDiscographyByName(artistName: String): List<CatalogRelease> {
        val enc = URLEncoder.encode(artistName, "UTF-8")
        val lookup = httpGetJson("$ITUNES_BASE/search?term=$enc&media=music&entity=musicArtist&limit=3")
        val artistId = lookup.optJSONArray("results")?.optJSONObject(0)?.optLong("artistId", 0L) ?: 0L
        if (artistId <= 0L) return emptyList()
        val json = httpGetJson("$ITUNES_BASE/lookup?id=$artistId&entity=album&limit=120")
        return dedupeAndSortReleases(parseItunesAlbums(json.optJSONArray("results")))
    }

    private fun fetchItunesAlbumTracksById(release: CatalogRelease): List<CatalogTrack> {
        val json = httpGetJson("$ITUNES_BASE/lookup?id=${release.id}&entity=song&limit=200")
        return parseItunesTracks(json.optJSONArray("results"))
            .sortedWith(compareBy({ it.discNumber }, { it.trackNumber }))
    }

    private fun fetchItunesAlbumTracksBySearch(release: CatalogRelease): List<CatalogTrack> {
        val enc = URLEncoder.encode("${release.artistName} ${release.title}", "UTF-8")
        val search = httpGetJson("$ITUNES_BASE/search?term=$enc&media=music&entity=album&limit=5")
        val colId = search.optJSONArray("results")?.optJSONObject(0)?.optLong("collectionId", 0L) ?: 0L
        if (colId <= 0L) return emptyList()
        val json = httpGetJson("$ITUNES_BASE/lookup?id=$colId&entity=song&limit=200")
        return parseItunesTracks(json.optJSONArray("results"))
            .sortedWith(compareBy({ it.discNumber }, { it.trackNumber }))
    }

    private fun dedupeAndSortReleases(releases: List<CatalogRelease>): List<CatalogRelease> {
        val seen = LinkedHashMap<String, CatalogRelease>()
        releases.forEach { rel ->
            val key = "${rel.type.name}:${rel.title.lowercase().replace(Regex("[^a-z0-9]"), "")}"
            val existing = seen[key]
            if (existing == null || rel.trackCount > existing.trackCount) {
                seen[key] = rel
            }
        }
        return seen.values.sortedWith(
            compareByDescending<CatalogRelease> { it.releaseYear?.toIntOrNull() ?: 0 }
                .thenBy { it.type.ordinal }
                .thenBy { it.title.lowercase() }
        )
    }

    private fun upgradeItunesArt(raw: String?): String? {
        if (raw.isNullOrBlank() || !raw.startsWith("http")) return null
        return raw.replace("100x100bb", "600x600bb")
            .replace("100x100", "600x600")
    }

    private fun httpGetJson(urlString: String): JSONObject {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "TeleTube/2.2 Android")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Catalog HTTP $code")
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (body.isBlank()) return JSONObject()
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}
