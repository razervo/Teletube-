package com.teletube.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import coil.compose.AsyncImage
import com.teletube.app.ui.theme.accentColorForKey
import java.io.File

/**
 * Lightweight long-press drag-reorder state for LazyColumn items without extra Gradle deps.
 */
class DragReorderState(
    private val itemCountProvider: () -> Int,
    private val onMove: (from: Int, to: Int) -> Unit,
    private val estimatedRowHeightPx: Float = 156f
) {
    var draggingIndex by mutableIntStateOf(-1)
        private set
    var draggingOffsetY by mutableFloatStateOf(0f)
        private set

    fun startDrag(index: Int) {
        draggingIndex = index
        draggingOffsetY = 0f
    }

    fun onDragBy(deltaY: Float) {
        val current = draggingIndex
        if (current < 0) return
        draggingOffsetY += deltaY
        val maxIndex = (itemCountProvider() - 1).coerceAtLeast(0)
        val step = (draggingOffsetY / estimatedRowHeightPx).toInt()
        if (step != 0) {
            val target = (current + step).coerceIn(0, maxIndex)
            if (target != current) {
                onMove(current, target)
                draggingIndex = target
                draggingOffsetY -= (target - current) * estimatedRowHeightPx
            }
        }
    }

    fun endDrag() {
        draggingIndex = -1
        draggingOffsetY = 0f
    }
}

@Composable
fun rememberDragReorderState(
    itemCountProvider: () -> Int,
    onMove: (from: Int, to: Int) -> Unit,
    estimatedRowHeightPx: Float = 156f
): DragReorderState {
    return remember {
        DragReorderState(itemCountProvider, onMove, estimatedRowHeightPx)
    }
}

@Composable
fun Modifier.dragReorderItem(
    index: Int,
    state: DragReorderState
): Modifier {
    val haptic = LocalHapticFeedback.current
    val isDragging = state.draggingIndex == index
    return this
        .zIndex(if (isDragging) 1f else 0f)
        .graphicsLayer {
            if (isDragging) {
                translationY = state.draggingOffsetY
                scaleX = 1.02f
                scaleY = 1.02f
                shadowElevation = 14f
            } else {
                translationY = 0f
                scaleX = 1f
                scaleY = 1f
                shadowElevation = 0f
            }
        }
        .pointerInput(index, state) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.startDrag(index)
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    state.onDragBy(dragAmount.y)
                },
                onDragEnd = { state.endDrag() },
                onDragCancel = { state.endDrag() }
            )
        }
}

@Composable
fun ArtworkThumb(
    title: String,
    thumbnailUrl: String?,
    isVideo: Boolean,
    size: Dp = 48.dp,
    cornerRadius: Dp = 10.dp,
    miniThumbnailBase64: String? = null,
    modifier: Modifier = Modifier
) {
    val accent = remember(title) { accentColorForKey(title) }
    val gradient = remember(accent) {
        Brush.linearGradient(
            colors = listOf(
                accent.copy(alpha = 0.95f),
                accent.copy(alpha = 0.55f),
                Color(0xFF14141A)
            )
        )
    }
    val miniBitmap = remember(miniThumbnailBase64) {
        miniThumbnailBase64?.takeIf { it.isNotBlank() }?.let { b64 ->
            runCatching {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }
    val coilModel = remember(thumbnailUrl) {
        when {
            thumbnailUrl.isNullOrBlank() -> null
            thumbnailUrl.startsWith("http", true) || thumbnailUrl.startsWith("content://", true) || thumbnailUrl.startsWith("file://", true) -> thumbnailUrl
            thumbnailUrl.startsWith("/") -> File(thumbnailUrl)
            else -> thumbnailUrl
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(gradient),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isVideo) Icons.Outlined.Movie else Icons.Outlined.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(size * 0.44f)
        )
        if (miniBitmap != null) {
            Image(
                bitmap = miniBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (coilModel != null) {
            AsyncImage(
                model = coilModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

fun formatFileBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> "%.2f GB".format(gb)
        mb >= 1.0 -> "%.1f MB".format(mb)
        kb >= 1.0 -> "%.0f KB".format(kb)
        else -> "$bytes B"
    }
}

fun formatSpeedBps(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return ""
    val kb = bytesPerSec / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) "%.1f MB/s".format(mb) else "%.0f KB/s".format(kb)
}

fun formatEtaSec(seconds: Long): String {
    if (seconds < 0L) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return when {
        h > 0 -> "${h}h ${m}m left"
        m > 0 -> "${m}m ${s}s left"
        else -> "${s}s left"
    }
}

fun formatClockMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatDurationSec(sec: Long?): String {
    if (sec == null || sec <= 0L) return ""
    return formatClockMs(sec * 1000L)
}
