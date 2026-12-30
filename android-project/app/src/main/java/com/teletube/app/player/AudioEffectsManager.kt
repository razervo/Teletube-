package com.teletube.app.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.teletube.app.model.AudioEqPreset

/**
 * Safely wraps Android's hardware/software Equalizer & BassBoost audio effects
 * attached to ExoPlayer's audio session ID. All calls are guarded so devices or
 * emulators that disallow audio effects fail silently without crashing playback.
 */
class AudioEffectsManager {

    private var attachedSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    private var currentEnabled: Boolean = false
    private var currentBands: List<Float> = AudioEqPreset.FLAT.bands
    private var currentBassStrength: Float = 0f

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        release()
        attachedSessionId = audioSessionId
        runCatching {
            equalizer = Equalizer(0, audioSessionId).apply {
                enabled = currentEnabled
            }
        }
        runCatching {
            bassBoost = BassBoost(0, audioSessionId).apply {
                enabled = currentEnabled
            }
        }
        applyAll()
    }

    fun applySettings(enabled: Boolean, bands: List<Float>, bassBoostAmount: Float) {
        currentEnabled = enabled
        currentBands = if (bands.size >= 5) bands.take(5) else AudioEqPreset.FLAT.bands
        currentBassStrength = bassBoostAmount.coerceIn(0f, 1f)
        applyAll()
    }

    private fun applyAll() {
        runCatching {
            val eq = equalizer ?: return@runCatching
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
        runCatching {
            val boost = bassBoost ?: return@runCatching
            boost.enabled = currentEnabled && currentBassStrength > 0.02f
            if (boost.strengthSupported) {
                boost.setStrength((currentBassStrength * 1000f).toInt().coerceIn(0, 1000).toShort())
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        attachedSessionId = 0
    }
}
