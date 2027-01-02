package com.teletube.app.model

import android.net.Uri
import java.io.File

enum class DownloadMode(val label: String) {
    SINGLE("Single Video"),
    PLAYLIST("Entire Playlist")
}

enum class MediaCategory(val label: String) {
    VIDEO("Video (MP4)"),
    AUDIO("Audio (FLAC / Opus / MP3 / M4A)")
}

enum class MediaSourceType(val label: String) {
    VIDEO("Video"),
    PLAYLIST("Playlist"),
    SPOTIFY_TRACK("Music track"),
    SPOTIFY_ALBUM("Album"),
    SPOTIFY_PLAYLIST("Music playlist")
}

enum class OutputPreset(
    val id: String,
    val label: String,
    val category: MediaCategory,
    val extension: String,
    val formatSelector: String? = null,
    val audioFormat: String? = null,
    val audioQuality: String? = null
) {
    VIDEO_BEST(
        id = "video_best",
        label = "Best MP4",
        category = MediaCategory.VIDEO,
        extension = "mp4",
        formatSelector = "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best"
    ),
    VIDEO_1080P(
        id = "video_1080p",
        label = "1080p MP4",
        category = MediaCategory.VIDEO,
        extension = "mp4",
        formatSelector = "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=1080]+bestaudio/best[height<=1080]"
    ),
    VIDEO_720P(
        id = "video_720p",
        label = "720p MP4",
        category = MediaCategory.VIDEO,
        extension = "mp4",
        formatSelector = "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=720]+bestaudio/best[height<=720]"
    ),
    VIDEO_480P(
        id = "video_480p",
        label = "480p MP4",
        category = MediaCategory.VIDEO,
        extension = "mp4",
        formatSelector = "bestvideo[height<=480][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=480]+bestaudio/best[height<=480]"
    ),
    AUDIO_FLAC(
        id = "audio_flac",
        label = "FLAC Lossless",
        category = MediaCategory.AUDIO,
        extension = "flac",
        audioFormat = "flac",
        audioQuality = "0"
    ),
    AUDIO_OPUS_160(
        id = "audio_opus_160",
        label = "Opus 160",
        category = MediaCategory.AUDIO,
        extension = "opus",
        audioFormat = "opus",
        audioQuality = "160K"
    ),
    AUDIO_MP3_320(
        id = "audio_mp3_320",
        label = "MP3 320",
        category = MediaCategory.AUDIO,
        extension = "mp3",
        audioFormat = "mp3",
        audioQuality = "320K"
    ),
    AUDIO_MP3_192(
        id = "audio_mp3_192",
        label = "MP3 192",
        category = MediaCategory.AUDIO,
        extension = "mp3",
        audioFormat = "mp3",
        audioQuality = "192K"
    ),
    AUDIO_M4A(
        id = "audio_m4a",
        label = "M4A",
        category = MediaCategory.AUDIO,
        extension = "m4a",
        audioFormat = "m4a",
        audioQuality = "0"
    );

    companion object {
        fun byId(id: String?): OutputPreset =
            entries.firstOrNull { it.id == id } ?: VIDEO_1080P
    }
}

sealed interface EngineState {
    data object Initializing : EngineState
    data class Ready(
        val ytdlpVersion: String,
        val ffmpegReady: Boolean,
        val aria2cReady: Boolean
    ) : EngineState
    data class Error(val message: String) : EngineState
}

enum class EngineUpdateState {
    IDLE,
    UPDATING,
    UPDATED,
    ALREADY_UP_TO_DATE,
    FAILED
}

enum class LocalRetentionPolicy(val title: String, val subtitle: String) {
    KEEP_LOCAL(
        title = "Keep local copy after Telegram upload",
        subtitle = "Save files both in Downloads/TeleTube/ and your Telegram Saved Messages."
    ),
    AUTO_DELETE_AFTER_VERIFIED_UPLOAD(
        title = "Auto-delete local file after Telegram upload",
        subtitle = "Remove the local copy only after TDLib verifies the uploaded message and file size."
    )
}

enum class SearchTab(val label: String) {
    YOUTUBE("YouTube & Links"),
    TELEGRAM("Telegram")
}

enum class UnifiedSearchFilter(val label: String) {
    ALL("All"),
    TOP_MATCH("Top Match"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
    TRACKS("Tracks"),
    AUDIO("Audio"),
    VIDEO("Video"),
    TELEGRAM("Telegram"),
    YOUTUBE("YouTube"),
    TORRENTS("Torrents"),
    LIBRARY("Library")
}

enum class SearchFormatFilter(val label: String, val extensions: Set<String>) {
    ALL("All Formats", emptySet()),
    AUDIO("Audio", setOf("mp3", "m4a", "flac", "opus", "ogg", "wav", "aac")),
    VIDEO("Video", setOf("mp4", "mkv", "webm", "mov", "avi")),
    MP3("MP3", setOf("mp3")),
    M4A("M4A", setOf("m4a", "aac")),
    FLAC("FLAC", setOf("flac", "wav")),
    MP4("MP4", setOf("mp4")),
    MKV("MKV", setOf("mkv", "webm"))
}

enum class CatalogSource(val label: String) {
    DEEZER("Deezer"),
    ITUNES("Apple Music"),
    JAMENDO("Jamendo"),
    ARCHIVE_ORG("Archive.org")
}

enum class ReleaseType(val label: String) {
    ALBUM("Albums"),
    EP("EPs"),
    SINGLE("Singles")
}

data class CatalogArtist(
    val id: String,
    val source: CatalogSource,
    val name: String,
    val artworkUrl: String? = null,
    val fanCount: Long = 0L,
    val albumCount: Int = 0
)

data class CatalogTrack(
    val id: String,
    val source: CatalogSource,
    val trackNumber: Int,
    val discNumber: Int = 1,
    val title: String,
    val artist: String,
    val albumTitle: String,
    val releaseYear: String? = null,
    val durationSeconds: Long = 0L,
    val artworkUrl: String? = null,
    val explicit: Boolean = false,
    val directStreamUrl: String? = null
)

data class CatalogRelease(
    val id: String,
    val source: CatalogSource,
    val artistId: String,
    val artistName: String,
    val title: String,
    val type: ReleaseType,
    val releaseYear: String? = null,
    val artworkUrl: String? = null,
    val trackCount: Int = 0,
    val tracks: List<CatalogTrack> = emptyList()
)

data class CatalogSearchResult(
    val artists: List<CatalogArtist> = emptyList(),
    val albums: List<CatalogRelease> = emptyList(),
    val tracks: List<CatalogTrack> = emptyList(),
    val sourceLabel: String = ""
)

enum class DeleteScope {
    LOCAL,
    CLOUD,
    BOTH
}

enum class TelegramSearchScope(val label: String) {
    MY_CHATS_AND_SAVED("My Chats & Saved"),
    GLOBAL("Global"),
    PUBLIC_CHANNELS("Public Channels")
}

enum class TelegramMediaFilter(val label: String) {
    ALL("All"),
    AUDIO("MP3 / Audio"),
    VIDEO("Video")
}

enum class LibraryViewMode(val label: String) {
    FOLDERS("Folders"),
    PLAYLISTS("Playlists")
}

enum class FolderSortMode(val label: String) {
    MANUAL("Custom Order"),
    NEWEST("Newest"),
    NAME("Name"),
    SIZE("Size"),
    FORMAT("Format")
}

enum class LibraryMediaFilter(val label: String) {
    ALL("All"),
    AUDIO("Audio"),
    VIDEO("Video"),
    CLOUD("Cloud"),
    OFFLINE("Offline")
}

data class TelegramUserProfile(
    val userId: Long,
    val displayName: String,
    val username: String?,
    val maskedPhone: String
)

data class TelegramAccountRecord(
    val accountId: String,
    val userId: Long,
    val displayName: String,
    val username: String? = null,
    val maskedPhone: String = "",
    val addedAt: Long = System.currentTimeMillis()
)

data class TelegramCloudChannelInfo(
    val chatId: Long,
    val title: String,
    val isFallbackSavedMessages: Boolean = false
)

data class TelegramSearchState(
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val chatsLoaded: Boolean = false,
    val publicChannelsScanned: Int = 0,
    val hasMore: Boolean = false,
    val currentPage: Int = 1,
    val statusNote: String? = null,
    val errorMessage: String? = null,
    val results: List<TelegramMediaResult> = emptyList()
)

sealed interface TelegramAuthState {
    data object Initializing : TelegramAuthState
    data object UnconfiguredBuild : TelegramAuthState
    data object WaitPhoneNumber : TelegramAuthState
    data class WaitCode(
        val maskedPhone: String,
        val codeLength: Int = 5,
        val resendTimeoutSec: Int = 60
    ) : TelegramAuthState
    data class WaitPassword(
        val passwordHint: String = ""
    ) : TelegramAuthState
    data class Ready(val profile: TelegramUserProfile) : TelegramAuthState
    data class Error(val message: String, val fallbackState: TelegramAuthState? = null) : TelegramAuthState
}

data class TelegramIndexRecord(
    val id: String,
    val fileName: String,
    val extension: String,
    val sizeBytes: Long,
    val mimeType: String,
    val fileId: Int,
    val remoteFileId: String,
    val messageId: Long,
    val chatId: Long,
    val uploadedAt: Long,
    val verified: Boolean,
    val durationSeconds: Long? = null,
    val folderId: String? = null,
    val tags: List<String> = emptyList(),
    val cachedLocalPath: String? = null,
    val accountId: String? = null,
    val isEncrypted: Boolean = false,
    val encryptionMode: EncryptionMode = EncryptionMode.NONE,
    val splitPartCount: Int = 1,
    val splitPartMessageIds: List<Long> = emptyList(),
    val splitPartChecksums: List<String> = emptyList(),
    val updatedAt: Long = uploadedAt
)

data class TelegramMediaResult(
    val id: String,
    val chatId: Long,
    val chatTitle: String,
    val messageId: Long,
    val fileId: Int,
    val remoteFileId: String,
    val title: String,
    val performerOrChannel: String,
    val fileName: String,
    val extension: String,
    val mimeType: String,
    val isVideo: Boolean,
    val durationSeconds: Long?,
    val sizeBytes: Long,
    val dateEpochSeconds: Long,
    val isInSavedMessages: Boolean,
    val isPublicChannel: Boolean = false,
    val isDocumentMedia: Boolean = false,
    val alreadyInLibrary: Boolean = false,
    val thumbnailFileId: Int? = null,
    val thumbnailLocalPath: String? = null,
    val miniThumbnailBase64: String? = null
)

data class MediaFormatOption(
    val formatId: String,
    val label: String,
    val extension: String,
    val isVideo: Boolean,
    val resolution: String?,
    val approxSizeBytes: Long?,
    val streamUrl: String?,
    val preset: OutputPreset
)

data class PlaylistEntryPreview(
    val id: String,
    val index: Int,
    val title: String,
    val channel: String,
    val durationSeconds: Long?,
    val url: String,
    val thumbnailUrl: String?
)

data class SpotifyTrack(
    val title: String,
    val artist: String,
    val album: String,
    val coverUrl: String? = null,
    val durationMs: Long? = null,
    val releaseYear: String? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null
) {
    val searchQuery: String
        get() = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ") + " official audio"

    val videoSearchQuery: String
        get() = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ")
}

data class SearchResult(
    val id: String,
    val title: String,
    val channel: String,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
    val url: String
)

sealed interface UnifiedSearchEntry {
    val key: String
    val score: Int
    val isVideo: Boolean
    val isAudio: Boolean

    data class ArtistItem(
        override val key: String,
        override val score: Int,
        val item: CatalogArtist
    ) : UnifiedSearchEntry {
        override val isVideo: Boolean get() = false
        override val isAudio: Boolean get() = true
    }

    data class AlbumItem(
        override val key: String,
        override val score: Int,
        val item: CatalogRelease
    ) : UnifiedSearchEntry {
        override val isVideo: Boolean get() = false
        override val isAudio: Boolean get() = true
    }

    data class CatalogTrackItem(
        override val key: String,
        override val score: Int,
        val item: CatalogTrack
    ) : UnifiedSearchEntry {
        override val isVideo: Boolean get() = false
        override val isAudio: Boolean get() = true
    }

    data class SavedItem(
        override val key: String,
        override val score: Int,
        val item: LibraryEntry.MediaFile
    ) : UnifiedSearchEntry {
        override val isVideo: Boolean get() = item.isVideo
        override val isAudio: Boolean get() = !item.isVideo
    }

    data class TelegramItem(
        override val key: String,
        override val score: Int,
        val item: TelegramMediaResult
    ) : UnifiedSearchEntry {
        override val isVideo: Boolean get() = item.isVideo
        override val isAudio: Boolean get() = !item.isVideo
    }

    data class YoutubeItem(
        override val key: String,
        override val score: Int,
        val item: SearchResult
    ) : UnifiedSearchEntry {
        override val isVideo: Boolean get() = true
        override val isAudio: Boolean get() = true
    }

    data class TorrentItem(
        override val key: String,
        override val score: Int,
        val item: TorrentSearchResult
    ) : UnifiedSearchEntry {
        override val isVideo: Boolean
            get() = item.preloadedFiles.any { it.extension in setOf("mp4", "mkv", "webm", "mov", "avi") } ||
                item.categoryHint.contains("video", ignoreCase = true) ||
                !item.categoryHint.contains("audio", ignoreCase = true)
        override val isAudio: Boolean
            get() = item.preloadedFiles.any { it.extension in setOf("mp3", "m4a", "flac", "opus", "ogg", "wav", "aac") } ||
                item.categoryHint.contains("audio", ignoreCase = true)
    }
}

data class TorrentFileEntry(
    val index: Int,
    val path: String,
    val name: String,
    val extension: String,
    val sizeBytes: Long,
    val isMedia: Boolean,
    val selected: Boolean = true
)

data class TorrentSearchResult(
    val id: String,
    val title: String,
    val infoHash: String,
    val magnetUri: String,
    val totalSizeBytes: Long,
    val seeders: Int,
    val leechers: Int,
    val indexer: String,
    val categoryHint: String = "Media",
    val fileCount: Int = 0,
    val preloadedFiles: List<TorrentFileEntry> = emptyList()
)

data class TorrentInspectionState(
    val title: String,
    val infoHash: String,
    val magnetOrPath: String,
    val isLocalTorrentFile: Boolean = false,
    val totalSizeBytes: Long = 0L,
    val files: List<TorrentFileEntry> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class MediaPreview(
    val url: String,
    val title: String,
    val uploader: String,
    val thumbnailUrl: String?,
    val sourceType: MediaSourceType,
    val isPlaylist: Boolean,
    val playlistCount: Int,
    val durationSeconds: Long?,
    val directStreamUrl: String? = null,
    val directAudioUrl: String? = null,
    val selectableFormats: List<MediaFormatOption> = emptyList(),
    val playlistEntries: List<PlaylistEntryPreview> = emptyList(),
    val spotifyTracks: List<SpotifyTrack> = emptyList()
)

enum class DownloadJobSource(val label: String) {
    YOUTUBE_LINK("Web / YouTube"),
    TELEGRAM_MEDIA("Telegram"),
    TELEGRAM_UPLOAD("Saved Messages Sync"),
    TORRENT_MAGNET("Torrent / Magnet")
}

enum class DownloadJobStatus(val label: String) {
    QUEUED("Queued"),
    RUNNING("Downloading"),
    PAUSED("Paused"),
    VERIFYING("Verifying"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled")
}

enum class TransferPhase(val label: String) {
    QUEUED("Queued"),
    MATCHING("Matching"),
    CONNECTING("Connecting"),
    TRANSFERRING("Transferring"),
    COPYING("Saving"),
    VERIFYING("Verifying"),
    DONE("Done"),
    FAILED("Failed")
}

data class TransferTelemetry(
    val activeDownloadCount: Int = 0,
    val activeUploadCount: Int = 0,
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val autoBoostActive: Boolean = false
)

data class DownloadJob(
    val id: String,
    val source: DownloadJobSource,
    val title: String,
    val urlOrRef: String,
    val isVideo: Boolean,
    val preset: OutputPreset = OutputPreset.VIDEO_1080P,
    val customFormatId: String? = null,
    val targetFolderId: String? = null,
    val targetPlaylistId: String? = null,
    val subfolderName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val releaseYear: String? = null,
    val batchId: String? = null,
    val batchTitle: String? = null,
    val playlistIndex: Int? = null,
    val playlistTotal: Int? = null,
    val telegramChatId: Long? = null,
    val telegramMessageId: Long? = null,
    val telegramFileId: Int? = null,
    val cloudChannelTitle: String? = null,
    val localFilePath: String? = null,
    val contentUri: String? = null,
    val displayPath: String? = null,
    val mimeType: String? = null,
    val fileName: String? = null,
    val thumbnailUrl: String? = null,
    val useAria2c: Boolean = true,
    val spotifyTrack: SpotifyTrack? = null,
    val phase: TransferPhase = TransferPhase.QUEUED,
    val progressPercent: Float = 0f,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val bytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val statusLine: String = "Waiting in queue...",
    val status: DownloadJobStatus = DownloadJobStatus.QUEUED,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val sponsorBlockEnabled: Boolean = true,
    val embedLyricsEnabled: Boolean = true,
    val encryptionMode: EncryptionMode = EncryptionMode.NONE,
    val splitPartIndex: Int = 0,
    val splitPartCount: Int = 1,
    val isRetryableError: Boolean = true,
    val selectedFileIndices: String? = null
)

data class MediaFolder(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val sortMode: FolderSortMode = FolderSortMode.MANUAL,
    val manualItemOrder: List<String> = emptyList()
)

data class CustomPlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val trackIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val changelog: String,
    val minSdk: Int,
    val abi: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object NotConfigured : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val currentVersion: String) : AppUpdateState
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateState
    data class Downloading(
        val info: AppUpdateInfo,
        val progressPercent: Float,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : AppUpdateState
    data class Verifying(val info: AppUpdateInfo) : AppUpdateState
    data class ReadyToInstall(val info: AppUpdateInfo, val apkPath: String) : AppUpdateState
    data class PermissionRequired(val info: AppUpdateInfo, val apkPath: String) : AppUpdateState
    data class Error(val message: String) : AppUpdateState
}

sealed interface LibraryEntry {
    val id: String
    val name: String
    val lastModified: Long

    data class MediaFile(
        override val id: String,
        override val name: String,
        override val lastModified: Long,
        val extension: String,
        val sizeBytes: Long,
        val mimeType: String,
        val file: File?,
        val contentUri: Uri?,
        val durationSeconds: Long? = null,
        val tags: List<String> = emptyList(),
        val folderId: String? = null,
        val telegramRecord: TelegramIndexRecord? = null,
        val remoteStreamUrl: String? = null,
        val thumbnailUrl: String? = null,
        val miniThumbnailBase64: String? = null,
        val albumName: String? = null,
        val displayPath: String? = null,
        val sourceChannelTitle: String? = null,
        val isCloudOnly: Boolean = false,
        val isCachedLocally: Boolean = false
    ) : LibraryEntry {
        val isVideo: Boolean get() = extension.lowercase() in setOf("mp4", "mkv", "webm", "mov", "avi")
    }
}

enum class RepeatModeState(val label: String) {
    OFF("Repeat Off"),
    ALL("Repeat All"),
    ONE("Repeat One")
}

enum class AudioEqPreset(val label: String, val bands: List<Float>, val bassBoost: Float) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f), 0f),
    BASS_BOOST("Bass", listOf(0.75f, 0.45f, 0f, 0.1f, 0.2f), 0.7f),
    VOCAL("Vocal", listOf(-0.2f, 0.15f, 0.55f, 0.4f, 0.1f), 0.1f),
    ROCK("Rock", listOf(0.5f, 0.2f, -0.15f, 0.35f, 0.55f), 0.35f),
    ELECTRONIC("Electronic", listOf(0.65f, 0.3f, -0.1f, 0.45f, 0.65f), 0.6f),
    ACOUSTIC("Acoustic", listOf(0.3f, 0.2f, 0.15f, 0.3f, 0.35f), 0.15f),
    LATE_NIGHT("Late Night", listOf(0.25f, 0.15f, 0.05f, -0.15f, -0.25f), 0.2f),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f), 0f)
}

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

data class TrackLyrics(
    val trackId: String,
    val isSynced: Boolean,
    val source: String,
    val lines: List<LyricLine>
)

data class PlaybackUiState(
    val currentItem: LibraryEntry.MediaFile? = null,
    val queue: List<LibraryEntry.MediaFile> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isOnlinePreview: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val sleepTimerMinutes: Int? = null,
    val sleepTimerEndsAtMs: Long? = null,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val autoRadioEnabled: Boolean = true,
    val eqEnabled: Boolean = false,
    val eqPreset: AudioEqPreset = AudioEqPreset.FLAT,
    val eqBands: List<Float> = AudioEqPreset.FLAT.bands,
    val bassBoost: Float = 0f,
    val lyrics: TrackLyrics? = null,
    val lyricsLoading: Boolean = false,
    val streamingFromCloud: Boolean = false,
    val artworkUrl: String? = null,
    val accentColorHex: Long = 0xFF1E3A5F,
    val isFullscreenVideo: Boolean = false,
    val inPipMode: Boolean = false,
    val errorMessage: String? = null,
    val gaplessEnabled: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val skipSilenceEnabled: Boolean = false,
    val normalizeLoudnessEnabled: Boolean = false,
    val targetLoudnessMb: Int = 0
)

enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class EncryptionMode(val label: String) {
    NONE("Standard"),
    AES_256_GCM("AES-256 Encrypted")
}

enum class SmartPlaylistKind(val id: String, val title: String, val subtitle: String) {
    RECENTLY_PLAYED("smart_recent", "Recently Played", "Your latest listens"),
    MOST_PLAYED("smart_most_played", "Most Played", "Top tracks by play count"),
    HEAVY_ROTATION("smart_heavy_rotation", "Heavy Rotation", "Played frequently this week"),
    CLOUD_ONLY("smart_cloud_only", "Cloud Drive Only", "Streamed from Telegram Cloud"),
    LOSSLESS_HD("smart_lossless", "Lossless & HD", "FLAC, Opus & high-bitrate audio"),
    LONG_TRACKS("smart_long", "Long Sessions", "Tracks over 10 minutes")
}

enum class BatchMediaTypeFilter(val label: String) {
    ALL("All"),
    AUDIO("Audio"),
    VIDEO("Video")
}

data class BatchFilterOptions(
    val mediaType: BatchMediaTypeFilter = BatchMediaTypeFilter.ALL,
    val minDurationSeconds: Long = 0L,
    val maxDurationSeconds: Long = 0L,
    val includeKeyword: String = "",
    val excludeKeyword: String = "",
    val hideAlreadyDownloaded: Boolean = false
)

data class SplitPartInfo(
    val partIndex: Int,
    val partCount: Int,
    val sizeBytes: Long,
    val sha256: String,
    val telegramMessageId: Long = 0L,
    val uploadedBytes: Long = 0L
)

data class SplitFileManifest(
    val originalFileName: String,
    val totalSizeBytes: Long,
    val chunkSizeBytes: Long,
    val parts: List<SplitPartInfo>,
    val encrypted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class CloudIndexManifest(
    val schemaVersion: Int = 2,
    val deviceId: String,
    val updatedAt: Long,
    val folders: List<MediaFolder> = emptyList(),
    val playlists: List<CustomPlaylist> = emptyList(),
    val records: List<TelegramIndexRecord> = emptyList(),
    val deletedIds: Set<String> = emptySet()
)

data class TrackInsight(
    val itemId: String,
    val title: String,
    val artist: String = "",
    val playCount: Int = 0,
    val skipCount: Int = 0,
    val totalListenMs: Long = 0L,
    val lastPlayedAt: Long = 0L
)

data class ListeningSummary(
    val totalPlays: Int = 0,
    val totalListenMinutes: Long = 0L,
    val topTracks: List<TrackInsight> = emptyList(),
    val recentTracks: List<TrackInsight> = emptyList(),
    val topArtists: List<Pair<String, Int>> = emptyList()
)

data class StorageBreakdown(
    val localDownloadsBytes: Long = 0L,
    val streamCacheBytes: Long = 0L,
    val artworkLyricsCacheBytes: Long = 0L,
    val stagingTempBytes: Long = 0L,
    val cloudTotalBytes: Long = 0L,
    val encryptedCloudBytes: Long = 0L,
    val deviceFreeBytes: Long = 0L,
    val cacheLimitMb: Int = 500
)

data class AudioDspSettings(
    val gaplessEnabled: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val skipSilenceEnabled: Boolean = false,
    val normalizeLoudnessEnabled: Boolean = false,
    val targetLoudnessMb: Int = 0,
    val eqEnabled: Boolean = false,
    val eqPreset: AudioEqPreset = AudioEqPreset.FLAT,
    val eqBands: List<Float> = AudioEqPreset.FLAT.bands,
    val bassBoost: Float = 0f
)

enum class SearchSegment(val label: String) {
    DISCOVER("Discover"),
    DOWNLOADS("Downloads")
}

enum class VideoAspectMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    ZOOM("Zoom")
}

enum class EngineHealthStatus(val label: String) {
    CURRENT("Up to date"),
    CHECKING("Checking…"),
    UPDATING("Updating…"),
    UPDATED("Updated"),
    REPAIRING("Repairing…"),
    NEEDS_WIFI("Wi-Fi paused")
}

data class EngineComponentInfo(
    val id: String,
    val name: String,
    val version: String,
    val status: EngineHealthStatus = EngineHealthStatus.CURRENT,
    val detail: String = ""
)

