package com.example.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/**
 * Zero-permission real-time tone synthesizer for the Metal / EMF Detector using [AudioTrack]
 * on the media volume stream (`USAGE_MEDIA`).
 *
 * - Plays whenever media volume is non-zero (even if ringer is Silent or Vibrate).
 * - Suppresses sound when rotating too fast to avoid false alerts.
 */
class MetalToneSynthesizer(context: Context) {
    private val audioManager: AudioManager? = runCatching {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }.getOrNull()

    private var pulseTrack: AudioTrack? = null
    private var continuousTrack: AudioTrack? = null
    private var continuousPhase: Double = 0.0
    private var isReleased: Boolean = false

    fun canPlayAudio(): Boolean {
        if (isReleased) return false
        val am = audioManager ?: return true
        val mediaVolume = runCatching { am.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
        return mediaVolume > 0
    }

    fun playBeepPulse(pitchHz: Float, durationMillis: Int, isRotatingTooFast: Boolean = false) {
        if (isRotatingTooFast || !canPlayAudio() || pitchHz <= 0f || durationMillis <= 0) {
            stopContinuous()
            return
        }
        stopContinuous()
        runCatching {
            val sampleCount = ((SAMPLE_RATE_HZ * durationMillis) / 1000).coerceAtLeast(160)
            val pcm = ShortArray(sampleCount)
            val fadeSamples = (sampleCount / 6).coerceAtLeast(24)
            val twoPiFreq = 2.0 * PI * pitchHz.toDouble() / SAMPLE_RATE_HZ.toDouble()

            for (i in 0 until sampleCount) {
                val envelope = when {
                    i < fadeSamples -> i.toDouble() / fadeSamples.toDouble()
                    i >= sampleCount - fadeSamples -> (sampleCount - 1 - i).toDouble() / fadeSamples.toDouble()
                    else -> 1.0
                }
                val sample = sin(twoPiFreq * i) * envelope * AMPLITUDE
                pcm[i] = (sample * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }

            val track = ensurePulseTrack(pcm.size * 2) ?: return
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                track.play()
            }
            track.write(pcm, 0, pcm.size)
        }
    }

    fun writeContinuousChunk(pitchHz: Float, isRotatingTooFast: Boolean = false) {
        if (isRotatingTooFast || !canPlayAudio() || pitchHz <= 0f) {
            stopContinuous()
            return
        }
        runCatching {
            val track = ensureContinuousTrack() ?: return
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                track.play()
            }

            val chunkSamples = CONTINUOUS_CHUNK_SAMPLES
            val pcm = ShortArray(chunkSamples)
            val phaseStep = 2.0 * PI * pitchHz.toDouble() / SAMPLE_RATE_HZ.toDouble()
            var phase = continuousPhase

            for (i in 0 until chunkSamples) {
                pcm[i] = (sin(phase) * AMPLITUDE * Short.MAX_VALUE)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                phase += phaseStep
                if (phase >= 2.0 * PI) {
                    phase -= 2.0 * PI
                }
            }
            continuousPhase = phase
            track.write(pcm, 0, pcm.size)
        }
    }

    fun stopContinuous() {
        runCatching {
            continuousTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                }
            }
        }
        continuousPhase = 0.0
    }

    fun stopAll() {
        stopContinuous()
        runCatching {
            pulseTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                }
            }
        }
    }

    fun release() {
        isReleased = true
        stopAll()
        runCatching { pulseTrack?.release() }
        runCatching { continuousTrack?.release() }
        pulseTrack = null
        continuousTrack = null
    }

    private fun ensurePulseTrack(requiredBytes: Int): AudioTrack? {
        if (isReleased) return null
        val existing = pulseTrack
        if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) {
            return existing
        }
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(requiredBytes)
        val created = buildAudioTrack(maxOf(minBuf, requiredBytes * 2))
        pulseTrack = created
        return created
    }

    private fun ensureContinuousTrack(): AudioTrack? {
        if (isReleased) return null
        val existing = continuousTrack
        if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) {
            return existing
        }
        val chunkBytes = CONTINUOUS_CHUNK_SAMPLES * 2
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(chunkBytes * 2)
        val created = buildAudioTrack(minBuf)
        continuousTrack = created
        return created
    }

    private fun buildAudioTrack(bufferSizeBytes: Int): AudioTrack? {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE_HZ)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferSizeBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        return if (track.state == AudioTrack.STATE_INITIALIZED) track else {
            runCatching { track.release() }
            null
        }
    }

    private companion object {
        const val SAMPLE_RATE_HZ = 22_050
        const val CONTINUOUS_CHUNK_SAMPLES = 1_102
        const val AMPLITUDE = 0.45
    }
}
