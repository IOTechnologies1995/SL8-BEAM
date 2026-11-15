package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class BeamSoundPlayer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var isEnabled: Boolean = true

    fun playSendSound() {
        if (!isEnabled) return
        scope.launch {
            // Futuristic ascending harmonic chirp (660 Hz -> 1320 Hz)
            val samples = synthesizeSweep(
                durationMs = 155,
                startFreqHz = 660.0,
                endFreqHz = 1320.0,
                harmonicRatio = 1.5,
                amplitude = 0.35
            )
            playPcm(samples)
        }
    }

    fun playReceiveSound() {
        if (!isEnabled) return
        scope.launch {
            // Crisp two-tone futuristic telemetry chime (880 Hz -> 1174.66 Hz)
            val first = synthesizeTone(durationMs = 75, freqHz = 880.0, amplitude = 0.32)
            val gap = ShortArray((SAMPLE_RATE * 0.025).toInt())
            val second = synthesizeTone(durationMs = 140, freqHz = 1174.66, amplitude = 0.36)
            playPcm(first + gap + second)
        }
    }

    fun playErrorSound() {
        if (!isEnabled) return
        scope.launch {
            // Double low-frequency cybernetic fault pulse (300 Hz, 210 Hz)
            val pulse1 = synthesizeTone(durationMs = 95, freqHz = 300.0, amplitude = 0.40)
            val gap = ShortArray((SAMPLE_RATE * 0.045).toInt())
            val pulse2 = synthesizeTone(durationMs = 135, freqHz = 210.0, amplitude = 0.42)
            playPcm(pulse1 + gap + pulse2)
        }
    }

    private fun synthesizeSweep(
        durationMs: Int,
        startFreqHz: Double,
        endFreqHz: Double,
        harmonicRatio: Double,
        amplitude: Double
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        var harmonicPhase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = startFreqHz + (endFreqHz - startFreqHz) * t
            phase += 2.0 * PI * freq / SAMPLE_RATE
            harmonicPhase += 2.0 * PI * (freq * harmonicRatio) / SAMPLE_RATE
            val envelope = sin(PI * t).coerceAtLeast(0.0) * exp(-2.2 * t)
            val wave = (0.75 * sin(phase) + 0.25 * sin(harmonicPhase)) * envelope * amplitude
            out[i] = (wave * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun synthesizeTone(
        durationMs: Int,
        freqHz: Double,
        amplitude: Double
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        val attackSamples = (SAMPLE_RATE * 0.008).toInt().coerceAtLeast(1)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
            val decay = exp(-3.5 * t)
            val fundamental = sin(2.0 * PI * freqHz * i / SAMPLE_RATE)
            val overtone = 0.22 * sin(2.0 * PI * (freqHz * 2.0) * i / SAMPLE_RATE)
            val sample = (fundamental + overtone) * attack * decay * amplitude
            out[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun playPcm(samples: ShortArray) {
        runCatching {
            val byteSize = samples.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(byteSize)
                .build()

            track.write(samples, 0, samples.size)
            track.setNotificationMarkerPosition(samples.size)
            track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                override fun onMarkerReached(t: AudioTrack?) {
                    runCatching {
                        t?.stop()
                        t?.release()
                    }
                }

                override fun onPeriodicNotification(t: AudioTrack?) {}
            })
            track.play()
        }
    }

    companion object {
        private const val SAMPLE_RATE = 44100
    }
}
