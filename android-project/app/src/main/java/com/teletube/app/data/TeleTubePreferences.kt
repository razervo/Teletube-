package com.teletube.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.teletube.app.model.AudioEqPreset
import com.teletube.app.model.CustomPlaylist
import com.teletube.app.model.DownloadJob
import com.teletube.app.model.DownloadJobSource
import com.teletube.app.model.DownloadJobStatus
import com.teletube.app.model.FolderSortMode
import com.teletube.app.model.LocalRetentionPolicy
import com.teletube.app.model.MediaFolder
import com.teletube.app.model.OutputPreset
import com.teletube.app.model.TelegramAccountRecord
import com.teletube.app.model.TelegramIndexRecord
import com.teletube.app.model.ThemePreference
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.Base64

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
                            completedAt = o.optLong("completedAt", 0L).takeIf { it > 0L }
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
                            accountId = o.optString("accountId").takeIf { it.isNotBlank() }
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
    }
}
