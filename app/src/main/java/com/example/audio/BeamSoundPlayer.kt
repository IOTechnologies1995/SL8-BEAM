package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.BeamToneStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sign
import kotlin.math.sin

class BeamSoundPlayer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var isEnabled: Boolean = true

    @Volatile
    var toneStyle: BeamToneStyle = BeamToneStyle.CYBER_CHIRP

    fun playSendSound() {
        val style = toneStyle
        if (!isEnabled || style == BeamToneStyle.SILENT) return
        scope.launch {
            val samples = when (style) {
                BeamToneStyle.CYBER_CHIRP -> synthesizeSweep(
                    durationMs = 155,
                    startFreqHz = 660.0,
                    endFreqHz = 1320.0,
                    harmonicRatio = 1.5,
                    amplitude = 0.35
                )
                BeamToneStyle.ORBITAL_CHIME -> {
                    val p1 = synthesizeTone(durationMs = 90, freqHz = 987.77, amplitude = 0.28)
                    val p2 = synthesizeTone(durationMs = 160, freqHz = 1479.98, amplitude = 0.30)
                    p1 + p2
                }
                BeamToneStyle.RETRO_SYNTH -> {
                    val n1 = synthesizePulseTone(durationMs = 55, freqHz = 523.25, amplitude = 0.24)
                    val n2 = synthesizePulseTone(durationMs = 60, freqHz = 783.99, amplitude = 0.25)
                    val n3 = synthesizePulseTone(durationMs = 95, freqHz = 1046.50, amplitude = 0.27)
                    n1 + n2 + n3
                }
                BeamToneStyle.STEALTH_CLICK -> synthesizeTone(durationMs = 38, freqHz = 1350.0, amplitude = 0.24)
                BeamToneStyle.SILENT -> ShortArray(0)
            }
            if (samples.isNotEmpty()) playPcm(samples)
        }
    }

    fun playReceiveSound() {
        val style = toneStyle
        if (!isEnabled || style == BeamToneStyle.SILENT) return
        scope.launch {
            val samples = when (style) {
                BeamToneStyle.CYBER_CHIRP -> {
                    val first = synthesizeTone(durationMs = 75, freqHz = 880.0, amplitude = 0.32)
                    val gap = ShortArray((SAMPLE_RATE * 0.025).toInt())
                    val second = synthesizeTone(durationMs = 140, freqHz = 1174.66, amplitude = 0.36)
                    first + gap + second
                }
                BeamToneStyle.ORBITAL_CHIME -> {
                    val first = synthesizeTone(durationMs = 110, freqHz = 1318.51, amplitude = 0.30)
                    val gap = ShortArray((SAMPLE_RATE * 0.03).toInt())
                    val second = synthesizeTone(durationMs = 180, freqHz = 1567.98, amplitude = 0.32)
                    first + gap + second
                }
                BeamToneStyle.RETRO_SYNTH -> {
                    val n1 = synthesizePulseTone(durationMs = 65, freqHz = 659.25, amplitude = 0.24)
                    val gap = ShortArray((SAMPLE_RATE * 0.02).toInt())
                    val n2 = synthesizePulseTone(durationMs = 110, freqHz = 987.77, amplitude = 0.26)
                    n1 + gap + n2
                }
                BeamToneStyle.STEALTH_CLICK -> {
                    val t1 = synthesizeTone(durationMs = 32, freqHz = 1050.0, amplitude = 0.22)
                    val gap = ShortArray((SAMPLE_RATE * 0.035).toInt())
                    val t2 = synthesizeTone(durationMs = 36, freqHz = 1400.0, amplitude = 0.24)
                    t1 + gap + t2
                }
                BeamToneStyle.SILENT -> ShortArray(0)
            }
            if (samples.isNotEmpty()) playPcm(samples)
        }
    }

    fun playErrorSound() {
        val style = toneStyle
        if (!isEnabled || style == BeamToneStyle.SILENT) return
        scope.launch {
            val samples = when (style) {
                BeamToneStyle.STEALTH_CLICK -> {
                    val p1 = synthesizeTone(durationMs = 45, freqHz = 360.0, amplitude = 0.26)
                    val gap = ShortArray((SAMPLE_RATE * 0.04).toInt())
                    val p2 = synthesizeTone(durationMs = 55, freqHz = 260.0, amplitude = 0.26)
                    p1 + gap + p2
                }
                BeamToneStyle.RETRO_SYNTH -> {
                    val p1 = synthesizePulseTone(durationMs = 85, freqHz = 311.13, amplitude = 0.28)
                    val gap = ShortArray((SAMPLE_RATE * 0.035).toInt())
                    val p2 = synthesizePulseTone(durationMs = 130, freqHz = 207.65, amplitude = 0.30)
                    p1 + gap + p2
                }
                BeamToneStyle.CYBER_CHIRP,
                BeamToneStyle.ORBITAL_CHIME -> {
                    val pulse1 = synthesizeTone(durationMs = 95, freqHz = 300.0, amplitude = 0.40)
                    val gap = ShortArray((SAMPLE_RATE * 0.045).toInt())
                    val pulse2 = synthesizeTone(durationMs = 135, freqHz = 210.0, amplitude = 0.42)
                    pulse1 + gap + pulse2
                }
                BeamToneStyle.SILENT -> ShortArray(0)
            }
            if (samples.isNotEmpty()) playPcm(samples)
        }
    }

    private fun synthesizePulseTone(
        durationMs: Int,
        freqHz: Double,
        amplitude: Double
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val env = exp(-4.0 * t)
            val sine = sin(2.0 * PI * freqHz * i / SAMPLE_RATE)
            val wave = (0.65 * sine + 0.35 * sign(sine)) * env * amplitude
            out[i] = (wave * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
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
