package com.teletube.app.storage

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Tracks and enforces an LRU size limit across TeleTube's temporary playback cache
 * (streamed Telegram media & cached previews) without touching saved Downloads/TeleTube files.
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

    suspend fun getCacheUsageBytes(context: Context): Long = withContext(Dispatchers.IO) {
        cacheDirs(context).sumOf { dir ->
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }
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

    suspend fun clearAll(context: Context, protectedPaths: Set<String> = emptySet()): Long =
        withContext(Dispatchers.IO) {
            cacheDirs(context).forEach { dir ->
                dir.walkTopDown()
                    .filter { it.isFile && !protectedPaths.contains(it.absolutePath) }
                    .forEach { runCatching { it.delete() } }
            }
            getCacheUsageBytes(context)
        }
}
