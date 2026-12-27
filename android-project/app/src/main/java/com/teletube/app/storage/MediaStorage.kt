package com.teletube.app.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.teletube.app.data.TeleTubePreferences
import com.teletube.app.model.LibraryEntry
import java.io.File

/**
 * Manages Downloads/TeleTube local storage and merges local files with Telegram Saved Messages
 * records. Folder nesting, custom playlists, and manual drag ordering are stored decoupled
 * in TeleTubePreferences so local and cloud-only files organize identically.
 */
object MediaStorage {

    private const val PUBLIC_FOLDER_NAME = "TeleTube"
    private val SUPPORTED_EXTENSIONS = setOf("mp3", "m4a", "mp4")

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

    fun exportStagingFiles(context: Context, stagingDir: File): List<File> {
        val mediaFiles = stagingDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in SUPPORTED_EXTENSIONS }
            .toList()

        val exported = mutableListOf<File>()
        val targetDir = getPublicDownloadDir()

        mediaFiles.forEach { source ->
            val targetName = uniqueFileName(targetDir, source.name)
            val mime = mimeTypeFor(source.extension)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, targetName)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$PUBLIC_FOLDER_NAME")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        source.inputStream().use { inp -> inp.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
            }
            val dest = File(targetDir, targetName)
            if (!dest.exists()) {
                source.copyTo(dest, overwrite = true)
            }
            exported += dest
        }

        return exported
    }

    fun loadAllMediaItems(context: Context): List<LibraryEntry.MediaFile> {
        val prefs = TeleTubePreferences(context)
        val cloudRecords = prefs.getTelegramIndex()
        val folderMap = prefs.getItemFolderMap()
        val tagsMap = prefs.getItemTagsMap()

        val localFiles = getPublicDownloadDir().listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in SUPPORTED_EXTENSIONS }
            .orEmpty()

        val cloudByName = cloudRecords.associateBy { it.fileName.lowercase() }
        val matchedCloudIds = mutableSetOf<String>()

        val result = mutableListOf<LibraryEntry.MediaFile>()

        localFiles.forEach { file ->
            val id = "local_${file.name}"
            val cloud = cloudByName[file.name.lowercase()]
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
                isCloudOnly = false,
                isCachedLocally = true
            )
        }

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
                    isCloudOnly = cached == null,
                    isCachedLocally = cached != null
                )
            }

        return result.sortedByDescending { it.lastModified }
    }

    fun renameLocalFile(item: LibraryEntry.MediaFile, newTitle: String): Boolean {
        val file = item.file ?: return false
        val safe = newTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        if (safe.isBlank()) return false
        val target = File(file.parentFile, "$safe.${item.extension}")
        return file.renameTo(target)
    }

    fun deleteItem(context: Context, item: LibraryEntry.MediaFile): Boolean {
        val prefs = TeleTubePreferences(context)
        val localDeleted = item.file?.takeIf { it.exists() }?.delete() ?: true
        item.telegramRecord?.let { prefs.removeTelegramIndexRecord(it.id) }
        return localDeleted
    }

    fun shareItem(context: Context, item: LibraryEntry.MediaFile) {
        val file = item.file?.takeIf { it.exists() } ?: return
        val uri = contentUriFor(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${item.name}"))
    }

    private fun contentUriFor(context: Context, file: File): Uri =
        runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse { Uri.fromFile(file) }

    private fun mimeTypeFor(extension: String): String = when (extension.lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "mp4" -> "video/mp4"
        else -> "application/octet-stream"
    }

    private fun uniqueFileName(dir: File, original: String): String {
        if (!File(dir, original).exists()) return original
        val base = original.substringBeforeLast('.')
        val ext = original.substringAfterLast('.', "")
        var counter = 2
        while (true) {
            val candidate = if (ext.isNotBlank()) "$base ($counter).$ext" else "$base ($counter)"
            if (!File(dir, candidate).exists()) return candidate
            counter++
        }
    }
}
