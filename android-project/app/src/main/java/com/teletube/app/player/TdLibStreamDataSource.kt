package com.teletube.app.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import com.teletube.app.engine.TdLibManager
import kotlinx.coroutines.runBlocking
import kotlin.math.min

/**
 * Custom Media3 DataSource that streams MP3 and Video files directly from Telegram (TDLib)
 * using partial-byte downloads and supports instant seeking without waiting for a full download.
 *
 * URI format: teletube-tg://stream/<fileId>
 */
@OptIn(UnstableApi::class)
class TdLibStreamDataSource : BaseDataSource(/* isNetwork = */ true) {

    private var currentUri: Uri? = null
    private var fileId: Int = 0
    private var readPosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        currentUri = dataSpec.uri
        fileId = dataSpec.uri.lastPathSegment?.toIntOrNull()
            ?: error("Invalid Telegram stream URI: ${dataSpec.uri}")

        transferInitializing(dataSpec)
        val totalSize = runBlocking { TdLibManager.getFileTotalSize(fileId) }
        readPosition = dataSpec.position
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else if (totalSize > 0L) {
            (totalSize - readPosition).coerceAtLeast(0L)
        } else {
            C.LENGTH_UNSET.toLong()
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            min(length, CHUNK_SIZE_BYTES)
        } else {
            min(min(length.toLong(), bytesRemaining), CHUNK_SIZE_BYTES.toLong()).toInt()
        }

        val chunk = runBlocking {
            TdLibManager.readStreamChunk(fileId, readPosition, toRead)
        }
        if (chunk.isEmpty()) return C.RESULT_END_OF_INPUT

        val copied = min(chunk.size, length)
        System.arraycopy(chunk, 0, buffer, offset, copied)
        readPosition += copied
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining = (bytesRemaining - copied).coerceAtLeast(0L)
        }
        bytesTransferred(copied)
        return copied
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    companion object {
        const val SCHEME = "teletube-tg"
        private const val CHUNK_SIZE_BYTES = 256 * 1024

        fun buildUri(fileId: Int): Uri =
            Uri.Builder()
                .scheme(SCHEME)
                .authority("stream")
                .appendPath(fileId.toString())
                .build()
    }
}

/**
 * Valid Media3 DataSource wrapper that routes teletube-tg:// streams to TDLib
 * and all other URIs (file://, content://, https://) to DefaultDataSource.
 */
@OptIn(UnstableApi::class)
class TeleTubeRoutingDataSource(
    context: android.content.Context
) : androidx.media3.datasource.DataSource {

    private val defaultSource = androidx.media3.datasource.DefaultDataSource.Factory(context.applicationContext).createDataSource()
    private val tdLibSource = TdLibStreamDataSource()
    private var activeSource: androidx.media3.datasource.DataSource? = null

    override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
        defaultSource.addTransferListener(transferListener)
        tdLibSource.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val target = if (dataSpec.uri.scheme == TdLibStreamDataSource.SCHEME) tdLibSource else defaultSource
        activeSource = target
        return target.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        activeSource?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): Uri? = activeSource?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeSource?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            activeSource?.close()
        } finally {
            activeSource = null
        }
    }
}
