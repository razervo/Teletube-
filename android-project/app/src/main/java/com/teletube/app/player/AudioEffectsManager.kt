package com.teletube.app.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.teletube.app.model.AudioEqPreset

/**
 * Safely wraps Android's hardware/software Equalizer & BassBoost audio effects
 * attached to ExoPlayer's audio session ID. Only allocates native AudioEffect handles
 * once playback is ready and effects are actively enabled, preventing OEM AudioFlinger crashes.
 */
class AudioEffectsManager {

    private var lastKnownSessionId: Int = 0
    private var attachedSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    private var currentEnabled: Boolean = false
    private var currentBands: List<Float> = AudioEqPreset.FLAT.bands
    private var currentBassStrength: Float = 0f

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        lastKnownSessionId = audioSessionId
        if (!currentEnabled) {
            // Do not instantiate hardware/AudioFlinger effects when EQ/Bass is off
            if (attachedSessionId != 0) releaseEffectsOnly()
            return
        }
        if (audioSessionId == attachedSessionId && (equalizer != null || bassBoost != null)) {
            applyAll()
            return
        }
        releaseEffectsOnly()
        attachedSessionId = audioSessionId
        try {
            equalizer = Equalizer(0, audioSessionId).apply {
                enabled = true
            }
        } catch (_: Throwable) {
            runCatching { equalizer?.release() }
            equalizer = null
        }
        try {
            bassBoost = BassBoost(0, audioSessionId).apply {
                enabled = currentBassStrength > 0.02f
            }
        } catch (_: Throwable) {
            runCatching { bassBoost?.release() }
            bassBoost = null
        }
        applyAll()
    }

    fun applySettings(enabled: Boolean, bands: List<Float>, bassBoostAmount: Float) {
        currentEnabled = enabled
        currentBands = if (bands.size >= 5) bands.take(5) else AudioEqPreset.FLAT.bands
        currentBassStrength = bassBoostAmount.coerceIn(0f, 1f)

        if (!currentEnabled) {
            releaseEffectsOnly()
            return
        }

        if (lastKnownSessionId > 0 && (equalizer == null || attachedSessionId != lastKnownSessionId)) {
            attachToSession(lastKnownSessionId)
        } else {
            applyAll()
        }
    }

    private fun applyAll() {
        try {
            val eq = equalizer
            if (eq != null) {
                eq.enabled = currentEnabled
                val range = eq.bandLevelRange
                val minMb = range.getOrNull(0)?.toInt() ?: -1500
                val maxMb = range.getOrNull(1)?.toInt() ?: 1500
                val hwBands = eq.numberOfBands.toInt().coerceAtLeast(0)
                for (i in 0 until hwBands) {
                    val srcIdx = ((i.toFloat() / hwBands.coerceAtLeast(1)) * currentBands.size)
                        .toInt()
                        .coerceIn(0, currentBands.lastIndex)
                    val normalized = currentBands[srcIdx].coerceIn(-1f, 1f)
                    val targetMb = (if (normalized >= 0f) normalized * maxMb else -normalized * minMb)
                        .toInt()
                        .coerceIn(minMb, maxMb)
                        .toShort()
                    eq.setBandLevel(i.toShort(), targetMb)
                }
            }
        } catch (_: Throwable) {
            runCatching { equalizer?.release() }
            equalizer = null
        }

        try {
            val boost = bassBoost
            if (boost != null) {
                boost.enabled = currentEnabled && currentBassStrength > 0.02f
                if (boost.strengthSupported) {
                    boost.setStrength((currentBassStrength * 1000f).toInt().coerceIn(0, 1000).toShort())
                }
            }
        } catch (_: Throwable) {
            runCatching { bassBoost?.release() }
            bassBoost = null
        }
    }

    private fun releaseEffectsOnly() {
        try {
            equalizer?.release()
        } catch (_: Throwable) {
        }
        try {
            bassBoost?.release()
        } catch (_: Throwable) {
        }
        equalizer = null
        bassBoost = null
        attachedSessionId = 0
    }

    fun release() {
        releaseEffectsOnly()
        lastKnownSessionId = 0
    }
}
