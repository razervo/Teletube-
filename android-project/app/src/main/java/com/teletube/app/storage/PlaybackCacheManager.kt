package com.teletube.app.storage

import android.content.Context
import android.os.StatFs
import com.teletube.app.model.StorageBreakdown
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Tracks categorized storage usage, enforces LRU size limits across temporary playback cache,
 * and supports safe one-tap cleanup without touching permanent Downloads/TeleTube files.
 */
object PlaybackCacheManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val SIZE_LIMIT_OPTIONS_MB = listOf(100, 250, 500, 1024, 2048)

    private fun cacheDirs(context: Context): List<File> {
        val cache = context.cacheDir
        val accountTdlibDirs = File(cache, "tdlib_accounts")
            .listFiles()
            ?.map { File(it, "files") }
            ?.filter { it.exists() }
            .orEmpty()
        return buildList {
            add(File(cache, "tdlib_files"))
            add(File(cache, "TelegramCache"))
            add(File(cache, "PlaybackCache"))
            addAll(accountTdlibDirs)
        }.filter { it.exists() }
    }

    private fun artworkCacheDirs(context: Context): List<File> {
        val cache = context.cacheDir
        return listOf(
            File(cache, "image_cache"),
            File(cache, "artwork_cache")
        ).filter { it.exists() }
    }

    private fun stagingDirs(context: Context): List<File> {
        val cache = context.cacheDir
        return listOf(
            File(cache, "staging"),
            File(cache, "split_staging"),
            File(cache, "decrypt_staging"),
            File(cache, "upload_staging")
        ).filter { it.exists() }
    }

    private fun dirSize(dirs: List<File>): Long =
        dirs.sumOf { dir -> dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }

    suspend fun getCacheUsageBytes(context: Context): Long = withContext(Dispatchers.IO) {
        dirSize(cacheDirs(context))
    }

    suspend fun getStorageBreakdown(
        context: Context,
        localDownloadsBytes: Long,
        cloudTotalBytes: Long,
        encryptedCloudBytes: Long,
        cacheLimitMb: Int
    ): StorageBreakdown = withContext(Dispatchers.IO) {
        val lyricsFile = File(context.filesDir, "lyrics_cache.json")
        val lyricsBytes = if (lyricsFile.exists()) lyricsFile.length() else 0L
        val artBytes = dirSize(artworkCacheDirs(context))
        val freeBytes = runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBlocksLong * stat.blockSizeLong
        }.getOrDefault(0L)

        StorageBreakdown(
            localDownloadsBytes = localDownloadsBytes,
            streamCacheBytes = dirSize(cacheDirs(context)),
            artworkLyricsCacheBytes = artBytes + lyricsBytes,
            stagingTempBytes = dirSize(stagingDirs(context)),
            cloudTotalBytes = cloudTotalBytes,
            encryptedCloudBytes = encryptedCloudBytes,
            deviceFreeBytes = freeBytes,
            cacheLimitMb = cacheLimitMb
        )
    }

    fun enforceLimitAsync(context: Context, limitMb: Int, protectedPaths: Set<String> = emptySet()) {
        val appCtx = context.applicationContext
        scope.launch {
            enforceLimit(appCtx, limitMb, protectedPaths)
        }
    }

    suspend fun enforceLimit(
        context: Context,
        limitMb: Int,
        protectedPaths: Set<String> = emptySet()
    ): Long = withContext(Dispatchers.IO) {
        val limitBytes = limitMb.coerceAtLeast(50).toLong() * 1024L * 1024L
        val files = cacheDirs(context)
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile }.toList() }
            .sortedBy { it.lastModified() }

        var total = files.sumOf { it.length() }
        if (total <= limitBytes) return@withContext total

        for (file in files) {
            if (total <= limitBytes) break
            if (protectedPaths.contains(file.absolutePath)) continue
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                total = (total - len).coerceAtLeast(0L)
            }
        }
        total
    }

    suspend fun clearArtAndLyricsCache(context: Context): Long = withContext(Dispatchers.IO) {
        artworkCacheDirs(context).forEach { dir ->
            dir.walkTopDown().filter { it.isFile }.forEach { runCatching { it.delete() } }
        }
        val lyricsFile = File(context.filesDir, "lyrics_cache.json")
        if (lyricsFile.exists()) runCatching { lyricsFile.delete() }
        0L
    }

    suspend fun clearStagingCache(context: Context): Long = withContext(Dispatchers.IO) {
        stagingDirs(context).forEach { dir ->
            runCatching { dir.deleteRecursively() }
        }
        0L
    }

    suspend fun clearAll(context: Context, protectedPaths: Set<String> = emptySet()): Long =
        withContext(Dispatchers.IO) {
            cacheDirs(context).forEach { dir ->
                dir.walkTopDown()
                    .filter { it.isFile && !protectedPaths.contains(it.absolutePath) }
                    .forEach { runCatching { it.delete() } }
            }
            clearArtAndLyricsCache(context)
            clearStagingCache(context)
            getCacheUsageBytes(context)
        }
}
