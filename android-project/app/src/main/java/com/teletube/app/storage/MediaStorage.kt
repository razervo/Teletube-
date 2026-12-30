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
    private val SUPPORTED_EXTENSIONS = setOf("mp3", "m4a", "mp4")

    data class ExportedMedia(
        val fileName: String,
        val displayPath: String,
        val mimeType: String,
        val sizeBytes: Long,
        val contentUri: Uri,
        val localFile: File?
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

    fun exportStagingFiles(context: Context, stagingDir: File): List<ExportedMedia> {
        val mediaFiles = stagingDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in SUPPORTED_EXTENSIONS }
            .toList()

        val exported = mutableListOf<ExportedMedia>()
        val resolver = context.contentResolver
        val existingNames = queryExistingTeleTubeNames(context).toMutableSet()

        mediaFiles.forEach { source ->
            val targetName = uniqueFileNameFromSet(existingNames, source.name)
            existingNames += targetName.lowercase()
            val mime = mimeTypeFor(source.extension)
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$PUBLIC_FOLDER_NAME"
            val displayPath = "Downloads/$PUBLIC_FOLDER_NAME/$targetName"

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
                            source.inputStream().use { inp -> inp.copyTo(out) }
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
                        val appFallbackDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), PUBLIC_FOLDER_NAME).apply { mkdirs() }
                        val dest = File(appFallbackDir, targetName)
                        source.copyTo(dest, overwrite = true)
                        exported += ExportedMedia(
                            fileName = targetName,
                            displayPath = "Android/data/${context.packageName}/files/Download/$PUBLIC_FOLDER_NAME/$targetName",
                            mimeType = mime,
                            sizeBytes = dest.length(),
                            contentUri = contentUriFor(context, dest),
                            localFile = dest
                        )
                    }
                }
            } else {
                val targetDir = getPublicDownloadDir()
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
     * Copies a MediaStore content:// URI to a temporary cache File when needed for TDLib upload.
     */
    fun materializeToTempFile(context: Context, exported: ExportedMedia): File? {
        exported.localFile?.takeIf { it.exists() }?.let { return it }
        return runCatching {
            val cacheDir = File(context.cacheDir, "UploadStaging").apply { mkdirs() }
            val temp = File(cacheDir, exported.fileName)
            context.contentResolver.openInputStream(exported.contentUri)?.use { inp ->
                temp.outputStream().use { out -> inp.copyTo(out) }
            } ?: return null
            temp
        }.getOrNull()
    }

    fun loadAllMediaItems(context: Context): List<LibraryEntry.MediaFile> {
        val prefs = TeleTubePreferences(context)
        val cloudRecords = prefs.getTelegramIndex()
        val folderMap = prefs.getItemFolderMap()
        val tagsMap = prefs.getItemTagsMap()

        val cloudByName = cloudRecords.associateBy { it.fileName.lowercase() }
        val matchedCloudIds = mutableSetOf<String>()
        val seenNames = mutableSetOf<String>()
        val result = mutableListOf<LibraryEntry.MediaFile>()

        // 1. Android 10-15 Scoped Storage MediaStore.Downloads entries
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreItems(context).forEach { ms ->
                val lower = ms.name.lowercase()
                if (!seenNames.add(lower)) return@forEach
                val id = "local_${ms.name}"
                val cloud = cloudByName[lower]
                if (cloud != null) matchedCloudIds += cloud.id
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
                    displayPath = "Downloads/$PUBLIC_FOLDER_NAME/${ms.name}",
                    isCloudOnly = false,
                    isCachedLocally = true
                )
            }
        }

        // 2. Legacy / direct Downloads/TeleTube files + app fallback files
        val candidateDirs = listOfNotNull(
            runCatching { getPublicDownloadDir() }.getOrNull(),
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { File(it, PUBLIC_FOLDER_NAME) }
        )
        candidateDirs.forEach { dir ->
            dir.listFiles()
                ?.filter { it.isFile && it.extension.lowercase() in SUPPORTED_EXTENSIONS }
                ?.forEach { file ->
                    val lower = file.name.lowercase()
                    if (!seenNames.add(lower)) return@forEach
                    val id = "local_${file.name}"
                    val cloud = cloudByName[lower]
                    if (cloud != null) matchedCloudIds += cloud.id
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
                        displayPath = "Downloads/$PUBLIC_FOLDER_NAME/${file.name}",
                        isCloudOnly = false,
                        isCachedLocally = true
                    )
                }
        }

        // 3. Telegram Saved Messages cloud-only entries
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
                    displayPath = cached?.let { "Downloads/$PUBLIC_FOLDER_NAME/${cloud.fileName}" } ?: "Telegram Saved Messages",
                    sourceChannelTitle = "Saved Messages",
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
        val lastModified: Long
    )

    private fun queryExistingTeleTubeNames(context: Context): Set<String> {
        val names = mutableSetOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreItems(context).forEach { names += it.name.lowercase() }
        } else {
            runCatching { getPublicDownloadDir() }.getOrNull()
                ?.listFiles()
                ?.forEach { names += it.name.lowercase() }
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
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol) ?: continue
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext !in SUPPORTED_EXTENSIONS) continue
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                    rows += MediaStoreRow(
                        uri = uri,
                        name = name,
                        mimeType = cursor.getString(mimeCol) ?: mimeTypeFor(ext),
                        sizeBytes = cursor.getLong(sizeCol),
                        lastModified = cursor.getLong(modCol) * 1000L
                    )
                }
            }
        }
        return rows
    }

    fun deleteItem(context: Context, item: LibraryEntry.MediaFile): Boolean {
        val prefs = TeleTubePreferences(context)
        var deleted = true
        if (item.file != null && item.file.exists()) {
            deleted = item.file.delete()
        } else if (item.contentUri != null && item.contentUri.scheme == "content") {
            deleted = runCatching { context.contentResolver.delete(item.contentUri, null, null) > 0 }.getOrDefault(false)
        }
        item.telegramRecord?.let { prefs.removeTelegramIndexRecord(it.id) }
        return deleted
    }

    fun deleteLocalCopy(context: Context, uriString: String?, filePath: String?): Boolean {
        if (!filePath.isNullOrBlank()) {
            val f = File(filePath)
            if (f.exists()) return f.delete()
        }
        if (!uriString.isNullOrBlank()) {
            return runCatching {
                val uri = Uri.parse(uriString)
                context.contentResolver.delete(uri, null, null) > 0
            }.getOrDefault(false)
        }
        return false
    }

    fun openFile(context: Context, uriString: String?, mimeType: String?, filePath: String? = null): Boolean {
        val uri = when {
            !uriString.isNullOrBlank() -> Uri.parse(uriString)
            !filePath.isNullOrBlank() && File(filePath).exists() -> contentUriFor(context, File(filePath))
            else -> return false
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }

    fun openDownloadsFolder(context: Context): Boolean {
        // 1. Primary: system Downloads viewer (most reliable on Android 11-15)
        val downloadsIntent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(downloadsIntent) }.isSuccess) {
            return true
        }
        // 2. Fallback: SAF picker hinted to primary:Download
        val initialUri = DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:Download"
        )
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

    private fun contentUriFor(context: Context, file: File): Uri =
        runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse { Uri.fromFile(file) }

    fun mimeTypeFor(extension: String): String = when (extension.lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "mp4" -> "video/mp4"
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
