package com.teletube.app.storage

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.model.LibraryEntry
import java.io.File

/**
 * Reliable Android 8-15 storage manager for Downloads/TeleTube:
 * - On Android 10-15 (Scoped Storage), exports directly through MediaStore.Downloads with IS_PENDING
 *   and returns the real content:// URI plus display path (no fragile direct File writes).
 * - Merges MediaStore entries + legacy files + Telegram Saved Messages index cleanly.
 * - Provides working Open File, Open Folder, Share, and Copy Path actions.
 */
object MediaStorage {

    const val PUBLIC_FOLDER_NAME = "TeleTube"
    private val SUPPORTED_EXTENSIONS = setOf("mp3", "m4a", "aac", "flac", "opus", "ogg", "wav", "mp4", "mkv", "webm", "mov")

    data class ExportedMedia(
        val fileName: String,
        val displayPath: String,
        val mimeType: String,
        val sizeBytes: Long,
        val contentUri: Uri,
        val localFile: File?
    )

    data class ScannedTreeMedia(
        val uri: Uri,
        val name: String,
        val mimeType: String,
        val sizeBytes: Long,
        val relativeSubpath: String
    )

    data class ScannedTreeFolderResult(
        val rootFolderName: String,
        val files: List<ScannedTreeMedia>
    )

    fun createStagingDir(context: Context): File {
        val root = File(context.cacheDir, "MediaStaging").apply { mkdirs() }
        return File(root, "job_${System.currentTimeMillis()}_${(1000..9999).random()}").apply {
            mkdirs()
        }
    }

    fun getPublicDownloadDir(): File {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(downloads, PUBLIC_FOLDER_NAME).apply { mkdirs() }
    }

    fun sanitizeFolderName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\.{2,}"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .take(64)
            .ifBlank { "Collection" }

    /**
     * Sanitizes a potentially nested relative subfolder path such as "Artist Name/Album Title"
     * while strictly preventing path traversal or invalid Android filename characters.
     */
    fun sanitizeRelativeSubpath(raw: String): String {
        val segments = raw.replace('\\', '/')
            .split('/')
            .map { it.trim() }
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .take(3)
            .map { sanitizeFolderName(it) }
        return segments.joinToString("/")
    }

    fun exportStagingFiles(
        context: Context,
        stagingDir: File,
        subfolderName: String? = null
    ): List<ExportedMedia> {
        val mediaFiles = stagingDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in SUPPORTED_EXTENSIONS }
            .toList()

        val cleanSubfolder = subfolderName?.takeIf { it.isNotBlank() }
            ?.let { sanitizeRelativeSubpath(it) }
            ?.takeIf { it.isNotBlank() }
        val exported = mutableListOf<ExportedMedia>()
        val resolver = context.contentResolver
        val existingNames = queryExistingTeleTubeNames(context, cleanSubfolder).toMutableSet()
        val relativePath = if (cleanSubfolder != null) {
            "${Environment.DIRECTORY_DOWNLOADS}/$PUBLIC_FOLDER_NAME/$cleanSubfolder"
        } else {
            "${Environment.DIRECTORY_DOWNLOADS}/$PUBLIC_FOLDER_NAME"
        }
        val displayPrefix = if (cleanSubfolder != null) {
            "Downloads/$PUBLIC_FOLDER_NAME/$cleanSubfolder"
        } else {
            "Downloads/$PUBLIC_FOLDER_NAME"
        }

        mediaFiles.forEach { source ->
            val targetName = uniqueFileNameFromSet(existingNames, source.name)
            existingNames += targetName.lowercase()
            val mime = mimeTypeFor(source.extension)
            val displayPath = "$displayPrefix/$targetName"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, targetName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    runCatching {
                        resolver.openOutputStream(uri)?.use { out ->
                            source.inputStream().use { inp -> inp.copyTo(out, bufferSize = 256 * 1024) }
                        } ?: error("Unable to open MediaStore output stream.")
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        exported += ExportedMedia(
                            fileName = targetName,
                            displayPath = displayPath,
                            mimeType = mime,
                            sizeBytes = source.length(),
                            contentUri = uri,
                            localFile = null
                        )
                    }.onFailure {
                        resolver.delete(uri, null, null)
                        // Fallback copy to app-specific Downloads folder so file is never lost
                        val appFallbackBase = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), PUBLIC_FOLDER_NAME)
                        val appFallbackDir = if (cleanSubfolder != null) File(appFallbackBase, cleanSubfolder) else appFallbackBase
                        appFallbackDir.mkdirs()
                        val dest = File(appFallbackDir, targetName)
                        source.copyTo(dest, overwrite = true)
                        exported += ExportedMedia(
                            fileName = targetName,
                            displayPath = if (cleanSubfolder != null) {
                                "Android/data/${context.packageName}/files/Download/$PUBLIC_FOLDER_NAME/$cleanSubfolder/$targetName"
                            } else {
                                "Android/data/${context.packageName}/files/Download/$PUBLIC_FOLDER_NAME/$targetName"
                            },
                            mimeType = mime,
                            sizeBytes = dest.length(),
                            contentUri = contentUriFor(context, dest),
                            localFile = dest
                        )
                    }
                }
            } else {
                val baseDir = getPublicDownloadDir()
                val targetDir = if (cleanSubfolder != null) File(baseDir, cleanSubfolder).apply { mkdirs() } else baseDir
                val dest = File(targetDir, targetName)
                source.copyTo(dest, overwrite = true)
                exported += ExportedMedia(
                    fileName = targetName,
                    displayPath = displayPath,
                    mimeType = mime,
                    sizeBytes = dest.length(),
                    contentUri = contentUriFor(context, dest),
                    localFile = dest
                )
            }
        }

        return exported
    }

    /**
     * Stages a local cache file directly for TDLib upload in an isolated per-job folder,
     * avoiding a slow MediaStore ContentResolver readback pass.
     */
    fun stageFileForUpload(context: Context, sourceFile: File, targetFileName: String = sourceFile.name): File? {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return null
        return runCatching {
            val uploadRoot = File(context.cacheDir, "UploadStaging").apply { mkdirs() }
            val jobDir = File(uploadRoot, "up_${System.currentTimeMillis()}_${(1000..9999).random()}").apply { mkdirs() }
            val dest = File(jobDir, targetFileName)
            sourceFile.copyTo(dest, overwrite = true)
            dest
        }.getOrNull()
    }

    /**
     * Copies a MediaStore content:// URI to an isolated temporary cache File when needed for TDLib upload.
     */
    fun materializeToTempFile(context: Context, exported: ExportedMedia): File? {
        exported.localFile?.takeIf { it.exists() }?.let { return it }
        return runCatching {
            val uploadRoot = File(context.cacheDir, "UploadStaging").apply { mkdirs() }
            val jobDir = File(uploadRoot, "up_${System.currentTimeMillis()}_${(1000..9999).random()}").apply { mkdirs() }
            val temp = File(jobDir, exported.fileName)
            context.contentResolver.openInputStream(exported.contentUri)?.use { inp ->
                temp.outputStream().use { out -> inp.copyTo(out, bufferSize = 256 * 1024) }
            } ?: return null
            temp
        }.getOrNull()
    }

    fun cleanupUploadStagingFile(file: File?) {
        if (file == null) return
        val parent = file.parentFile
        if (parent != null && parent.parentFile?.name == "UploadStaging") {
            runCatching { parent.deleteRecursively() }
        } else if (file.absolutePath.contains("UploadStaging")) {
            runCatching { file.delete() }
        }
    }

    fun loadAllMediaItems(context: Context): List<LibraryEntry.MediaFile> {
        val prefs = TeleTubePreferences(context)
        val cloudRecords = prefs.getTelegramIndex()
        val folderMap = prefs.getItemFolderMap()
        val tagsMap = prefs.getItemTagsMap()
        val albumMap = prefs.getItemAlbumMap()

        val cloudByName = cloudRecords.associateBy { it.fileName.lowercase() }
        val matchedCloudIds = mutableSetOf<String>()
        val seenKeys = mutableSetOf<String>()
        val result = mutableListOf<LibraryEntry.MediaFile>()

        // 1. Android 10-15 Scoped Storage MediaStore.Downloads entries (including subfolders)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreItems(context).forEach { ms ->
                val dedupeKey = "${ms.subfolder.orEmpty().lowercase()}/${ms.name.lowercase()}"
                if (!seenKeys.add(dedupeKey)) return@forEach
                val id = "local_${ms.name}"
                val cloud = cloudByName[ms.name.lowercase()]
                if (cloud != null) matchedCloudIds += cloud.id
                val dispPath = if (!ms.subfolder.isNullOrBlank()) {
                    "Downloads/$PUBLIC_FOLDER_NAME/${ms.subfolder}/${ms.name}"
                } else {
                    "Downloads/$PUBLIC_FOLDER_NAME/${ms.name}"
                }
                result += LibraryEntry.MediaFile(
                    id = id,
                    name = ms.name,
                    lastModified = ms.lastModified,
                    extension = ms.name.substringAfterLast('.', "mp3").lowercase(),
                    sizeBytes = ms.sizeBytes,
                    mimeType = ms.mimeType,
                    file = null,
                    contentUri = ms.uri,
                    durationSeconds = cloud?.durationSeconds,
                    tags = tagsMap[id].orEmpty().ifEmpty { cloud?.tags.orEmpty() },
                    folderId = folderMap[id] ?: cloud?.folderId,
                    telegramRecord = cloud,
                    albumName = albumMap[id] ?: ms.subfolder,
                    displayPath = dispPath,
                    isCloudOnly = false,
                    isCachedLocally = true
                )
            }
        }

        // 2. Legacy / direct Downloads/TeleTube files + nested playlist subfolders
        val candidateDirs = listOfNotNull(
            runCatching { getPublicDownloadDir() }.getOrNull(),
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { File(it, PUBLIC_FOLDER_NAME) }
        )
        candidateDirs.forEach { baseDir ->
            if (!baseDir.exists()) return@forEach
            baseDir.walkTopDown()
                .maxDepth(3)
                .filter { it.isFile && it.extension.lowercase() in SUPPORTED_EXTENSIONS }
                .forEach { file ->
                    val relSub = file.parentFile
                        ?.takeIf { it.absolutePath != baseDir.absolutePath }
                        ?.relativeToOrNull(baseDir)
                        ?.path
                        ?.replace('\\', '/')
                    val dedupeKey = "${relSub.orEmpty().lowercase()}/${file.name.lowercase()}"
                    if (!seenKeys.add(dedupeKey)) return@forEach
                    val id = "local_${file.name}"
                    val cloud = cloudByName[file.name.lowercase()]
                    if (cloud != null) matchedCloudIds += cloud.id
                    val dispPath = if (!relSub.isNullOrBlank()) {
                        "Downloads/$PUBLIC_FOLDER_NAME/$relSub/${file.name}"
                    } else {
                        "Downloads/$PUBLIC_FOLDER_NAME/${file.name}"
                    }
                    result += LibraryEntry.MediaFile(
                        id = id,
                        name = file.name,
                        lastModified = file.lastModified(),
                        extension = file.extension.lowercase(),
                        sizeBytes = file.length(),
                        mimeType = mimeTypeFor(file.extension),
                        file = file,
                        contentUri = contentUriFor(context, file),
                        durationSeconds = cloud?.durationSeconds,
                        tags = tagsMap[id].orEmpty().ifEmpty { cloud?.tags.orEmpty() },
                        folderId = folderMap[id] ?: cloud?.folderId,
                        telegramRecord = cloud,
                        albumName = albumMap[id] ?: relSub,
                        displayPath = dispPath,
                        isCloudOnly = false,
                        isCachedLocally = true
                    )
                }
        }

        // 2b. Device Music & Video folders via MediaStore so Library mirrors local drive + Telegram Cloud
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryDeviceAudioAndVideoItems(context).forEach { ms ->
                val nameKey = ms.name.lowercase()
                if (seenKeys.any { it.endsWith("/$nameKey") }) return@forEach
                val dedupeKey = "device/${ms.subfolder.orEmpty().lowercase()}/$nameKey"
                if (!seenKeys.add(dedupeKey)) return@forEach
                val id = "device_${ms.name}"
                val cloud = cloudByName[nameKey]
                if (cloud != null) matchedCloudIds += cloud.id
                val dispPath = if (!ms.subfolder.isNullOrBlank()) {
                    "${ms.subfolder}/${ms.name}"
                } else {
                    ms.name
                }
                result += LibraryEntry.MediaFile(
                    id = id,
                    name = ms.name,
                    lastModified = ms.lastModified,
                    extension = ms.name.substringAfterLast('.', "mp3").lowercase(),
                    sizeBytes = ms.sizeBytes,
                    mimeType = ms.mimeType,
                    file = null,
                    contentUri = ms.uri,
                    durationSeconds = cloud?.durationSeconds,
                    tags = tagsMap[id].orEmpty().ifEmpty { cloud?.tags.orEmpty() },
                    folderId = folderMap[id] ?: cloud?.folderId,
                    telegramRecord = cloud,
                    albumName = albumMap[id] ?: ms.subfolder?.substringAfterLast('/'),
                    displayPath = dispPath,
                    isCloudOnly = false,
                    isCachedLocally = true
                )
            }
        }

        // 3. Telegram Saved Messages / Cloud-only entries
        cloudRecords
            .filterNot { it.id in matchedCloudIds }
            .forEach { cloud ->
                val cached = cloud.cachedLocalPath?.let { File(it) }?.takeIf { it.exists() }
                result += LibraryEntry.MediaFile(
                    id = cloud.id,
                    name = cloud.fileName,
                    lastModified = cloud.uploadedAt,
                    extension = cloud.extension.lowercase(),
                    sizeBytes = cloud.sizeBytes,
                    mimeType = cloud.mimeType,
                    file = cached,
                    contentUri = cached?.let { contentUriFor(context, it) },
                    durationSeconds = cloud.durationSeconds,
                    tags = tagsMap[cloud.id].orEmpty().ifEmpty { cloud.tags },
                    folderId = folderMap[cloud.id] ?: cloud.folderId,
                    telegramRecord = cloud,
                    albumName = albumMap[cloud.id],
                    displayPath = cached?.let { "Downloads/$PUBLIC_FOLDER_NAME/${cloud.fileName}" } ?: "TeleTube Cloud",
                    sourceChannelTitle = "TeleTube Cloud",
                    isCloudOnly = cached == null,
                    isCachedLocally = cached != null
                )
            }

        return result.sortedByDescending { it.lastModified }
    }

    private data class MediaStoreRow(
        val uri: Uri,
        val name: String,
        val mimeType: String,
        val sizeBytes: Long,
        val lastModified: Long,
        val subfolder: String?
    )

    private fun queryExistingTeleTubeNames(context: Context, subfolderName: String? = null): Set<String> {
        val names = mutableSetOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreItems(context)
                .filter { (it.subfolder ?: "").equals(subfolderName ?: "", ignoreCase = true) }
                .forEach { names += it.name.lowercase() }
        } else {
            val base = runCatching { getPublicDownloadDir() }.getOrNull()
            val dir = if (!subfolderName.isNullOrBlank() && base != null) File(base, subfolderName) else base
            dir?.listFiles()?.forEach { names += it.name.lowercase() }
        }
        return names
    }

    private fun queryMediaStoreItems(context: Context): List<MediaStoreRow> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val rows = mutableListOf<MediaStoreRow>()
        val projection = arrayOf(
            MediaStore.Downloads._ID,
            MediaStore.Downloads.DISPLAY_NAME,
            MediaStore.Downloads.MIME_TYPE,
            MediaStore.Downloads.SIZE,
            MediaStore.Downloads.DATE_MODIFIED,
            MediaStore.Downloads.RELATIVE_PATH
        )
        val selection = "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("%$PUBLIC_FOLDER_NAME%")
        runCatching {
            context.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Downloads.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.SIZE)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED)
                val relCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.RELATIVE_PATH)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol) ?: continue
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext !in SUPPORTED_EXTENSIONS) continue
                    val id = cursor.getLong(idCol)
                    val relPath = cursor.getString(relCol).orEmpty()
                    val marker = "$PUBLIC_FOLDER_NAME/"
                    val sub = relPath.substringAfter(marker, "")
                        .trim('/')
                        .takeIf { it.isNotBlank() }
                    val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                    rows += MediaStoreRow(
                        uri = uri,
                        name = name,
                        mimeType = cursor.getString(mimeCol) ?: mimeTypeFor(ext),
                        sizeBytes = cursor.getLong(sizeCol),
                        lastModified = cursor.getLong(modCol) * 1000L,
                        subfolder = sub
                    )
                }
            }
        }
        return rows
    }

    private fun queryDeviceAudioAndVideoItems(context: Context): List<MediaStoreRow> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val rows = mutableListOf<MediaStoreRow>()
        val queries = listOf(
            Triple(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Audio.Media.RELATIVE_PATH,
                "Music"
            ),
            Triple(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Video.Media.RELATIVE_PATH,
                "Movies"
            )
        )
        queries.forEach { (contentUri, relColName, fallbackDir) ->
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
                relColName
            )
            runCatching {
                context.contentResolver.query(
                    contentUri,
                    projection,
                    null,
                    null,
                    "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                    val modCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
                    val relCol = cursor.getColumnIndexOrThrow(relColName)
                    var count = 0
                    while (cursor.moveToNext() && count < 250) {
                        val name = cursor.getString(nameCol) ?: continue
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (ext !in SUPPORTED_EXTENSIONS) continue
                        val id = cursor.getLong(idCol)
                        val rel = cursor.getString(relCol).orEmpty().trim('/')
                        val uri = ContentUris.withAppendedId(contentUri, id)
                        rows += MediaStoreRow(
                            uri = uri,
                            name = name,
                            mimeType = cursor.getString(mimeCol) ?: mimeTypeFor(ext),
                            sizeBytes = cursor.getLong(sizeCol),
                            lastModified = cursor.getLong(modCol) * 1000L,
                            subfolder = rel.ifBlank { fallbackDir }
                        )
                        count++
                    }
                }
            }
        }
        return rows
    }

    /**
     * Renames a local MediaStore / legacy File item and migrates folder, tag, album,
     * playlist, and Telegram index references atomically.
     */
    fun renameItem(
        context: Context,
        item: LibraryEntry.MediaFile,
        rawNewBaseName: String
    ): Result<LibraryEntry.MediaFile> = runCatching {
        val cleanedBase = rawNewBaseName
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
            .take(110)
        require(cleanedBase.isNotBlank()) { "Enter a valid file name." }

        val ext = item.extension.ifBlank { item.name.substringAfterLast('.', "mp3") }
        val newFileName = if (cleanedBase.endsWith(".$ext", ignoreCase = true)) {
            cleanedBase
        } else {
            "$cleanedBase.$ext"
        }
        if (newFileName.equals(item.name, ignoreCase = false)) {
            return@runCatching item
        }

        val prefs = TeleTubePreferences(context)
        var newFile: File? = item.file
        var newUri: Uri? = item.contentUri
        val oldDirPath = item.displayPath?.substringBeforeLast('/', "")
        val newDisplayPath = if (!oldDirPath.isNullOrBlank()) "$oldDirPath/$newFileName" else "Downloads/$PUBLIC_FOLDER_NAME/$newFileName"

        if (item.file != null && item.file.exists()) {
            val targetFile = File(item.file.parentFile, newFileName)
            check(!targetFile.exists()) { "A file named \"$newFileName\" already exists." }
            check(item.file.renameTo(targetFile)) { "Unable to rename local file." }
            newFile = targetFile
            newUri = contentUriFor(context, targetFile)
        } else if (item.contentUri != null && item.contentUri.scheme == "content") {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, newFileName)
            }
            val updated = context.contentResolver.update(item.contentUri, values, null, null)
            check(updated > 0) { "Android storage declined renaming this file." }
        }

        val newId = if (item.id.startsWith("local_")) "local_$newFileName" else item.id
        prefs.renameItemMeta(item.id, newId, item.name, newFileName)

        item.copy(
            id = newId,
            name = newFileName,
            file = newFile,
            contentUri = newUri,
            displayPath = newDisplayPath,
            telegramRecord = item.telegramRecord?.copy(fileName = newFileName)
        )
    }

    fun deleteLocalOnly(context: Context, item: LibraryEntry.MediaFile): Boolean {
        if (item.file != null && item.file.exists()) {
            return item.file.delete()
        }
        if (item.contentUri != null && item.contentUri.scheme == "content") {
            return runCatching { context.contentResolver.delete(item.contentUri, null, null) > 0 }.getOrDefault(false)
        }
        return false
    }

    fun deleteCloudIndexOnly(context: Context, item: LibraryEntry.MediaFile) {
        val prefs = TeleTubePreferences(context)
        item.telegramRecord?.let { prefs.removeTelegramIndexRecord(it.id) }
    }

    fun deleteItem(context: Context, item: LibraryEntry.MediaFile): Boolean {
        val localDeleted = deleteLocalOnly(context, item)
        deleteCloudIndexOnly(context, item)
        TeleTubePreferences(context).deleteItemMeta(item.id)
        return localDeleted
    }

    fun deleteLocalCopy(context: Context, uriString: String?, filePath: String?): Boolean {
        var realDeleted = false
        val isStagingTemp = filePath?.contains("UploadStaging") == true

        if (!uriString.isNullOrBlank()) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            if (uri != null) {
                val uriDeleted = runCatching {
                    when (uri.scheme) {
                        "content" -> {
                            val rows = context.contentResolver.delete(uri, null, null)
                            if (rows > 0) {
                                true
                            } else {
                                // Check whether the MediaStore row is already gone
                                val stillExists = runCatching {
                                    context.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { c ->
                                        c.moveToFirst()
                                    } ?: false
                                }.getOrDefault(false)
                                !stillExists && uri.authority == "media"
                            }
                        }
                        "file" -> uri.path?.let { File(it) }?.let { f -> !f.exists() || f.delete() } ?: false
                        else -> false
                    }
                }.getOrDefault(false)
                if (uriDeleted) realDeleted = true
            }
        }

        if (!filePath.isNullOrBlank()) {
            val f = File(filePath)
            if (f.exists()) {
                val removed = if (isStagingTemp) {
                    cleanupUploadStagingFile(f)
                    !f.exists()
                } else {
                    runCatching { f.delete() }.getOrDefault(false)
                }
                if (removed && !isStagingTemp) realDeleted = true
            } else if (!isStagingTemp && uriString.isNullOrBlank()) {
                // Already gone from disk
                realDeleted = true
            }
        }

        return realDeleted
    }

    fun scanDocumentTreeMedia(
        context: Context,
        treeUri: Uri,
        maxDepth: Int = 3,
        maxFiles: Int = 300
    ): ScannedTreeFolderResult {
        val resolver = context.contentResolver
        val treeDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return ScannedTreeFolderResult("Imported Folder", emptyList())

        val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
        val rawRootName = runCatching {
            resolver.query(rootUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        val rootFolderName = sanitizeFolderName(
            rawRootName?.takeIf { it.isNotBlank() }
                ?: treeDocId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Imported Folder" }
        )

        val collected = mutableListOf<ScannedTreeMedia>()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        fun walk(parentDocId: String, currentSubpath: String, depth: Int) {
            if (depth > maxDepth || collected.size >= maxFiles) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            runCatching {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    while (cursor.moveToNext() && collected.size < maxFiles) {
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                        val name = (if (nameIdx >= 0) cursor.getString(nameIdx) else null).orEmpty()
                        if (name.isBlank() || name.startsWith(".")) continue
                        val mime = (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null).orEmpty()
                        val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            val nextSub = if (currentSubpath.isBlank()) {
                                sanitizeFolderName(name)
                            } else {
                                "$currentSubpath/${sanitizeFolderName(name)}"
                            }
                            walk(docId, nextSub, depth + 1)
                        } else {
                            val ext = name.substringAfterLast('.', "").lowercase()
                            val isSupported = ext in SUPPORTED_EXTENSIONS ||
                                ext == "aac" || ext == "mov" ||
                                mime.startsWith("audio/") || mime.startsWith("video/")
                            if (!isSupported) continue
                            val itemUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val resolvedMime = mime.takeIf { it.isNotBlank() } ?: mimeTypeFor(ext)
                            collected += ScannedTreeMedia(
                                uri = itemUri,
                                name = name,
                                mimeType = resolvedMime,
                                sizeBytes = size,
                                relativeSubpath = currentSubpath
                            )
                        }
                    }
                }
            }
        }

        walk(treeDocId, "", 0)
        return ScannedTreeFolderResult(rootFolderName = rootFolderName, files = collected)
    }

    fun openFile(context: Context, uriString: String?, mimeType: String?, filePath: String? = null): Boolean {
        val rawUri = when {
            !uriString.isNullOrBlank() -> runCatching { Uri.parse(uriString) }.getOrNull()
            !filePath.isNullOrBlank() && File(filePath).exists() -> contentUriFor(context, File(filePath))
            else -> null
        } ?: return false

        val safeUri = if (rawUri.scheme == "file") {
            val f = rawUri.path?.let { File(it) }?.takeIf { it.exists() } ?: return false
            contentUriFor(context, f)
        } else {
            rawUri
        }

        val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
            ?: runCatching { context.contentResolver.getType(safeUri) }.getOrNull()
            ?: "*/*"

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(safeUri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    fun openFolder(context: Context, subfolderPath: String? = null): Boolean {
        val cleanSub = subfolderPath?.takeIf { it.isNotBlank() }?.let { sanitizeRelativeSubpath(it) }?.takeIf { it.isNotBlank() }
        val docPath = if (cleanSub != null) {
            "primary:Download/$PUBLIC_FOLDER_NAME/$cleanSub"
        } else {
            "primary:Download/$PUBLIC_FOLDER_NAME"
        }
        val initialUri = DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            docPath
        )

        // 1. Try opening the exact directory directly in Android's DocumentsUI / system file manager
        val viewDirIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(initialUri, DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(viewDirIntent) }.isSuccess) {
            return true
        }

        // 2. Fallback: system Downloads viewer (reliable on Android 11-15 OEM ROMs)
        val downloadsIntent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(downloadsIntent) }.isSuccess) {
            return true
        }

        // 3. Final fallback: SAF document browser hinted at the target folder
        val safIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(safIntent)
            true
        }.getOrDefault(false)
    }

    fun openDownloadsFolder(context: Context): Boolean = openFolder(context, null)

    fun copyStoragePath(context: Context, path: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("TeleTube file path", path))
    }

    fun shareUri(context: Context, uriString: String?, mimeType: String?, title: String, filePath: String? = null) {
        val uri = when {
            !uriString.isNullOrBlank() -> Uri.parse(uriString)
            !filePath.isNullOrBlank() && File(filePath).exists() -> contentUriFor(context, File(filePath))
            else -> return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType ?: "*/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share $title").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(chooser) }
    }

    fun shareItem(context: Context, item: LibraryEntry.MediaFile) {
        shareUri(
            context = context,
            uriString = item.contentUri?.toString(),
            mimeType = item.mimeType,
            title = item.name,
            filePath = item.file?.absolutePath
        )
    }

    fun shareItems(context: Context, items: List<LibraryEntry.MediaFile>): Int {
        val uris = ArrayList<Uri>()
        items.forEach { item ->
            val u = item.contentUri ?: item.file?.takeIf { it.exists() }?.let { contentUriFor(context, it) }
            if (u != null) uris += u
        }
        if (uris.isEmpty()) return 0
        if (uris.size == 1) {
            shareItem(context, items.first { (it.contentUri ?: it.file) != null })
            return 1
        }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share ${uris.size} files").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(chooser) }
        return uris.size
    }

    private fun contentUriFor(context: Context, file: File): Uri =
        runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse { Uri.fromFile(file) }

    fun mimeTypeFor(extension: String): String = when (extension.lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "flac" -> "audio/flac"
        "opus", "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "mp4" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        else -> "application/octet-stream"
    }

    private fun uniqueFileNameFromSet(existingLowerNames: Set<String>, original: String): String {
        if (!existingLowerNames.contains(original.lowercase())) return original
        val base = original.substringBeforeLast('.')
        val ext = original.substringAfterLast('.', "")
        var counter = 2
        while (true) {
            val candidate = if (ext.isNotBlank()) "$base ($counter).$ext" else "$base ($counter)"
            if (!existingLowerNames.contains(candidate.lowercase())) return candidate
            counter++
        }
    }
}
