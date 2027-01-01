package com.teletube.app.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.teletube.app.model.AudioEqPreset

/**
 * Safely wraps Android's hardware/software Equalizer, BassBoost & LoudnessEnhancer audio effects
 * attached to ExoPlayer's audio session ID. Only allocates native AudioEffect handles
 * once playback is ready and effects are actively enabled, preventing OEM AudioFlinger crashes.
 */
class AudioEffectsManager {

    private var lastKnownSessionId: Int = 0
    private var attachedSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private var currentEnabled: Boolean = false
    private var currentBands: List<Float> = AudioEqPreset.FLAT.bands
    private var currentBassStrength: Float = 0f
    private var currentNormalizeEnabled: Boolean = false
    private var currentTargetLoudnessMb: Int = 0

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        lastKnownSessionId = audioSessionId
        if (!currentEnabled && !currentNormalizeEnabled) {
            if (attachedSessionId != 0) releaseEffectsOnly()
            return
        }
        if (audioSessionId == attachedSessionId &&
            (equalizer != null || bassBoost != null || loudnessEnhancer != null)
        ) {
            applyAll()
            return
        }
        releaseEffectsOnly()
        attachedSessionId = audioSessionId
        if (currentEnabled) {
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
        }
        if (currentNormalizeEnabled) {
            try {
                loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                    enabled = true
                }
            } catch (_: Throwable) {
                runCatching { loudnessEnhancer?.release() }
                loudnessEnhancer = null
            }
        }
        applyAll()
    }

    fun applySettings(
        enabled: Boolean,
        bands: List<Float>,
        bassBoostAmount: Float,
        normalizeLoudnessEnabled: Boolean = currentNormalizeEnabled,
        targetLoudnessMb: Int = currentTargetLoudnessMb
    ) {
        currentEnabled = enabled
        currentBands = if (bands.size >= 5) bands.take(5) else AudioEqPreset.FLAT.bands
        currentBassStrength = bassBoostAmount.coerceIn(0f, 1f)
        currentNormalizeEnabled = normalizeLoudnessEnabled
        currentTargetLoudnessMb = targetLoudnessMb.coerceIn(-600, 1200)

        if (!currentEnabled && !currentNormalizeEnabled) {
            releaseEffectsOnly()
            return
        }

        val needsReattach = lastKnownSessionId > 0 && (
            attachedSessionId != lastKnownSessionId ||
                (currentEnabled && equalizer == null) ||
                (currentNormalizeEnabled && loudnessEnhancer == null)
            )
        if (needsReattach) {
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

        try {
            val enhancer = loudnessEnhancer
            if (enhancer != null) {
                enhancer.enabled = currentNormalizeEnabled
                if (currentNormalizeEnabled) {
                    val effectiveGainMb = if (currentTargetLoudnessMb != 0) currentTargetLoudnessMb else 350
                    enhancer.setTargetGain(effectiveGainMb.coerceIn(-600, 1200))
                }
            }
        } catch (_: Throwable) {
            runCatching { loudnessEnhancer?.release() }
            loudnessEnhancer = null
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
        try {
            loudnessEnhancer?.release()
        } catch (_: Throwable) {
        }
        equalizer = null
        bassBoost = null
        loudnessEnhancer = null
        attachedSessionId = 0
    }

    fun release() {
        releaseEffectsOnly()
        lastKnownSessionId = 0
    }
}
