package com.teletube.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.teletube.app.model.AudioDspSettings
import com.teletube.app.model.AudioEqPreset
import com.teletube.app.model.CloudIndexManifest
import com.teletube.app.model.CustomPlaylist
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobSource
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.EncryptionMode
import com.teletube.app.model.FolderSortMode
import com.teletube.app.model.ListeningSummary
import com.teletube.app.model.LocalRetentionPolicy
import com.teletube.app.model.MediaFolder
import com.teletube.app.model.OutputPreset
import com.teletube.app.model.TelegramAccountRecord
import com.teletube.app.model.TelegramIndexRecord
import com.teletube.app.model.ThemePreference
import com.teletube.app.model.TrackInsight
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

class TeleTubePreferences(context: Context) {

    private val appContext = context.applicationContext

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("teletube_settings", Context.MODE_PRIVATE)

    private val securePrefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            "teletube_secure_store",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        appContext.getSharedPreferences("teletube_secure_fallback", Context.MODE_PRIVATE)
    }

    private val indexFile: File = File(appContext.filesDir, "telegram_drive_index.json")
    private val foldersFile: File = File(appContext.filesDir, "media_folders.json")
    private val playlistsFile: File = File(appContext.filesDir, "custom_playlists.json")
    private val itemMetaFile: File = File(appContext.filesDir, "media_item_meta.json")
    private val downloadHistoryFile: File = File(appContext.filesDir, "download_history.json")
    private val accountsFile: File = File(appContext.filesDir, "telegram_accounts.json")
    private val insightsFile: File = File(appContext.filesDir, "listening_insights.json")
    private val deletedIdsFile: File = File(appContext.filesDir, "cloud_index_tombstones.json")

    // --- Per-Account Encrypted TDLib Database Keys ---

    fun getOrCreateTdLibDbKey(accountId: String = DEFAULT_ACCOUNT_ID): ByteArray {
        val keyName = if (accountId == DEFAULT_ACCOUNT_ID) KEY_TDLIB_DB_KEY else "${KEY_TDLIB_DB_KEY}_$accountId"
        val existing = securePrefs.getString(keyName, null)
        if (!existing.isNullOrBlank()) {
            return runCatching { Base64.getDecoder().decode(existing) }
                .getOrElse { generateAndSaveKey(keyName) }
        }
        return generateAndSaveKey(keyName)
    }

    fun removeTdLibDbKey(accountId: String) {
        val keyName = if (accountId == DEFAULT_ACCOUNT_ID) KEY_TDLIB_DB_KEY else "${KEY_TDLIB_DB_KEY}_$accountId"
        securePrefs.edit().remove(keyName).apply()
    }

    private fun generateAndSaveKey(keyName: String): ByteArray {
        val key = ByteArray(32)
        SecureRandom().nextBytes(key)
        securePrefs.edit().putString(keyName, Base64.getEncoder().encodeToString(key)).apply()
        return key
    }

    // --- Multi-Account Telegram Registry ---

    fun getActiveAccountId(): String =
        prefs.getString(KEY_ACTIVE_ACCOUNT_ID, DEFAULT_ACCOUNT_ID)?.takeIf { it.isNotBlank() } ?: DEFAULT_ACCOUNT_ID

    fun setActiveAccountId(accountId: String) {
        prefs.edit().putString(KEY_ACTIVE_ACCOUNT_ID, accountId).apply()
    }

    fun getAccounts(): List<TelegramAccountRecord> {
        if (!accountsFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(accountsFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("accountId")
                    if (id.isBlank()) continue
                    add(
                        TelegramAccountRecord(
                            accountId = id,
                            userId = o.optLong("userId"),
                            displayName = o.optString("displayName", "Telegram User"),
                            username = o.optString("username").takeIf { it.isNotBlank() },
                            maskedPhone = o.optString("maskedPhone"),
                            addedAt = o.optLong("addedAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun upsertAccount(account: TelegramAccountRecord) {
        val list = getAccounts().toMutableList()
        val idx = list.indexOfFirst { it.accountId == account.accountId || (account.userId != 0L && it.userId == account.userId) }
        if (idx >= 0) list[idx] = account else list.add(account)
        saveAccounts(list)
    }

    fun removeAccount(accountId: String) {
        saveAccounts(getAccounts().filterNot { it.accountId == accountId })
    }

    private fun saveAccounts(accounts: List<TelegramAccountRecord>) {
        val arr = JSONArray()
        accounts.forEach { a ->
            arr.put(
                JSONObject()
                    .put("accountId", a.accountId)
                    .put("userId", a.userId)
                    .put("displayName", a.displayName)
                    .put("username", a.username ?: "")
                    .put("maskedPhone", a.maskedPhone)
                    .put("addedAt", a.addedAt)
            )
        }
        atomicWrite(accountsFile, arr.toString())
    }

    // --- Core Settings ---

    fun getThemePreference(): ThemePreference {
        val raw = prefs.getString(KEY_THEME, ThemePreference.DARK.name)
        return runCatching { ThemePreference.valueOf(raw ?: ThemePreference.DARK.name) }
            .getOrDefault(ThemePreference.DARK)
    }

    fun setThemePreference(theme: ThemePreference) {
        prefs.edit().putString(KEY_THEME, theme.name).apply()
    }

    fun getDefaultPreset(): OutputPreset =
        OutputPreset.byId(prefs.getString(KEY_DEFAULT_PRESET, OutputPreset.AUDIO_MP3_320.id))

    fun setDefaultPreset(preset: OutputPreset) {
        prefs.edit().putString(KEY_DEFAULT_PRESET, preset.id).apply()
    }

    fun getAutoUploadToSavedMessages(): Boolean =
        prefs.getBoolean(KEY_AUTO_UPLOAD, true)

    fun setAutoUploadToSavedMessages(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_UPLOAD, enabled).apply()
    }

    fun getCloudChannelId(accountId: String = getActiveAccountId()): Long =
        prefs.getLong("${KEY_CLOUD_CHANNEL_ID}_$accountId", 0L)

    fun setCloudChannel(accountId: String, chatId: Long, title: String) {
        prefs.edit()
            .putLong("${KEY_CLOUD_CHANNEL_ID}_$accountId", chatId)
            .putString("${KEY_CLOUD_CHANNEL_TITLE}_$accountId", title)
            .apply()
    }

    fun getCloudChannelTitle(accountId: String = getActiveAccountId()): String =
        prefs.getString("${KEY_CLOUD_CHANNEL_TITLE}_$accountId", null)?.takeIf { it.isNotBlank() }
            ?: "TeleTube Cloud"

    fun clearCloudChannel(accountId: String) {
        prefs.edit()
            .remove("${KEY_CLOUD_CHANNEL_ID}_$accountId")
            .remove("${KEY_CLOUD_CHANNEL_TITLE}_$accountId")
            .apply()
    }

    fun getRetentionPolicy(): LocalRetentionPolicy {
        val raw = prefs.getString(KEY_RETENTION_POLICY, LocalRetentionPolicy.KEEP_LOCAL.name)
        return runCatching {
            LocalRetentionPolicy.valueOf(raw ?: LocalRetentionPolicy.KEEP_LOCAL.name)
        }.getOrDefault(LocalRetentionPolicy.KEEP_LOCAL)
    }

    fun setRetentionPolicy(policy: LocalRetentionPolicy) {
        prefs.edit().putString(KEY_RETENTION_POLICY, policy.name).apply()
    }

    fun getWifiOnlyDownloads(): Boolean =
        prefs.getBoolean(KEY_WIFI_ONLY, false)

    fun setWifiOnlyDownloads(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
    }

    fun getMaxConcurrentDownloads(): Int =
        prefs.getInt(KEY_MAX_CONCURRENT, 3).coerceIn(1, 4)

    fun setMaxConcurrentDownloads(count: Int) {
        prefs.edit().putInt(KEY_MAX_CONCURRENT, count.coerceIn(1, 4)).apply()
    }

    // --- Persistent Download Queue & Storage Link History ---

    fun getDownloadHistory(): List<DownloadJob> {
        if (!downloadHistoryFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(downloadHistoryFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    val source = runCatching {
                        DownloadJobSource.valueOf(o.optString("source", DownloadJobSource.YOUTUBE_LINK.name))
                    }.getOrDefault(DownloadJobSource.YOUTUBE_LINK)
                    val savedStatus = runCatching {
                        DownloadJobStatus.valueOf(o.optString("status", DownloadJobStatus.COMPLETED.name))
                    }.getOrDefault(DownloadJobStatus.COMPLETED)
                    val effectiveStatus = when (savedStatus) {
                        DownloadJobStatus.RUNNING, DownloadJobStatus.VERIFYING, DownloadJobStatus.QUEUED ->
                            DownloadJobStatus.PAUSED
                        else -> savedStatus
                    }
                    add(
                        DownloadJob(
                            id = id,
                            source = source,
                            title = o.optString("title", "Media"),
                            urlOrRef = o.optString("urlOrRef"),
                            isVideo = o.optBoolean("isVideo", false),
                            preset = OutputPreset.byId(o.optString("presetId")),
                            targetFolderId = o.optString("targetFolderId").takeIf { it.isNotBlank() },
                            targetPlaylistId = o.optString("targetPlaylistId").takeIf { it.isNotBlank() },
                            subfolderName = o.optString("subfolderName").takeIf { it.isNotBlank() },
                            artistName = o.optString("artistName").takeIf { it.isNotBlank() },
                            albumName = o.optString("albumName").takeIf { it.isNotBlank() },
                            releaseYear = o.optString("releaseYear").takeIf { it.isNotBlank() },
                            batchId = o.optString("batchId").takeIf { it.isNotBlank() },
                            batchTitle = o.optString("batchTitle").takeIf { it.isNotBlank() },
                            playlistIndex = o.optInt("playlistIndex", 0).takeIf { it > 0 },
                            playlistTotal = o.optInt("playlistTotal", 0).takeIf { it > 0 },
                            telegramChatId = o.optLong("telegramChatId", 0L).takeIf { it != 0L },
                            telegramMessageId = o.optLong("telegramMessageId", 0L).takeIf { it != 0L },
                            telegramFileId = o.optInt("telegramFileId", 0).takeIf { it != 0 },
                            cloudChannelTitle = o.optString("cloudChannelTitle").takeIf { it.isNotBlank() },
                            localFilePath = o.optString("localFilePath").takeIf { it.isNotBlank() },
                            contentUri = o.optString("contentUri").takeIf { it.isNotBlank() },
                            displayPath = o.optString("displayPath").takeIf { it.isNotBlank() },
                            mimeType = o.optString("mimeType").takeIf { it.isNotBlank() },
                            fileName = o.optString("fileName").takeIf { it.isNotBlank() },
                            thumbnailUrl = o.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                            phase = when (effectiveStatus) {
                                DownloadJobStatus.COMPLETED -> com.teletube.app.model.TransferPhase.DONE
                                DownloadJobStatus.FAILED -> com.teletube.app.model.TransferPhase.FAILED
                                else -> com.teletube.app.model.TransferPhase.QUEUED
                            },
                            progressPercent = o.optDouble("progressPercent", 0.0).toFloat(),
                            bytesDownloaded = o.optLong("bytesDownloaded", 0L),
                            totalBytes = o.optLong("totalBytes", 0L),
                            statusLine = if (effectiveStatus == DownloadJobStatus.PAUSED && savedStatus != DownloadJobStatus.PAUSED) {
                                "Interrupted · Tap Retry"
                            } else {
                                o.optString("statusLine", effectiveStatus.label)
                            },
                            status = effectiveStatus,
                            errorMessage = o.optString("errorMessage").takeIf { it.isNotBlank() },
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            completedAt = o.optLong("completedAt", 0L).takeIf { it > 0L },
                            sponsorBlockEnabled = o.optBoolean("sponsorBlockEnabled", true),
                            embedLyricsEnabled = o.optBoolean("embedLyricsEnabled", true),
                            encryptionMode = runCatching {
                                EncryptionMode.valueOf(o.optString("encryptionMode", EncryptionMode.NONE.name))
                            }.getOrDefault(EncryptionMode.NONE),
                            splitPartIndex = o.optInt("splitPartIndex", 0),
                            splitPartCount = o.optInt("splitPartCount", 1).coerceAtLeast(1),
                            isRetryableError = o.optBoolean("isRetryableError", true),
                            selectedFileIndices = o.optString("selectedFileIndices").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveDownloadHistory(jobs: List<DownloadJob>) {
        val arr = JSONArray()
        jobs.take(60).forEach { j ->
            arr.put(
                JSONObject()
                    .put("id", j.id)
                    .put("source", j.source.name)
                    .put("title", j.title)
                    .put("urlOrRef", j.urlOrRef)
                    .put("isVideo", j.isVideo)
                    .put("presetId", j.preset.id)
                    .put("targetFolderId", j.targetFolderId ?: "")
                    .put("targetPlaylistId", j.targetPlaylistId ?: "")
                    .put("subfolderName", j.subfolderName ?: "")
                    .put("artistName", j.artistName ?: "")
                    .put("albumName", j.albumName ?: "")
                    .put("releaseYear", j.releaseYear ?: "")
                    .put("batchId", j.batchId ?: "")
                    .put("batchTitle", j.batchTitle ?: "")
                    .put("playlistIndex", j.playlistIndex ?: 0)
                    .put("playlistTotal", j.playlistTotal ?: 0)
                    .put("telegramChatId", j.telegramChatId ?: 0L)
                    .put("telegramMessageId", j.telegramMessageId ?: 0L)
                    .put("telegramFileId", j.telegramFileId ?: 0)
                    .put("cloudChannelTitle", j.cloudChannelTitle ?: "")
                    .put("localFilePath", j.localFilePath ?: "")
                    .put("contentUri", j.contentUri ?: "")
                    .put("displayPath", j.displayPath ?: "")
                    .put("mimeType", j.mimeType ?: "")
                    .put("fileName", j.fileName ?: "")
                    .put("thumbnailUrl", j.thumbnailUrl ?: "")
                    .put("progressPercent", j.progressPercent.toDouble())
                    .put("bytesDownloaded", j.bytesDownloaded)
                    .put("totalBytes", j.totalBytes)
                    .put("statusLine", j.statusLine)
                    .put("status", j.status.name)
                    .put("errorMessage", j.errorMessage ?: "")
                    .put("createdAt", j.createdAt)
                    .put("completedAt", j.completedAt ?: 0L)
                    .put("sponsorBlockEnabled", j.sponsorBlockEnabled)
                    .put("embedLyricsEnabled", j.embedLyricsEnabled)
                    .put("encryptionMode", j.encryptionMode.name)
                    .put("splitPartIndex", j.splitPartIndex)
                    .put("splitPartCount", j.splitPartCount)
                    .put("isRetryableError", j.isRetryableError)
                    .put("selectedFileIndices", j.selectedFileIndices ?: "")
            )
        }
        atomicWrite(downloadHistoryFile, arr.toString())
    }

    // --- Telegram Saved Messages / Drive Index ---

    fun getTelegramIndex(): List<TelegramIndexRecord> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val tagsJson = o.optJSONArray("tags") ?: JSONArray()
                    val tags = buildList {
                        for (t in 0 until tagsJson.length()) {
                            val tag = tagsJson.optString(t).trim()
                            if (tag.isNotBlank()) add(tag)
                        }
                    }
                    add(
                        TelegramIndexRecord(
                            id = o.optString("id"),
                            fileName = o.optString("fileName"),
                            extension = o.optString("extension"),
                            sizeBytes = o.optLong("sizeBytes"),
                            mimeType = o.optString("mimeType"),
                            fileId = o.optInt("fileId"),
                            remoteFileId = o.optString("remoteFileId"),
                            messageId = o.optLong("messageId"),
                            chatId = o.optLong("chatId"),
                            uploadedAt = o.optLong("uploadedAt"),
                            verified = o.optBoolean("verified", false),
                            durationSeconds = o.optLong("durationSeconds", -1L).takeIf { it > 0 },
                            folderId = o.optString("folderId").takeIf { it.isNotBlank() },
                            tags = tags,
                            cachedLocalPath = o.optString("cachedLocalPath").takeIf { it.isNotBlank() },
                            accountId = o.optString("accountId").takeIf { it.isNotBlank() },
                            isEncrypted = o.optBoolean("isEncrypted", false),
                            encryptionMode = runCatching {
                                EncryptionMode.valueOf(o.optString("encryptionMode", EncryptionMode.NONE.name))
                            }.getOrDefault(EncryptionMode.NONE),
                            splitPartCount = o.optInt("splitPartCount", 1).coerceAtLeast(1),
                            splitPartMessageIds = parseLongList(o.optJSONArray("splitPartMessageIds")),
                            splitPartChecksums = parseStringList(o.optJSONArray("splitPartChecksums")),
                            updatedAt = o.optLong("updatedAt", o.optLong("uploadedAt"))
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun upsertTelegramIndexRecord(record: TelegramIndexRecord) {
        val list = getTelegramIndex().toMutableList()
        val existingIdx = list.indexOfFirst {
            it.id == record.id ||
                (it.chatId == record.chatId && it.messageId == record.messageId && record.messageId != 0L) ||
                it.fileName.equals(record.fileName, ignoreCase = true)
        }
        if (existingIdx >= 0) list[existingIdx] = record else list.add(0, record)
        saveTelegramIndex(list)
    }

    fun removeTelegramIndexRecord(id: String) {
        saveTelegramIndex(getTelegramIndex().filterNot { it.id == id })
        recordCloudTombstone(id)
    }

    fun getCloudChannelRecords(accountId: String, chatId: Long): List<TelegramIndexRecord> =
        getTelegramIndex().filter {
            it.chatId == chatId && (it.accountId.isNullOrBlank() || it.accountId == accountId)
        }

    fun removeCloudMessagesByIds(accountId: String, chatId: Long, messageIds: Set<Long>): Int {
        if (messageIds.isEmpty()) return 0
        val current = getTelegramIndex()
        val removedIds = mutableListOf<String>()
        val remaining = current.filterNot { record ->
            val belongsToChat = record.chatId == chatId && (record.accountId.isNullOrBlank() || record.accountId == accountId)
            val matched = belongsToChat && record.messageId in messageIds
            if (matched) removedIds += record.id
            matched
        }
        if (removedIds.isNotEmpty()) {
            saveTelegramIndex(remaining)
            removedIds.forEach { recordCloudTombstone(it) }
        }
        return removedIds.size
    }

    /**
     * Merges media records fetched directly from the TeleTube Cloud channel (including files
     * uploaded externally outside this app). Preserves existing folder/tag/cachedLocalPath
     * metadata and prunes deleted messages reliably on deletion updates or authoritative scans.
     */
    fun mergeCloudChannelRecords(
        accountId: String,
        chatId: Long,
        remoteRecords: List<TelegramIndexRecord>,
        pruneMissing: Boolean,
        confirmedDeletedMessageIds: Set<Long> = emptySet()
    ): Int {
        val current = getTelegramIndex()
        val tombstones = getCloudTombstones()
        val remoteByMsgId = remoteRecords.associateBy { it.messageId }
        val keptOtherChats = current.filterNot {
            it.chatId == chatId && (it.accountId.isNullOrBlank() || it.accountId == accountId)
        }
        val existingForChat = current.filter {
            it.chatId == chatId && (it.accountId.isNullOrBlank() || it.accountId == accountId)
        }
        val existingByMsgId = existingForChat.associateBy { it.messageId }
        val existingByName = existingForChat.associateBy { it.fileName.lowercase() }

        val mergedForChat = remoteRecords
            .filterNot { it.messageId in confirmedDeletedMessageIds || it.id in tombstones }
            .map { remote ->
                val prev = existingByMsgId[remote.messageId] ?: existingByName[remote.fileName.lowercase()]
                if (prev != null) {
                    remote.copy(
                        cachedLocalPath = prev.cachedLocalPath ?: remote.cachedLocalPath,
                        folderId = prev.folderId ?: remote.folderId,
                        tags = prev.tags.ifEmpty { remote.tags },
                        durationSeconds = remote.durationSeconds ?: prev.durationSeconds,
                        verified = remote.verified || prev.verified
                    )
                } else {
                    remote
                }
            }
            .toMutableList()

        if (!pruneMissing) {
            existingForChat.forEach { prev ->
                if (prev.messageId !in remoteByMsgId &&
                    prev.messageId !in confirmedDeletedMessageIds &&
                    prev.id !in tombstones &&
                    mergedForChat.none { it.fileName.equals(prev.fileName, ignoreCase = true) }
                ) {
                    mergedForChat += prev
                }
            }
        } else {
            // Record tombstones for messages removed directly in Telegram so sync payloads stay clean
            existingForChat
                .filter { prev -> prev.messageId > 0L && prev.messageId !in remoteByMsgId }
                .forEach { removed -> recordCloudTombstone(removed.id) }
        }

        val combined = (mergedForChat.sortedByDescending { it.uploadedAt } + keptOtherChats)
            .distinctBy { it.id }
        saveTelegramIndex(combined)
        return mergedForChat.size
    }

    private fun saveTelegramIndex(records: List<TelegramIndexRecord>) {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("fileName", r.fileName)
                    .put("extension", r.extension)
                    .put("sizeBytes", r.sizeBytes)
                    .put("mimeType", r.mimeType)
                    .put("fileId", r.fileId)
                    .put("remoteFileId", r.remoteFileId)
                    .put("messageId", r.messageId)
                    .put("chatId", r.chatId)
                    .put("uploadedAt", r.uploadedAt)
                    .put("verified", r.verified)
                    .put("durationSeconds", r.durationSeconds ?: -1L)
                    .put("folderId", r.folderId ?: "")
                    .put("tags", JSONArray(r.tags))
                    .put("cachedLocalPath", r.cachedLocalPath ?: "")
                    .put("accountId", r.accountId ?: "")
                    .put("isEncrypted", r.isEncrypted)
                    .put("encryptionMode", r.encryptionMode.name)
                    .put("splitPartCount", r.splitPartCount)
                    .put("splitPartMessageIds", JSONArray(r.splitPartMessageIds))
                    .put("splitPartChecksums", JSONArray(r.splitPartChecksums))
                    .put("updatedAt", r.updatedAt)
            )
        }
        atomicWrite(indexFile, arr.toString())
    }

    // --- Nested Folders ---

    fun getFolders(): List<MediaFolder> {
        if (!foldersFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(foldersFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val orderJson = o.optJSONArray("manualItemOrder") ?: JSONArray()
                    val order = buildList {
                        for (j in 0 until orderJson.length()) {
                            add(orderJson.optString(j))
                        }
                    }
                    val sortMode = runCatching {
                        FolderSortMode.valueOf(o.optString("sortMode", FolderSortMode.MANUAL.name))
                    }.getOrDefault(FolderSortMode.MANUAL)
                    add(
                        MediaFolder(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            parentId = o.optString("parentId").takeIf { it.isNotBlank() },
                            createdAt = o.optLong("createdAt"),
                            sortMode = sortMode,
                            manualItemOrder = order
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveFolders(folders: List<MediaFolder>) {
        val arr = JSONArray()
        folders.forEach { f ->
            arr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("parentId", f.parentId ?: "")
                    .put("createdAt", f.createdAt)
                    .put("sortMode", f.sortMode.name)
                    .put("manualItemOrder", JSONArray(f.manualItemOrder))
            )
        }
        atomicWrite(foldersFile, arr.toString())
    }

    // --- Custom Playlists ---

    fun getPlaylists(): List<CustomPlaylist> {
        if (!playlistsFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(playlistsFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val tracksJson = o.optJSONArray("trackIds") ?: JSONArray()
                    val tracks = buildList {
                        for (j in 0 until tracksJson.length()) {
                            add(tracksJson.optString(j))
                        }
                    }
                    add(
                        CustomPlaylist(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            description = o.optString("description"),
                            trackIds = tracks,
                            createdAt = o.optLong("createdAt"),
                            updatedAt = o.optLong("updatedAt")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun savePlaylists(playlists: List<CustomPlaylist>) {
        val arr = JSONArray()
        playlists.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("description", p.description)
                    .put("trackIds", JSONArray(p.trackIds))
                    .put("createdAt", p.createdAt)
                    .put("updatedAt", p.updatedAt)
            )
        }
        atomicWrite(playlistsFile, arr.toString())
    }

    // --- Item Folder Assignments & Tags (Decoupled from Disk Paths) ---

    fun getItemFolderMap(): Map<String, String?> = readItemMetaObj("folders").let { obj ->
        buildMap {
            obj.keys().forEach { key ->
                put(key, obj.optString(key).takeIf { it.isNotBlank() })
            }
        }
    }

    fun setItemFolder(itemId: String, folderId: String?) {
        updateItemMetaSection("folders") { obj ->
            if (folderId.isNullOrBlank()) obj.remove(itemId) else obj.put(itemId, folderId)
        }
    }

    fun getItemTagsMap(): Map<String, List<String>> = readItemMetaObj("tags").let { obj ->
        buildMap {
            obj.keys().forEach { key ->
                val arr = obj.optJSONArray(key) ?: JSONArray()
                put(
                    key,
                    buildList {
                        for (i in 0 until arr.length()) {
                            val tag = arr.optString(i).trim()
                            if (tag.isNotBlank()) add(tag)
                        }
                    }
                )
            }
        }
    }

    fun setItemTags(itemId: String, tags: List<String>) {
        updateItemMetaSection("tags") { obj ->
            val cleaned = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (cleaned.isEmpty()) obj.remove(itemId) else obj.put(itemId, JSONArray(cleaned))
        }
    }

    fun getItemAlbumMap(): Map<String, String> = readItemMetaObj("albums").let { obj ->
        buildMap {
            obj.keys().forEach { key ->
                val value = obj.optString(key).trim()
                if (value.isNotBlank()) put(key, value)
            }
        }
    }

    fun setItemAlbum(itemId: String, albumName: String?) {
        updateItemMetaSection("albums") { obj ->
            val cleaned = albumName?.trim().orEmpty()
            if (cleaned.isBlank()) obj.remove(itemId) else obj.put(itemId, cleaned)
        }
    }

    /**
     * Migrates folder assignment, tags, album metadata, manual order, playlists,
     * and Telegram cloud index references cleanly when a file is renamed.
     */
    fun renameItemMeta(oldId: String, newId: String, oldFileName: String, newFileName: String) {
        if (oldId != newId) {
            val root = readItemMetaRoot()
            listOf("folders", "tags", "albums").forEach { section ->
                val obj = root.optJSONObject(section)
                if (obj != null && obj.has(oldId)) {
                    obj.put(newId, obj.get(oldId))
                    obj.remove(oldId)
                    root.put(section, obj)
                }
            }
            atomicWrite(itemMetaFile, root.toString())

            val rootOrder = getRootManualOrder()
            if (rootOrder.contains(oldId)) {
                setRootManualOrder(rootOrder.map { if (it == oldId) newId else it })
            }

            val updatedFolders = getFolders().map { f ->
                if (f.manualItemOrder.contains(oldId)) {
                    f.copy(manualItemOrder = f.manualItemOrder.map { if (it == oldId) newId else it })
                } else f
            }
            saveFolders(updatedFolders)

            val updatedPlaylists = getPlaylists().map { p ->
                if (p.trackIds.contains(oldId)) {
                    p.copy(
                        trackIds = p.trackIds.map { if (it == oldId) newId else it },
                        updatedAt = System.currentTimeMillis()
                    )
                } else p
            }
            savePlaylists(updatedPlaylists)
        }

        val index = getTelegramIndex()
        var indexChanged = false
        val updatedIndex = index.map { rec ->
            if (rec.id == oldId || rec.fileName.equals(oldFileName, ignoreCase = true)) {
                indexChanged = true
                rec.copy(
                    fileName = newFileName,
                    extension = newFileName.substringAfterLast('.', rec.extension).lowercase()
                )
            } else rec
        }
        if (indexChanged) saveTelegramIndex(updatedIndex)
    }

    fun deleteItemMeta(itemId: String) {
        val root = readItemMetaRoot()
        var changed = false
        listOf("folders", "tags", "albums").forEach { section ->
            val obj = root.optJSONObject(section)
            if (obj != null && obj.has(itemId)) {
                obj.remove(itemId)
                root.put(section, obj)
                changed = true
            }
        }
        if (changed) atomicWrite(itemMetaFile, root.toString())
    }

    fun getRootManualOrder(): List<String> {
        val raw = prefs.getString(KEY_ROOT_ORDER, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList { for (i in 0 until arr.length()) add(arr.optString(i)) }
        }.getOrDefault(emptyList())
    }

    fun setRootManualOrder(order: List<String>) {
        prefs.edit().putString(KEY_ROOT_ORDER, JSONArray(order).toString()).apply()
    }

    fun getLastNotifiedUpdateCode(): Int =
        prefs.getInt(KEY_LAST_NOTIFIED_UPDATE_CODE, 0)

    fun setLastNotifiedUpdateCode(versionCode: Int) {
        prefs.edit().putInt(KEY_LAST_NOTIFIED_UPDATE_CODE, versionCode).apply()
    }

    // --- Playback Cache, Auto Radio, EQ & Cached Lyrics ---

    fun getPlaybackCacheLimitMb(): Int =
        prefs.getInt(KEY_CACHE_LIMIT_MB, 500).coerceIn(100, 2048)

    fun setPlaybackCacheLimitMb(limitMb: Int) {
        prefs.edit().putInt(KEY_CACHE_LIMIT_MB, limitMb.coerceIn(100, 2048)).apply()
    }

    fun getAutoRadioEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_RADIO, true)

    fun setAutoRadioEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_RADIO, enabled).apply()
    }

    fun getEqEnabled(): Boolean =
        prefs.getBoolean(KEY_EQ_ENABLED, false)

    fun setEqEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EQ_ENABLED, enabled).apply()
    }

    fun getEqPreset(): AudioEqPreset {
        val raw = prefs.getString(KEY_EQ_PRESET, AudioEqPreset.FLAT.name)
        return runCatching { AudioEqPreset.valueOf(raw ?: AudioEqPreset.FLAT.name) }
            .getOrDefault(AudioEqPreset.FLAT)
    }

    fun setEqPreset(preset: AudioEqPreset) {
        prefs.edit().putString(KEY_EQ_PRESET, preset.name).apply()
    }

    fun getEqBands(): List<Float> {
        val raw = prefs.getString(KEY_EQ_BANDS, null) ?: return AudioEqPreset.FLAT.bands
        return runCatching {
            val arr = JSONArray(raw)
            if (arr.length() < 5) AudioEqPreset.FLAT.bands
            else List(5) { idx -> arr.optDouble(idx, 0.0).toFloat().coerceIn(-1f, 1f) }
        }.getOrDefault(AudioEqPreset.FLAT.bands)
    }

    fun setEqBands(bands: List<Float>) {
        val arr = JSONArray()
        bands.take(5).forEach { arr.put(it.coerceIn(-1f, 1f).toDouble()) }
        prefs.edit().putString(KEY_EQ_BANDS, arr.toString()).apply()
    }

    fun getBassBoost(): Float =
        prefs.getFloat(KEY_BASS_BOOST, 0f).coerceIn(0f, 1f)

    fun setBassBoost(amount: Float) {
        prefs.edit().putFloat(KEY_BASS_BOOST, amount.coerceIn(0f, 1f)).apply()
    }

    fun getCachedLyrics(trackId: String): String? {
        val lyricsFile = File(appContext.filesDir, "lyrics_cache.json")
        if (!lyricsFile.exists()) return null
        return runCatching {
            JSONObject(lyricsFile.readText()).optString(trackId).takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun saveCachedLyrics(trackId: String, content: String) {
        val lyricsFile = File(appContext.filesDir, "lyrics_cache.json")
        val root = runCatching {
            if (lyricsFile.exists()) JSONObject(lyricsFile.readText()) else JSONObject()
        }.getOrDefault(JSONObject())
        // Cap cache at 60 tracks so storage stays tiny
        if (root.length() >= 60) {
            val firstKey = root.keys().asSequence().firstOrNull()
            if (firstKey != null) root.remove(firstKey)
        }
        root.put(trackId, content)
        atomicWrite(lyricsFile, root.toString())
    }

    // --- Flagship Download, Encryption, Split, Sync & Audio DSP Settings ---

    fun getSponsorBlockEnabled(): Boolean =
        prefs.getBoolean(KEY_SPONSORBLOCK, true)

    fun setSponsorBlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPONSORBLOCK, enabled).apply()
    }

    fun getAskBeforeDownload(): Boolean =
        prefs.getBoolean(KEY_ASK_BEFORE_DOWNLOAD, false)

    fun setAskBeforeDownload(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ASK_BEFORE_DOWNLOAD, enabled).apply()
    }

    fun getAutoUpdateEnginesOnLaunch(): Boolean =
        prefs.getBoolean(KEY_AUTO_UPDATE_ENGINES_WIFI, true)

    fun setAutoUpdateEnginesOnLaunch(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_UPDATE_ENGINES_WIFI, enabled).apply()
    }

    fun getAutoUpdateEnginesOnWifi(): Boolean = getAutoUpdateEnginesOnLaunch()

    fun setAutoUpdateEnginesOnWifi(enabled: Boolean) {
        setAutoUpdateEnginesOnLaunch(enabled)
    }

    fun getLastEngineCheckAt(): Long =
        prefs.getLong(KEY_LAST_ENGINE_CHECK_AT, 0L)

    fun setLastEngineCheckAt(ts: Long) {
        prefs.edit().putLong(KEY_LAST_ENGINE_CHECK_AT, ts).apply()
    }

    fun getLastEngineVersion(): String =
        prefs.getString(KEY_LAST_ENGINE_VERSION, "2026.12.latest").orEmpty()

    fun setLastEngineVersion(version: String) {
        prefs.edit().putString(KEY_LAST_ENGINE_VERSION, version).apply()
    }

    fun getEmbedLyricsEnabled(): Boolean =
        prefs.getBoolean(KEY_EMBED_LYRICS, true)

    fun setEmbedLyricsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EMBED_LYRICS, enabled).apply()
    }

    fun getYoutubePoToken(): String =
        securePrefs.getString(KEY_YT_PO_TOKEN, null).orEmpty()

    fun setYoutubePoToken(token: String) {
        val cleaned = token.trim()
        if (cleaned.isBlank()) securePrefs.edit().remove(KEY_YT_PO_TOKEN).apply()
        else securePrefs.edit().putString(KEY_YT_PO_TOKEN, cleaned).apply()
    }

    fun getAutoSplitEnabled(): Boolean =
        prefs.getBoolean(KEY_AUTO_SPLIT, true)

    fun setAutoSplitEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SPLIT, enabled).apply()
    }

    fun getEncryptionDefaultEnabled(): Boolean =
        prefs.getBoolean(KEY_ENCRYPT_DEFAULT, false)

    fun setEncryptionDefaultEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENCRYPT_DEFAULT, enabled).apply()
    }

    fun getEncryptionPassphrase(): String? =
        securePrefs.getString(KEY_ENCRYPT_PASSPHRASE, null)?.takeIf { it.isNotBlank() }

    fun setEncryptionPassphrase(passphrase: String?) {
        val cleaned = passphrase?.trim().orEmpty()
        if (cleaned.isBlank()) securePrefs.edit().remove(KEY_ENCRYPT_PASSPHRASE).apply()
        else securePrefs.edit().putString(KEY_ENCRYPT_PASSPHRASE, cleaned).apply()
    }

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
        if (existing != null) return existing
        val created = "tt_${UUID.randomUUID().toString().take(12)}"
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    fun getCloudIndexLastSyncAt(): Long =
        prefs.getLong(KEY_CLOUD_INDEX_LAST_SYNC, 0L)

    fun setCloudIndexLastSyncAt(epochMs: Long) {
        prefs.edit().putLong(KEY_CLOUD_INDEX_LAST_SYNC, epochMs).apply()
    }

    fun getCloudIndexMessageId(accountId: String = getActiveAccountId()): Long =
        prefs.getLong("${KEY_CLOUD_INDEX_MSG_ID}_$accountId", 0L)

    fun setCloudIndexMessageId(accountId: String = getActiveAccountId(), messageId: Long) {
        prefs.edit().putLong("${KEY_CLOUD_INDEX_MSG_ID}_$accountId", messageId).apply()
    }

    fun getCloudTombstones(): Set<String> {
        if (!deletedIdsFile.exists()) return emptySet()
        return runCatching {
            val arr = JSONArray(deletedIdsFile.readText())
            buildSet { for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let(::add) }
        }.getOrDefault(emptySet())
    }

    fun recordCloudTombstone(id: String) {
        if (id.isBlank()) return
        val updated = (getCloudTombstones() + id).toList().takeLast(500)
        atomicWrite(deletedIdsFile, JSONArray(updated).toString())
    }

    fun exportCloudIndexManifest(): CloudIndexManifest = CloudIndexManifest(
        schemaVersion = 2,
        deviceId = getOrCreateDeviceId(),
        updatedAt = System.currentTimeMillis(),
        folders = getFolders(),
        playlists = getPlaylists(),
        records = getTelegramIndex(),
        deletedIds = getCloudTombstones()
    )

    fun mergeCloudIndexManifest(remote: CloudIndexManifest): CloudIndexManifest {
        val mergedDeleted = (getCloudTombstones() + remote.deletedIds).toList().takeLast(500).toSet()
        atomicWrite(deletedIdsFile, JSONArray(mergedDeleted.toList()).toString())

        val foldersById = LinkedHashMap<String, MediaFolder>()
        (getFolders() + remote.folders).forEach { f ->
            if (f.id in mergedDeleted) return@forEach
            val prev = foldersById[f.id]
            if (prev == null || f.createdAt >= prev.createdAt) {
                foldersById[f.id] = f
            }
        }
        val mergedFolders = foldersById.values.toList()
        saveFolders(mergedFolders)

        val playlistsById = LinkedHashMap<String, CustomPlaylist>()
        (getPlaylists() + remote.playlists).forEach { p ->
            if (p.id in mergedDeleted) return@forEach
            val prev = playlistsById[p.id]
            if (prev == null || p.updatedAt >= prev.updatedAt) {
                playlistsById[p.id] = p
            }
        }
        val mergedPlaylists = playlistsById.values.toList()
        savePlaylists(mergedPlaylists)

        val recordsById = LinkedHashMap<String, TelegramIndexRecord>()
        (getTelegramIndex() + remote.records).forEach { r ->
            if (r.id in mergedDeleted) return@forEach
            val prev = recordsById[r.id]
            if (prev == null || r.updatedAt >= prev.updatedAt) {
                recordsById[r.id] = r
            }
        }
        val mergedRecords = recordsById.values.sortedByDescending { it.uploadedAt }
        saveTelegramIndex(mergedRecords)

        val now = System.currentTimeMillis()
        setCloudIndexLastSyncAt(now)
        return CloudIndexManifest(
            schemaVersion = 2,
            deviceId = getOrCreateDeviceId(),
            updatedAt = now,
            folders = mergedFolders,
            playlists = mergedPlaylists,
            records = mergedRecords,
            deletedIds = mergedDeleted
        )
    }

    fun getAudioDspSettings(): AudioDspSettings = AudioDspSettings(
        gaplessEnabled = prefs.getBoolean(KEY_GAPLESS_ENABLED, true),
        crossfadeSeconds = prefs.getInt(KEY_CROSSFADE_SECONDS, 0).coerceIn(0, 12),
        skipSilenceEnabled = prefs.getBoolean(KEY_SKIP_SILENCE, false),
        normalizeLoudnessEnabled = prefs.getBoolean(KEY_NORMALIZE_LOUDNESS, false),
        targetLoudnessMb = prefs.getInt(KEY_TARGET_LOUDNESS_MB, 350).coerceIn(-600, 1200),
        eqEnabled = getEqEnabled(),
        eqPreset = getEqPreset(),
        eqBands = getEqBands(),
        bassBoost = getBassBoost()
    )

    fun saveAudioDspSettings(settings: AudioDspSettings) {
        prefs.edit()
            .putBoolean(KEY_GAPLESS_ENABLED, settings.gaplessEnabled)
            .putInt(KEY_CROSSFADE_SECONDS, settings.crossfadeSeconds.coerceIn(0, 12))
            .putBoolean(KEY_SKIP_SILENCE, settings.skipSilenceEnabled)
            .putBoolean(KEY_NORMALIZE_LOUDNESS, settings.normalizeLoudnessEnabled)
            .putInt(KEY_TARGET_LOUDNESS_MB, settings.targetLoudnessMb.coerceIn(-600, 1200))
            .apply()
        setEqEnabled(settings.eqEnabled)
        setEqPreset(settings.eqPreset)
        setEqBands(settings.eqBands)
        setBassBoost(settings.bassBoost)
    }

    // --- Listening Insights & Smart Playlist History ---

    fun getTrackInsights(): List<TrackInsight> {
        if (!insightsFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(insightsFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("itemId")
                    if (id.isBlank()) continue
                    add(
                        TrackInsight(
                            itemId = id,
                            title = o.optString("title", "Track"),
                            artist = o.optString("artist", ""),
                            playCount = o.optInt("playCount", 0),
                            skipCount = o.optInt("skipCount", 0),
                            totalListenMs = o.optLong("totalListenMs", 0L),
                            lastPlayedAt = o.optLong("lastPlayedAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun recordTrackPlay(itemId: String, title: String, artist: String = "", listenedMs: Long = 0L) {
        if (itemId.isBlank()) return
        val list = getTrackInsights().toMutableList()
        val now = System.currentTimeMillis()
        val idx = list.indexOfFirst { it.itemId == itemId }
        if (idx >= 0) {
            val prev = list[idx]
            list[idx] = prev.copy(
                title = title.ifBlank { prev.title },
                artist = artist.ifBlank { prev.artist },
                playCount = prev.playCount + 1,
                totalListenMs = prev.totalListenMs + listenedMs.coerceAtLeast(0L),
                lastPlayedAt = now
            )
        } else {
            list.add(
                0,
                TrackInsight(
                    itemId = itemId,
                    title = title,
                    artist = artist,
                    playCount = 1,
                    totalListenMs = listenedMs.coerceAtLeast(0L),
                    lastPlayedAt = now
                )
            )
        }
        saveTrackInsights(list.sortedByDescending { it.lastPlayedAt }.take(250))
    }

    fun recordTrackSkip(itemId: String) {
        if (itemId.isBlank()) return
        val list = getTrackInsights().toMutableList()
        val idx = list.indexOfFirst { it.itemId == itemId }
        if (idx >= 0) {
            list[idx] = list[idx].copy(skipCount = list[idx].skipCount + 1)
            saveTrackInsights(list)
        }
    }

    fun getListeningSummary(): ListeningSummary {
        val insights = getTrackInsights()
        val totalPlays = insights.sumOf { it.playCount }
        val totalMinutes = insights.sumOf { it.totalListenMs } / 60_000L
        val topTracks = insights.sortedByDescending { it.playCount }.take(12)
        val recentTracks = insights.sortedByDescending { it.lastPlayedAt }.take(12)
        val topArtists = insights
            .filter { it.artist.isNotBlank() }
            .groupBy { it.artist }
            .map { (artist, items) -> artist to items.sumOf { it.playCount } }
            .sortedByDescending { it.second }
            .take(6)
        return ListeningSummary(
            totalPlays = totalPlays,
            totalListenMinutes = totalMinutes,
            topTracks = topTracks,
            recentTracks = recentTracks,
            topArtists = topArtists
        )
    }

    private fun saveTrackInsights(insights: List<TrackInsight>) {
        val arr = JSONArray()
        insights.forEach { t ->
            arr.put(
                JSONObject()
                    .put("itemId", t.itemId)
                    .put("title", t.title)
                    .put("artist", t.artist)
                    .put("playCount", t.playCount)
                    .put("skipCount", t.skipCount)
                    .put("totalListenMs", t.totalListenMs)
                    .put("lastPlayedAt", t.lastPlayedAt)
            )
        }
        atomicWrite(insightsFile, arr.toString())
    }

    private fun parseLongList(arr: JSONArray?): List<Long> {
        if (arr == null) return emptyList()
        return buildList { for (i in 0 until arr.length()) add(arr.optLong(i)) }
    }

    private fun parseStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList { for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let(::add) }
    }

    private fun readItemMetaRoot(): JSONObject {
        if (!itemMetaFile.exists()) return JSONObject()
        return runCatching { JSONObject(itemMetaFile.readText()) }.getOrDefault(JSONObject())
    }

    private fun readItemMetaObj(section: String): JSONObject =
        readItemMetaRoot().optJSONObject(section) ?: JSONObject()

    private fun updateItemMetaSection(section: String, mutate: (JSONObject) -> Unit) {
        val root = readItemMetaRoot()
        val obj = root.optJSONObject(section) ?: JSONObject()
        mutate(obj)
        root.put(section, obj)
        atomicWrite(itemMetaFile, root.toString())
    }

    private fun atomicWrite(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }

    fun getRecentSearches(): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return runCatching { parseStringList(JSONArray(raw)) }.getOrDefault(emptyList())
    }

    fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2 || clean.startsWith("http", true) || clean.startsWith("magnet:", true)) return
        val updated = (listOf(clean) + getRecentSearches().filterNot { it.equals(clean, ignoreCase = true) }).take(8)
        prefs.edit().putString(KEY_RECENT_SEARCHES, JSONArray(updated).toString()).apply()
    }

    fun removeRecentSearch(query: String) {
        val updated = getRecentSearches().filterNot { it.equals(query, ignoreCase = true) }
        prefs.edit().putString(KEY_RECENT_SEARCHES, JSONArray(updated).toString()).apply()
    }

    fun clearRecentSearches() {
        prefs.edit().remove(KEY_RECENT_SEARCHES).apply()
    }

    fun getLibraryMediaFilter(): com.teletube.app.model.LibraryMediaFilter {
        val raw = prefs.getString(KEY_LIBRARY_MEDIA_FILTER, null)
        return runCatching {
            com.teletube.app.model.LibraryMediaFilter.valueOf(
                raw ?: com.teletube.app.model.LibraryMediaFilter.ALL.name
            )
        }.getOrDefault(com.teletube.app.model.LibraryMediaFilter.ALL)
    }

    fun setLibraryMediaFilter(filter: com.teletube.app.model.LibraryMediaFilter) {
        prefs.edit().putString(KEY_LIBRARY_MEDIA_FILTER, filter.name).apply()
    }

    companion object {
        const val DEFAULT_ACCOUNT_ID = "default"
        private const val KEY_ACTIVE_ACCOUNT_ID = "active_tg_account_id"
        private const val KEY_TDLIB_DB_KEY = "tdlib_db_key"
        private const val KEY_THEME = "theme_pref"
        private const val KEY_DEFAULT_PRESET = "default_preset"
        private const val KEY_AUTO_UPLOAD = "auto_upload_saved_messages"
        private const val KEY_CLOUD_CHANNEL_ID = "cloud_channel_id"
        private const val KEY_CLOUD_CHANNEL_TITLE = "cloud_channel_title"
        private const val KEY_RETENTION_POLICY = "retention_policy"
        private const val KEY_WIFI_ONLY = "wifi_only_downloads"
        private const val KEY_MAX_CONCURRENT = "max_concurrent_downloads"
        private const val KEY_ROOT_ORDER = "root_manual_order"
        private const val KEY_LAST_NOTIFIED_UPDATE_CODE = "last_notified_update_code"
        private const val KEY_CACHE_LIMIT_MB = "playback_cache_limit_mb"
        private const val KEY_AUTO_RADIO = "auto_radio_enabled"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_BANDS = "eq_bands"
        private const val KEY_BASS_BOOST = "eq_bass_boost"
        private const val KEY_SPONSORBLOCK = "sponsorblock_enabled"
        private const val KEY_ASK_BEFORE_DOWNLOAD = "ask_before_download_popup"
        private const val KEY_AUTO_UPDATE_ENGINES_WIFI = "auto_update_engines_wifi"
        private const val KEY_LAST_ENGINE_CHECK_AT = "last_engine_check_at"
        private const val KEY_LAST_ENGINE_VERSION = "last_engine_version"
        private const val KEY_EMBED_LYRICS = "embed_lyrics_enabled"
        private const val KEY_YT_PO_TOKEN = "youtube_po_token"
        private const val KEY_AUTO_SPLIT = "auto_split_2gb_enabled"
        private const val KEY_ENCRYPT_DEFAULT = "encrypt_cloud_default"
        private const val KEY_ENCRYPT_PASSPHRASE = "encrypt_cloud_passphrase"
        private const val KEY_DEVICE_ID = "teletube_device_id"
        private const val KEY_CLOUD_INDEX_LAST_SYNC = "cloud_index_last_sync_at"
        private const val KEY_CLOUD_INDEX_MSG_ID = "cloud_index_msg_id"
        private const val KEY_GAPLESS_ENABLED = "dsp_gapless_enabled"
        private const val KEY_CROSSFADE_SECONDS = "dsp_crossfade_seconds"
        private const val KEY_SKIP_SILENCE = "dsp_skip_silence"
        private const val KEY_NORMALIZE_LOUDNESS = "dsp_normalize_loudness"
        private const val KEY_TARGET_LOUDNESS_MB = "dsp_target_loudness_mb"
        private const val KEY_RECENT_SEARCHES = "recent_search_queries"
        private const val KEY_LIBRARY_MEDIA_FILTER = "library_media_filter"
    }
}

