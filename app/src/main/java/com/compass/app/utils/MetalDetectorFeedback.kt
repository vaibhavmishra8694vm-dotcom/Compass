package com.compass.app.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin

/**
 * Zero-permission real-time audio synthesizer for the Metal / EMF Detector using [AudioTrack]
 * (`MODE_STREAM`, 44.1 kHz, mono, 16-bit PCM) on the media volume stream (`USAGE_MEDIA`).
 *
 * - Supports both continuous phase-continuous [MetalAudioStyle.TONE] mode (300..1500 Hz with
 *   rising volume and 5 ms click-free fade-in / fade-out ramps) and [MetalAudioStyle.PULSE] mode.
 * - Plays whenever media volume is > 0 (does not block on ringer silent/vibrate mode).
 * - Immediately stops and releases tracks when the screen leaves foreground.
 */
class MetalToneSynthesizer(context: Context) {
    private val audioManager: AudioManager? = runCatching {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }.getOrNull()

    private val audioLock = Any()

    @Volatile
    private var pulseTrack: AudioTrack? = null
    @Volatile
    private var continuousTrack: AudioTrack? = null
    private var continuousPhase: Double = 0.0
    private var currentFreqHz: Double = 300.0
    private var currentAmplitude: Double = 0.0
    private var isContinuousPlaying: Boolean = false
    @Volatile
    private var isReleased: Boolean = false

    fun canPlayAudio(): Boolean {
        if (isReleased) return false
        val am = audioManager ?: return true
        val mediaVolume = runCatching { am.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
        return mediaVolume > 0
    }

    /**
     * Synthesizes a single click-free sine beep pulse with 5 ms fade-in and 5 ms fade-out.
     */
    fun playBeepPulse(pitchHz: Float, durationMillis: Int) {
        if (!canPlayAudio() || pitchHz <= 0f || durationMillis <= 0) {
            stopContinuous()
            return
        }
        val sampleCount = ((SAMPLE_RATE_HZ * durationMillis) / 1_000).coerceAtLeast(FADE_SAMPLES * 2 + 1)
        val pcm = ShortArray(sampleCount)
        val fadeSamples = minOf(FADE_SAMPLES, sampleCount / 3).coerceAtLeast(1)
        val twoPiFreq = 2.0 * PI * pitchHz.toDouble() / SAMPLE_RATE_HZ.toDouble()

        for (i in 0 until sampleCount) {
            val envelope = when {
                i < fadeSamples -> i.toDouble() / fadeSamples.toDouble()
                i >= sampleCount - fadeSamples -> (sampleCount - 1 - i).toDouble() / fadeSamples.toDouble()
                else -> 1.0
            }
            val sample = sin(twoPiFreq * i) * envelope * PULSE_AMPLITUDE
            pcm[i] = (sample * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }

        synchronized(audioLock) {
            if (isReleased) return
            stopContinuousLocked()
            runCatching {
                val track = ensurePulseTrackLocked(pcm.size * 2) ?: return
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                }
                track.write(pcm, 0, pcm.size)
            }
        }
    }

    /**
     * Streams a ~20 ms phase-continuous sine chunk with smooth per-sample frequency and amplitude
     * interpolation (including a 5 ms fade-in from silence) to avoid clicks.
     */
    fun writeContinuousToneChunk(targetFrequencyHz: Float, targetAmplitude: Float) {
        if (!canPlayAudio() || targetFrequencyHz <= 0f || targetAmplitude <= 0f) {
            fadeOutAndStopContinuous()
            return
        }
        synchronized(audioLock) {
            if (isReleased) return
            runCatching {
                val track = ensureContinuousTrackLocked() ?: return
                val startingFromSilence = !isContinuousPlaying || track.playState != AudioTrack.PLAYSTATE_PLAYING
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                }
                if (startingFromSilence) {
                    currentFreqHz = targetFrequencyHz.toDouble()
                    currentAmplitude = 0.0
                    continuousPhase = 0.0
                }

                val chunkSamples = CONTINUOUS_CHUNK_SAMPLES
                val pcm = ShortArray(chunkSamples)
                val startFreq = currentFreqHz
                val endFreq = targetFrequencyHz.toDouble()
                val startAmp = currentAmplitude
                val endAmp = targetAmplitude.toDouble().coerceIn(0.0, 0.75)
                val ampRampSamples = if (startingFromSilence) FADE_SAMPLES else chunkSamples
                var phase = continuousPhase

                for (i in 0 until chunkSamples) {
                    val freqFrac = (i + 1).toDouble() / chunkSamples.toDouble()
                    val freq = startFreq + (endFreq - startFreq) * freqFrac
                    val ampFrac = ((i + 1).toDouble() / ampRampSamples.toDouble()).coerceIn(0.0, 1.0)
                    val amp = startAmp + (endAmp - startAmp) * ampFrac

                    pcm[i] = (sin(phase) * amp * Short.MAX_VALUE)
                        .toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()

                    phase += 2.0 * PI * freq / SAMPLE_RATE_HZ.toDouble()
                    if (phase >= 2.0 * PI) {
                        phase -= 2.0 * PI
                    }
                }

                continuousPhase = phase
                currentFreqHz = endFreq
                currentAmplitude = endAmp
                isContinuousPlaying = true
                track.write(pcm, 0, pcm.size)
            }
        }
    }

    /**
     * Smoothly fades the continuous tone to zero over 5 ms before pausing/flushing so there is no click.
     */
    fun fadeOutAndStopContinuous() {
        synchronized(audioLock) {
            if (!isReleased && isContinuousPlaying && currentAmplitude > 0.001) {
                runCatching {
                    val track = continuousTrack
                    if (track != null && track.state == AudioTrack.STATE_INITIALIZED &&
                        track.playState == AudioTrack.PLAYSTATE_PLAYING
                    ) {
                        val pcm = ShortArray(FADE_SAMPLES)
                        val startAmp = currentAmplitude
                        val phaseStep = 2.0 * PI * currentFreqHz / SAMPLE_RATE_HZ.toDouble()
                        var phase = continuousPhase
                        for (i in 0 until FADE_SAMPLES) {
                            val env = 1.0 - (i + 1).toDouble() / FADE_SAMPLES.toDouble()
                            pcm[i] = (sin(phase) * startAmp * env * Short.MAX_VALUE)
                                .toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                .toShort()
                            phase += phaseStep
                            if (phase >= 2.0 * PI) {
                                phase -= 2.0 * PI
                            }
                        }
                        track.write(pcm, 0, pcm.size)
                    }
                }
            }
            stopContinuousLocked()
        }
    }

    fun stopContinuous() {
        synchronized(audioLock) {
            stopContinuousLocked()
        }
    }

    private fun stopContinuousLocked() {
        runCatching {
            continuousTrack?.let { track ->
                if (track.state == AudioTrack.STATE_INITIALIZED &&
                    track.playState == AudioTrack.PLAYSTATE_PLAYING
                ) {
                    track.pause()
                    track.flush()
                }
            }
        }
        continuousPhase = 0.0
        currentAmplitude = 0.0
        isContinuousPlaying = false
    }

    fun stopAll() {
        synchronized(audioLock) {
            if (!isReleased && isContinuousPlaying && currentAmplitude > 0.001) {
                runCatching {
                    val track = continuousTrack
                    if (track != null && track.state == AudioTrack.STATE_INITIALIZED &&
                        track.playState == AudioTrack.PLAYSTATE_PLAYING
                    ) {
                        val pcm = ShortArray(FADE_SAMPLES)
                        val startAmp = currentAmplitude
                        val phaseStep = 2.0 * PI * currentFreqHz / SAMPLE_RATE_HZ.toDouble()
                        var phase = continuousPhase
                        for (i in 0 until FADE_SAMPLES) {
                            val env = 1.0 - (i + 1).toDouble() / FADE_SAMPLES.toDouble()
                            pcm[i] = (sin(phase) * startAmp * env * Short.MAX_VALUE)
                                .toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                .toShort()
                            phase += phaseStep
                            if (phase >= 2.0 * PI) {
                                phase -= 2.0 * PI
                            }
                        }
                        track.write(pcm, 0, pcm.size)
                    }
                }
            }
            stopContinuousLocked()
            runCatching {
                pulseTrack?.let { track ->
                    if (track.state == AudioTrack.STATE_INITIALIZED &&
                        track.playState == AudioTrack.PLAYSTATE_PLAYING
                    ) {
                        track.pause()
                        track.flush()
                    }
                }
            }
        }
    }

    fun release() {
        synchronized(audioLock) {
            isReleased = true
            stopContinuousLocked()
            runCatching {
                pulseTrack?.let { track ->
                    if (track.state == AudioTrack.STATE_INITIALIZED &&
                        track.playState == AudioTrack.PLAYSTATE_PLAYING
                    ) {
                        track.pause()
                        track.flush()
                    }
                }
            }
            runCatching { pulseTrack?.release() }
            runCatching { continuousTrack?.release() }
            pulseTrack = null
            continuousTrack = null
        }
    }

    private fun ensurePulseTrackLocked(requiredBytes: Int): AudioTrack? {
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

    private fun ensureContinuousTrackLocked(): AudioTrack? {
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
        const val SAMPLE_RATE_HZ = 44_100
        const val CONTINUOUS_CHUNK_SAMPLES = 882 // 20 ms at 44.1 kHz
        const val FADE_SAMPLES = 220 // 5 ms fade-in / fade-out at 44.1 kHz
        const val PULSE_AMPLITUDE = 0.45
    }
}
