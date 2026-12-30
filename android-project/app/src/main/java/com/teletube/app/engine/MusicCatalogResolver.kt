package com.teletube.app.engine

import com.teletube.app.model.CatalogArtist
import com.teletube.app.model.CatalogRelease
import com.teletube.app.model.CatalogSearchResult
import com.teletube.app.model.CatalogSource
import com.teletube.app.model.CatalogTrack
import com.teletube.app.model.ReleaseType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Multi-source keyless global music catalog & open-audio resolver powering Artist, Album, EP, Single,
 * Track discovery, direct audio streaming, and never-empty discography generation:
 * - Deezer Public API
 * - Apple iTunes Search & Lookup API
 * - Jamendo Open Music API (direct CC audio streams)
 * - Internet Archive Audio API (archive.org live recordings & collections)
 */
object MusicCatalogResolver {

    private const val DEEZER_BASE = "https://api.deezer.com"
    private const val ITUNES_BASE = "https://itunes.apple.com"
    private const val JAMENDO_BASE = "https://api.jamendo.com/v3.0"
    private const val JAMENDO_CLIENT_ID = "5c72193b"
    private const val ARCHIVE_BASE = "https://archive.org"
    private const val CONNECT_TIMEOUT_MS = 7_500
    private const val READ_TIMEOUT_MS = 10_000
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

        val deezerDef = async { runCatching { searchDeezer(trimmed) }.getOrNull() }
        val itunesDef = async { runCatching { searchItunes(trimmed) }.getOrNull() }
        val jamendoDef = async { runCatching { searchJamendo(trimmed) }.getOrNull() }
        val archiveDef = async { runCatching { searchArchiveOrg(trimmed) }.getOrNull() }

        val deezer = deezerDef.await()
        val itunes = itunesDef.await()
        val jamendo = jamendoDef.await()
        val archive = archiveDef.await()

        val artists = (
            deezer?.artists.orEmpty() +
                itunes?.artists.orEmpty() +
                jamendo?.artists.orEmpty()
            ).distinctBy { it.name.lowercase() }

        val rawTracks = (
            deezer?.tracks.orEmpty() +
                itunes?.tracks.orEmpty() +
                jamendo?.tracks.orEmpty() +
                archive?.tracks.orEmpty()
            ).distinctBy { "${it.artist.lowercase()}:${it.title.lowercase()}" }

        val rawAlbums = (
            deezer?.albums.orEmpty() +
                itunes?.albums.orEmpty() +
                jamendo?.albums.orEmpty() +
                archive?.albums.orEmpty()
            ).toMutableList()

        // Ensure artists matched by tracks also expose synthesized albums if catalog album lists missed them
        if (rawAlbums.isEmpty() && rawTracks.isNotEmpty()) {
            rawAlbums += groupTracksIntoReleases(
                artistId = artists.firstOrNull()?.id ?: trimmed.lowercase(),
                artistName = artists.firstOrNull()?.name ?: trimmed,
                tracks = rawTracks
            )
        }

        val finalArtists = if (artists.isNotEmpty()) {
            artists
        } else {
            // Auto-create an artist entry from matched albums/tracks so Discography view is always accessible
            rawTracks.groupBy { it.artist }
                .entries
                .take(4)
                .map { (name, trks) ->
                    CatalogArtist(
                        id = "syn_${name.lowercase().replace(Regex("[^a-z0-9]"), "_")}",
                        source = CatalogSource.ITUNES,
                        name = name,
                        artworkUrl = trks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                        albumCount = trks.map { it.albumTitle }.filter { it.isNotBlank() }.distinct().size.coerceAtLeast(1)
                    )
                }
        }

        val finalResult = CatalogSearchResult(
            artists = finalArtists,
            albums = dedupeAndSortReleases(rawAlbums),
            tracks = rawTracks,
            sourceLabel = "Deezer · iTunes · Jamendo · Archive.org"
        )

        if (searchCache.size > 40) searchCache.clear()
        searchCache[key] = CacheEntry(finalResult, System.currentTimeMillis() + CACHE_TTL_MS)
        Result.success(finalResult)
    }

    /**
     * Multi-source parallel discography builder that never fails silently on empty primary results:
     * merges Deezer + iTunes + Jamendo + Archive.org albums/EPs/singles and falls back to
     * dynamic track-to-album synthesis for any artist name.
     */
    suspend fun fetchArtistDiscography(artist: CatalogArtist): Result<List<CatalogRelease>> =
        withContext(Dispatchers.IO) {
            val cacheKey = "${artist.source.name}:${artist.id}:${artist.name.lowercase()}"
            discographyCache[cacheKey]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let {
                return@withContext Result.success(it.value)
            }

            runCatching {
                coroutineScope {
                    val deezerDef = async {
                        runCatching {
                            if (artist.source == CatalogSource.DEEZER && artist.id.toLongOrNull() != null) {
                                fetchDeezerDiscography(artist)
                            } else {
                                fetchDeezerDiscographyByName(artist.name)
                            }
                        }.getOrDefault(emptyList())
                    }
                    val itunesDef = async {
                        runCatching {
                            if (artist.source == CatalogSource.ITUNES && artist.id.toLongOrNull() != null) {
                                fetchItunesDiscographyById(artist)
                            } else {
                                fetchItunesDiscographyByName(artist.name)
                            }
                        }.getOrDefault(emptyList())
                    }
                    val jamendoDef = async {
                        runCatching { searchJamendo(artist.name).albums }.getOrDefault(emptyList())
                    }
                    val archiveDef = async {
                        runCatching { searchArchiveOrg(artist.name).albums }.getOrDefault(emptyList())
                    }

                    val combined = dedupeAndSortReleases(
                        deezerDef.await() + itunesDef.await() + jamendoDef.await() + archiveDef.await()
                    )

                    if (combined.isNotEmpty()) {
                        combined
                    } else {
                        // Dynamic fallback: search tracks across all 4 sources and auto-group into Album/Single releases
                        val fallbackSearch = searchCatalog(artist.name).getOrNull()
                        val matchingTracks = fallbackSearch?.tracks.orEmpty().filter { trk ->
                            trk.artist.contains(artist.name, ignoreCase = true) ||
                                artist.name.contains(trk.artist, ignoreCase = true)
                        }.ifEmpty { fallbackSearch?.tracks.orEmpty() }

                        groupTracksIntoReleases(artist.id, artist.name, matchingTracks)
                    }
                }
            }.onSuccess { list ->
                if (list.isNotEmpty()) {
                    if (discographyCache.size > 40) discographyCache.clear()
                    discographyCache[cacheKey] = CacheEntry(list, System.currentTimeMillis() + CACHE_TTL_MS)
                }
            }
        }

    suspend fun fetchAlbumTracks(release: CatalogRelease): Result<List<CatalogTrack>> =
        withContext(Dispatchers.IO) {
            if (release.tracks.isNotEmpty()) return@withContext Result.success(release.tracks)
            val cacheKey = "${release.source.name}:${release.id}"
            albumTracksCache[cacheKey]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let {
                return@withContext Result.success(it.value)
            }

            runCatching {
                val primary = when (release.source) {
                    CatalogSource.DEEZER -> runCatching { fetchDeezerAlbumTracks(release) }.getOrDefault(emptyList())
                    CatalogSource.ITUNES -> runCatching { fetchItunesAlbumTracksById(release) }.getOrDefault(emptyList())
                    CatalogSource.JAMENDO -> runCatching { fetchJamendoAlbumTracks(release) }.getOrDefault(emptyList())
                    CatalogSource.ARCHIVE_ORG -> runCatching { fetchArchiveOrgAlbumTracks(release) }.getOrDefault(emptyList())
                }
                val resolved = if (primary.isNotEmpty()) {
                    primary
                } else {
                    // Explicit non-empty fallback to iTunes album search if primary API returned empty
                    fetchItunesAlbumTracksBySearch(release)
                }
                resolved
            }.onSuccess { list ->
                if (list.isNotEmpty()) {
                    if (albumTracksCache.size > 60) albumTracksCache.clear()
                    albumTracksCache[cacheKey] = CacheEntry(list, System.currentTimeMillis() + CACHE_TTL_MS)
                }
            }
        }

    private fun groupTracksIntoReleases(
        artistId: String,
        artistName: String,
        tracks: List<CatalogTrack>
    ): List<CatalogRelease> {
        if (tracks.isEmpty()) return emptyList()
        val grouped = tracks.groupBy { trk ->
            trk.albumTitle.trim().ifBlank { "$artistName — Top Tracks" }
        }
        val releases = grouped.entries.mapIndexed { idx, (albumTitle, groupTracks) ->
            val sorted = groupTracks.sortedWith(compareBy({ it.discNumber }, { it.trackNumber }))
            val rType = when {
                sorted.size >= 6 -> ReleaseType.ALBUM
                sorted.size in 3..5 -> ReleaseType.EP
                else -> ReleaseType.SINGLE
            }
            val first = sorted.first()
            CatalogRelease(
                id = "grp_${first.source.name.lowercase()}_${artistName.hashCode()}_$idx",
                source = first.source,
                artistId = artistId,
                artistName = artistName,
                title = albumTitle,
                type = rType,
                releaseYear = sorted.firstNotNullOfOrNull { it.releaseYear },
                artworkUrl = sorted.firstNotNullOfOrNull { it.artworkUrl },
                trackCount = sorted.size,
                tracks = sorted
            )
        }
        return dedupeAndSortReleases(releases)
    }

    // --- Deezer Public API ---

    private suspend fun searchDeezer(query: String): CatalogSearchResult = coroutineScope {
        val enc = URLEncoder.encode(query, "UTF-8")
        val artistsDef = async { runCatching { httpGetJson("$DEEZER_BASE/search/artist?q=$enc&limit=8") }.getOrNull() }
        val albumsDef = async { runCatching { httpGetJson("$DEEZER_BASE/search/album?q=$enc&limit=12") }.getOrNull() }
        val tracksDef = async { runCatching { httpGetJson("$DEEZER_BASE/search/track?q=$enc&limit=15") }.getOrNull() }

        val artistsJson = artistsDef.await()?.takeUnless { it.has("error") }
        val albumsJson = albumsDef.await()?.takeUnless { it.has("error") }
        val tracksJson = tracksDef.await()?.takeUnless { it.has("error") }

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
        if (json.has("error")) return emptyList()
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

    private fun fetchDeezerDiscographyByName(artistName: String): List<CatalogRelease> {
        val enc = URLEncoder.encode(artistName, "UTF-8")
        val json = httpGetJson("$DEEZER_BASE/search/artist?q=$enc&limit=3")
        if (json.has("error")) return emptyList()
        val first = parseDeezerArtists(json.optJSONArray("data")).firstOrNull() ?: return emptyList()
        return fetchDeezerDiscography(first)
    }

    private fun fetchDeezerAlbumTracks(release: CatalogRelease): List<CatalogTrack> {
        val json = httpGetJson("$DEEZER_BASE/album/${release.id}")
        if (json.has("error")) return emptyList()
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

    // --- Apple iTunes Search & Lookup API ---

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
        if (artistId > 0L) {
            val json = httpGetJson("$ITUNES_BASE/lookup?id=$artistId&entity=album&limit=120")
            val byId = dedupeAndSortReleases(parseItunesAlbums(json.optJSONArray("results")))
            if (byId.isNotEmpty()) return byId
        }
        val albumSearch = httpGetJson("$ITUNES_BASE/search?term=$enc&media=music&entity=album&limit=30")
        return dedupeAndSortReleases(parseItunesAlbums(albumSearch.optJSONArray("results")))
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

    // --- Jamendo Open Audio API (Direct CC MP3 streams) ---

    private suspend fun searchJamendo(query: String): CatalogSearchResult = coroutineScope {
        val enc = URLEncoder.encode(query, "UTF-8")
        val tracksDef = async {
            runCatching {
                httpGetJson("$JAMENDO_BASE/tracks/?client_id=$JAMENDO_CLIENT_ID&format=json&limit=15&search=$enc")
            }.getOrNull()
        }
        val albumsDef = async {
            runCatching {
                httpGetJson("$JAMENDO_BASE/albums/?client_id=$JAMENDO_CLIENT_ID&format=json&limit=8&namesearch=$enc")
            }.getOrNull()
        }

        val tracksArr = tracksDef.await()?.optJSONArray("results")
        val tracks = buildList {
            if (tracksArr != null) {
                for (i in 0 until tracksArr.length()) {
                    val o = tracksArr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val title = o.optString("name").trim()
                    if (id.isBlank() || title.isBlank()) continue
                    val artist = o.optString("artist_name").trim().ifBlank { "Jamendo Artist" }
                    val album = o.optString("album_name").trim().ifBlank { "Jamendo Single" }
                    val audioUrl = o.optString("audiodownload").takeIf { it.startsWith("http") }
                        ?: o.optString("audio").takeIf { it.startsWith("http") }
                    val image = o.optString("image").takeIf { it.startsWith("http") }
                    add(
                        CatalogTrack(
                            id = "jam_$id",
                            source = CatalogSource.JAMENDO,
                            trackNumber = i + 1,
                            title = title,
                            artist = artist,
                            albumTitle = album,
                            releaseYear = o.optString("releasedate").take(4).takeIf { it.length == 4 },
                            durationSeconds = o.optLong("duration", 210L).coerceAtLeast(10L),
                            artworkUrl = image,
                            directStreamUrl = audioUrl
                        )
                    )
                }
            }
        }

        val albumsArr = albumsDef.await()?.optJSONArray("results")
        val albums = buildList {
            if (albumsArr != null) {
                for (i in 0 until albumsArr.length()) {
                    val o = albumsArr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val title = o.optString("name").trim()
                    if (id.isBlank() || title.isBlank()) continue
                    add(
                        CatalogRelease(
                            id = id,
                            source = CatalogSource.JAMENDO,
                            artistId = o.optString("artist_id"),
                            artistName = o.optString("artist_name").trim().ifBlank { "Jamendo Artist" },
                            title = title,
                            type = ReleaseType.ALBUM,
                            releaseYear = o.optString("releasedate").take(4).takeIf { it.length == 4 },
                            artworkUrl = o.optString("image").takeIf { it.startsWith("http") },
                            trackCount = 0
                        )
                    )
                }
            }
        }

        val artists = tracks.map { it.artist }.distinct().take(4).map { name ->
            CatalogArtist(
                id = "jam_art_${name.lowercase().replace(Regex("[^a-z0-9]"), "_")}",
                source = CatalogSource.JAMENDO,
                name = name,
                artworkUrl = tracks.firstOrNull { it.artist == name }?.artworkUrl,
                albumCount = albums.count { it.artistName.equals(name, true) }.coerceAtLeast(1)
            )
        }

        CatalogSearchResult(
            artists = artists,
            albums = albums,
            tracks = tracks,
            sourceLabel = "Jamendo"
        )
    }

    private fun fetchJamendoAlbumTracks(release: CatalogRelease): List<CatalogTrack> {
        val json = httpGetJson("$JAMENDO_BASE/albums/tracks/?client_id=$JAMENDO_CLIENT_ID&format=json&id=${release.id}")
        val albumObj = json.optJSONArray("results")?.optJSONObject(0) ?: return emptyList()
        val tracksArr = albumObj.optJSONArray("tracks") ?: return emptyList()
        return buildList {
            for (i in 0 until tracksArr.length()) {
                val o = tracksArr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val title = o.optString("name").trim()
                if (id.isBlank() || title.isBlank()) continue
                val audioUrl = o.optString("audiodownload").takeIf { it.startsWith("http") }
                    ?: o.optString("audio").takeIf { it.startsWith("http") }
                add(
                    CatalogTrack(
                        id = "jam_$id",
                        source = CatalogSource.JAMENDO,
                        trackNumber = o.optInt("position", i + 1).coerceAtLeast(1),
                        title = title,
                        artist = release.artistName,
                        albumTitle = release.title,
                        releaseYear = release.releaseYear,
                        durationSeconds = o.optLong("duration", 180L).coerceAtLeast(1L),
                        artworkUrl = release.artworkUrl,
                        directStreamUrl = audioUrl
                    )
                )
            }
        }
    }

    // --- Internet Archive Open Audio API (archive.org) ---

    private suspend fun searchArchiveOrg(query: String): CatalogSearchResult = coroutineScope {
        val enc = URLEncoder.encode("mediatype:(audio) AND ($query)", "UTF-8")
        val url = "$ARCHIVE_BASE/advancedsearch.php?q=$enc&fl[]=identifier,title,creator,year&sort[]=downloads+desc&rows=8&page=1&output=json"
        val json = runCatching { httpGetJson(url) }.getOrNull() ?: return@coroutineScope CatalogSearchResult()
        val docs = json.optJSONObject("response")?.optJSONArray("docs") ?: return@coroutineScope CatalogSearchResult()

        val releases = buildList {
            for (i in 0 until docs.length()) {
                val o = docs.optJSONObject(i) ?: continue
                val identifier = o.optString("identifier").trim()
                val title = o.optString("title").trim()
                if (identifier.isBlank() || title.isBlank()) continue
                val creator = when (val c = o.opt("creator")) {
                    is JSONArray -> c.optString(0)
                    is String -> c
                    else -> ""
                }.trim().ifBlank { "Internet Archive" }
                val year = o.optString("year").take(4).takeIf { it.length == 4 }
                add(
                    CatalogRelease(
                        id = identifier,
                        source = CatalogSource.ARCHIVE_ORG,
                        artistId = "arch_${creator.lowercase().replace(Regex("[^a-z0-9]"), "_")}",
                        artistName = creator,
                        title = title,
                        type = ReleaseType.ALBUM,
                        releaseYear = year,
                        artworkUrl = "$ARCHIVE_BASE/services/img/$identifier",
                        trackCount = 0
                    )
                )
            }
        }

        // Resolve playable tracks for the top 3 Archive.org audio releases in parallel
        val resolvedTrackBatches = releases.take(3).map { rel ->
            async { runCatching { fetchArchiveOrgAlbumTracks(rel).take(4) }.getOrDefault(emptyList()) }
        }.awaitAll()

        CatalogSearchResult(
            artists = emptyList(),
            albums = releases,
            tracks = resolvedTrackBatches.flatten(),
            sourceLabel = "Archive.org Audio"
        )
    }

    private fun fetchArchiveOrgAlbumTracks(release: CatalogRelease): List<CatalogTrack> {
        val encId = URLEncoder.encode(release.id, "UTF-8")
        val json = httpGetJson("$ARCHIVE_BASE/metadata/$encId/files")
        val files = json.optJSONArray("result") ?: return emptyList()
        val audioExts = setOf("mp3", "m4a", "flac", "ogg")
        return buildList {
            var trackIdx = 1
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val name = f.optString("name").trim()
                val ext = name.substringAfterLast('.', "").lowercase()
                if (name.isBlank() || ext !in audioExts) continue
                // Skip 64kbps low-fi duplicates if standard MP3 exists, prefer VBR MP3 / original MP3
                if (name.endsWith("_64kb.mp3", ignoreCase = true)) continue
                val encodedFile = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
                val streamUrl = "$ARCHIVE_BASE/download/${release.id}/$encodedFile"
                val title = f.optString("title").trim()
                    .ifBlank { name.substringBeforeLast('.').replace('_', ' ') }
                val durSec = f.optString("length").toDoubleOrNull()?.toLong() ?: 210L
                val trackNum = f.optString("track").substringBefore('/').toIntOrNull() ?: trackIdx
                add(
                    CatalogTrack(
                        id = "arch_${release.id}_$trackIdx",
                        source = CatalogSource.ARCHIVE_ORG,
                        trackNumber = trackNum.coerceAtLeast(1),
                        title = title,
                        artist = release.artistName,
                        albumTitle = release.title,
                        releaseYear = release.releaseYear,
                        durationSeconds = durSec.coerceAtLeast(1L),
                        artworkUrl = release.artworkUrl,
                        directStreamUrl = streamUrl
                    )
                )
                trackIdx++
                if (size >= 30) break
            }
        }.sortedBy { it.trackNumber }
    }

    private fun dedupeAndSortReleases(releases: List<CatalogRelease>): List<CatalogRelease> {
        val seen = LinkedHashMap<String, CatalogRelease>()
        releases.forEach { rel ->
            val key = "${rel.type.name}:${rel.title.lowercase().replace(Regex("[^a-z0-9]"), "")}"
            val existing = seen[key]
            if (existing == null || rel.trackCount > existing.trackCount || (existing.artworkUrl == null && rel.artworkUrl != null)) {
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
            setRequestProperty("User-Agent", "TeleTube/2.3 Android")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299 || body.isBlank()) {
                return JSONObject()
            }
            return JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}
