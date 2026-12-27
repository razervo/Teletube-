package com.teletube.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.teletube.app.model.CustomPlaylist
import com.teletube.app.model.FolderSortMode
import com.teletube.app.model.LocalRetentionPolicy
import com.teletube.app.model.MediaFolder
import com.teletube.app.model.OutputPreset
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

    fun getOrCreateTdLibDbKey(): ByteArray {
        val existing = securePrefs.getString(KEY_TDLIB_DB_KEY, null)
        if (!existing.isNullOrBlank()) {
            return runCatching { Base64.getDecoder().decode(existing) }
                .getOrElse { generateAndSaveKey() }
        }
        return generateAndSaveKey()
    }

    private fun generateAndSaveKey(): ByteArray {
        val key = ByteArray(32)
        SecureRandom().nextBytes(key)
        securePrefs.edit().putString(KEY_TDLIB_DB_KEY, Base64.getEncoder().encodeToString(key)).apply()
        return key
    }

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
        prefs.getBoolean(KEY_AUTO_UPLOAD, false)

    fun setAutoUploadToSavedMessages(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_UPLOAD, enabled).apply()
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
        prefs.getInt(KEY_MAX_CONCURRENT, 2).coerceIn(1, 3)

    fun setMaxConcurrentDownloads(count: Int) {
        prefs.edit().putInt(KEY_MAX_CONCURRENT, count.coerceIn(1, 3)).apply()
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
                            cachedLocalPath = o.optString("cachedLocalPath").takeIf { it.isNotBlank() }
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
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        tmp.renameTo(target)
    }

    companion object {
        private const val KEY_TDLIB_DB_KEY = "tdlib_db_key"
        private const val KEY_THEME = "theme_pref"
        private const val KEY_DEFAULT_PRESET = "default_preset"
        private const val KEY_AUTO_UPLOAD = "auto_upload_saved_messages"
        private const val KEY_RETENTION_POLICY = "retention_policy"
        private const val KEY_WIFI_ONLY = "wifi_only_downloads"
        private const val KEY_MAX_CONCURRENT = "max_concurrent_downloads"
        private const val KEY_ROOT_ORDER = "root_manual_order"
    }
}
