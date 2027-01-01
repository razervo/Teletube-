package com.teletube.app.storage

import com.teletube.app.model.SplitFileManifest
import com.teletube.app.model.SplitPartInfo
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Splits oversized files safely below Telegram's 2 GB standard upload limit (1,900 MiB chunks)
 * with SHA-256 checksums and resumable manifest metadata for reliable reassembly.
 */
object FileSplitter {

    const val DEFAULT_CHUNK_SIZE_BYTES: Long = 1_900L * 1024L * 1024L // 1.9 GiB safe threshold
    private const val IO_BUFFER_SIZE = 256 * 1024

    fun needsSplitting(file: File, chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES): Boolean =
        file.exists() && file.length() > chunkSizeBytes

    fun splitFile(
        source: File,
        outputDir: File,
        chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
        encrypted: Boolean = false,
        onProgress: ((partIndex: Int, partCount: Int, bytesWritten: Long) -> Unit)? = null
    ): Pair<SplitFileManifest, List<File>> {
        require(source.exists() && source.isFile) { "Source file does not exist." }
        outputDir.mkdirs()

        val totalBytes = source.length()
        val partCount = ((totalBytes + chunkSizeBytes - 1L) / chunkSizeBytes).toInt().coerceAtLeast(1)
        val buffer = ByteArray(IO_BUFFER_SIZE)
        val partFiles = mutableListOf<File>()
        val partInfos = mutableListOf<SplitPartInfo>()
        var totalWritten = 0L

        BufferedInputStream(FileInputStream(source), IO_BUFFER_SIZE).use { input ->
            for (partIdx in 1..partCount) {
                val partFile = File(outputDir, "${source.name}.part${partIdx.toString().padStart(3, '0')}")
                val digest = MessageDigest.getInstance("SHA-256")
                var partBytes = 0L
                BufferedOutputStream(FileOutputStream(partFile), IO_BUFFER_SIZE).use { out ->
                    while (partBytes < chunkSizeBytes) {
                        val toRead = minOf(buffer.size.toLong(), chunkSizeBytes - partBytes).toInt()
                        val read = input.read(buffer, 0, toRead)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        partBytes += read
                        totalWritten += read
                        onProgress?.invoke(partIdx, partCount, totalWritten)
                    }
                }
                val sha = digest.digest().joinToString("") { "%02x".format(it) }
                partFiles += partFile
                partInfos += SplitPartInfo(
                    partIndex = partIdx,
                    partCount = partCount,
                    sizeBytes = partBytes,
                    sha256 = sha
                )
            }
        }

        val manifest = SplitFileManifest(
            originalFileName = source.name,
            totalSizeBytes = totalBytes,
            chunkSizeBytes = chunkSizeBytes,
            parts = partInfos,
            encrypted = encrypted
        )
        return manifest to partFiles
    }

    fun reassembleParts(
        parts: List<File>,
        outputFile: File,
        expectedChecksums: List<String> = emptyList(),
        onProgress: ((bytesRestored: Long) -> Unit)? = null
    ): Result<File> = runCatching {
        require(parts.isNotEmpty()) { "No chunk files provided for reassembly." }
        outputFile.parentFile?.mkdirs()
        val buffer = ByteArray(IO_BUFFER_SIZE)
        var written = 0L

        BufferedOutputStream(FileOutputStream(outputFile), IO_BUFFER_SIZE).use { out ->
            parts.forEachIndexed { idx, part ->
                require(part.exists()) { "Missing split part ${idx + 1}." }
                val digest = MessageDigest.getInstance("SHA-256")
                BufferedInputStream(FileInputStream(part), IO_BUFFER_SIZE).use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        written += read
                        onProgress?.invoke(written)
                    }
                }
                val expected = expectedChecksums.getOrNull(idx)?.takeIf { it.isNotBlank() }
                if (expected != null) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    require(actual.equals(expected, ignoreCase = true)) {
                        "Integrity check failed for part ${idx + 1}."
                    }
                }
            }
        }
        outputFile
    }
}
