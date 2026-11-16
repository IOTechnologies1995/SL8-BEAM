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
            val samples = synthesizeSendSamples(style)
            if (samples.isNotEmpty()) playPcm(samples)
        }
    }

    fun playReceiveSound() {
        val style = toneStyle
        if (!isEnabled || style == BeamToneStyle.SILENT) return
        scope.launch {
            val samples = synthesizeReceiveSamples(style)
            if (samples.isNotEmpty()) playPcm(samples)
        }
    }

    fun playErrorSound() {
        val style = toneStyle
        if (!isEnabled || style == BeamToneStyle.SILENT) return
        scope.launch {
            val samples = synthesizeErrorSamples(style)
            if (samples.isNotEmpty()) playPcm(samples)
        }
    }

    fun synthesizeSendSamples(style: BeamToneStyle): ShortArray = when (style) {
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
        BeamToneStyle.QUANTUM_DROP -> synthesizeSweep(
            durationMs = 145,
            startFreqHz = 1180.0,
            endFreqHz = 590.0,
            harmonicRatio = 2.0,
            amplitude = 0.32
        )
        BeamToneStyle.HYPER_PING -> {
            val p1 = synthesizeTone(durationMs = 65, freqHz = 1567.98, amplitude = 0.30)
            val gap = silenceMs(28)
            val p2 = synthesizeTone(durationMs = 110, freqHz = 1567.98, amplitude = 0.16)
            p1 + gap + p2
        }
        BeamToneStyle.PLASMA_BELL -> synthesizeFmBell(
            durationMs = 210,
            carrierHz = 1046.50,
            modRatio = 1.414,
            modIndex = 2.2,
            amplitude = 0.32
        )
        BeamToneStyle.SOLAR_HARP -> {
            val c5 = synthesizeTone(durationMs = 65, freqHz = 523.25, amplitude = 0.24)
            val e5 = synthesizeTone(durationMs = 65, freqHz = 659.25, amplitude = 0.26)
            val g5 = synthesizeTone(durationMs = 125, freqHz = 783.99, amplitude = 0.28)
            c5 + e5 + g5
        }
        BeamToneStyle.SUBSPACE_ECHO -> {
            val p1 = synthesizeTone(durationMs = 95, freqHz = 440.0, amplitude = 0.30)
            val gap = silenceMs(30)
            val p2 = synthesizeTone(durationMs = 140, freqHz = 659.25, amplitude = 0.28)
            p1 + gap + p2
        }
        BeamToneStyle.CIPHER_BEEP -> {
            val b1 = synthesizePulseTone(durationMs = 30, freqHz = 960.0, amplitude = 0.22)
            val b2 = synthesizePulseTone(durationMs = 30, freqHz = 1280.0, amplitude = 0.22)
            val b3 = synthesizePulseTone(durationMs = 45, freqHz = 1600.0, amplitude = 0.24)
            b1 + silenceMs(18) + b2 + silenceMs(18) + b3
        }
        BeamToneStyle.STEALTH_CLICK -> synthesizeTone(durationMs = 38, freqHz = 1350.0, amplitude = 0.24)
        BeamToneStyle.SILENT -> ShortArray(0)
    }

    fun synthesizeReceiveSamples(style: BeamToneStyle): ShortArray = when (style) {
        BeamToneStyle.CYBER_CHIRP -> {
            val first = synthesizeTone(durationMs = 75, freqHz = 880.0, amplitude = 0.32)
            val second = synthesizeTone(durationMs = 140, freqHz = 1174.66, amplitude = 0.36)
            first + silenceMs(25) + second
        }
        BeamToneStyle.ORBITAL_CHIME -> {
            val first = synthesizeTone(durationMs = 110, freqHz = 1318.51, amplitude = 0.30)
            val second = synthesizeTone(durationMs = 180, freqHz = 1567.98, amplitude = 0.32)
            first + silenceMs(30) + second
        }
        BeamToneStyle.RETRO_SYNTH -> {
            val n1 = synthesizePulseTone(durationMs = 65, freqHz = 659.25, amplitude = 0.24)
            val n2 = synthesizePulseTone(durationMs = 110, freqHz = 987.77, amplitude = 0.26)
            n1 + silenceMs(20) + n2
        }
        BeamToneStyle.QUANTUM_DROP -> {
            val drop = synthesizeSweep(
                durationMs = 135,
                startFreqHz = 1560.0,
                endFreqHz = 780.0,
                harmonicRatio = 1.5,
                amplitude = 0.34
            )
            val shimmer = synthesizeTone(durationMs = 130, freqHz = 1975.53, amplitude = 0.22)
            drop + silenceMs(22) + shimmer
        }
        BeamToneStyle.HYPER_PING -> {
            val p1 = synthesizeTone(durationMs = 75, freqHz = 1760.0, amplitude = 0.32)
            val p2 = synthesizeTone(durationMs = 95, freqHz = 1760.0, amplitude = 0.20)
            val p3 = synthesizeTone(durationMs = 130, freqHz = 1760.0, amplitude = 0.11)
            p1 + silenceMs(38) + p2 + silenceMs(42) + p3
        }
        BeamToneStyle.PLASMA_BELL -> {
            val b1 = synthesizeFmBell(
                durationMs = 140,
                carrierHz = 1174.66,
                modRatio = 1.414,
                modIndex = 2.0,
                amplitude = 0.28
            )
            val b2 = synthesizeFmBell(
                durationMs = 230,
                carrierHz = 1567.98,
                modRatio = 1.414,
                modIndex = 1.6,
                amplitude = 0.32
            )
            b1 + silenceMs(24) + b2
        }
        BeamToneStyle.SOLAR_HARP -> {
            val c5 = synthesizeTone(durationMs = 60, freqHz = 523.25, amplitude = 0.24)
            val e5 = synthesizeTone(durationMs = 60, freqHz = 659.25, amplitude = 0.26)
            val g5 = synthesizeTone(durationMs = 65, freqHz = 783.99, amplitude = 0.28)
            val b5 = synthesizeTone(durationMs = 165, freqHz = 987.77, amplitude = 0.30)
            c5 + e5 + g5 + b5
        }
        BeamToneStyle.SUBSPACE_ECHO -> {
            val low = synthesizeTone(durationMs = 105, freqHz = 392.0, amplitude = 0.32)
            val mid = synthesizeTone(durationMs = 145, freqHz = 587.33, amplitude = 0.30)
            val tail = synthesizeTone(durationMs = 165, freqHz = 783.99, amplitude = 0.18)
            low + silenceMs(30) + mid + silenceMs(30) + tail
        }
        BeamToneStyle.CIPHER_BEEP -> {
            val b1 = synthesizePulseTone(durationMs = 28, freqHz = 960.0, amplitude = 0.22)
            val b2 = synthesizePulseTone(durationMs = 28, freqHz = 1280.0, amplitude = 0.24)
            val b3 = synthesizePulseTone(durationMs = 28, freqHz = 960.0, amplitude = 0.22)
            val b4 = synthesizePulseTone(durationMs = 62, freqHz = 1600.0, amplitude = 0.27)
            b1 + silenceMs(20) + b2 + silenceMs(20) + b3 + silenceMs(20) + b4
        }
        BeamToneStyle.STEALTH_CLICK -> {
            val t1 = synthesizeTone(durationMs = 32, freqHz = 1050.0, amplitude = 0.22)
            val t2 = synthesizeTone(durationMs = 36, freqHz = 1400.0, amplitude = 0.24)
            t1 + silenceMs(35) + t2
        }
        BeamToneStyle.SILENT -> ShortArray(0)
    }

    fun synthesizeErrorSamples(style: BeamToneStyle): ShortArray = when (style) {
        BeamToneStyle.STEALTH_CLICK -> {
            val p1 = synthesizeTone(durationMs = 45, freqHz = 360.0, amplitude = 0.26)
            val p2 = synthesizeTone(durationMs = 55, freqHz = 260.0, amplitude = 0.26)
            p1 + silenceMs(40) + p2
        }
        BeamToneStyle.RETRO_SYNTH,
        BeamToneStyle.CIPHER_BEEP -> {
            val p1 = synthesizePulseTone(durationMs = 85, freqHz = 311.13, amplitude = 0.28)
            val p2 = synthesizePulseTone(durationMs = 130, freqHz = 207.65, amplitude = 0.30)
            p1 + silenceMs(35) + p2
        }
        BeamToneStyle.PLASMA_BELL,
        BeamToneStyle.QUANTUM_DROP -> synthesizeSweep(
            durationMs = 200,
            startFreqHz = 380.0,
            endFreqHz = 175.0,
            harmonicRatio = 1.25,
            amplitude = 0.36
        )
        BeamToneStyle.CYBER_CHIRP,
        BeamToneStyle.ORBITAL_CHIME,
        BeamToneStyle.HYPER_PING,
        BeamToneStyle.SOLAR_HARP,
        BeamToneStyle.SUBSPACE_ECHO -> {
            val pulse1 = synthesizeTone(durationMs = 95, freqHz = 300.0, amplitude = 0.40)
            val pulse2 = synthesizeTone(durationMs = 135, freqHz = 210.0, amplitude = 0.42)
            pulse1 + silenceMs(45) + pulse2
        }
        BeamToneStyle.SILENT -> ShortArray(0)
    }

    private fun silenceMs(durationMs: Int): ShortArray =
        ShortArray((SAMPLE_RATE * durationMs) / 1000)

    private fun synthesizeFmBell(
        durationMs: Int,
        carrierHz: Double,
        modRatio: Double,
        modIndex: Double,
        amplitude: Double
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        val attackSamples = (SAMPLE_RATE * 0.006).toInt().coerceAtLeast(1)
        val modFreqHz = carrierHz * modRatio
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val attack = if (i < attackSamples) i.toDouble() / attackSamples else 1.0
            val env = exp(-4.2 * t)
            val modEnv = exp(-6.0 * t)
            val modulator = modIndex * modEnv * sin(2.0 * PI * modFreqHz * i / SAMPLE_RATE)
            val wave = sin((2.0 * PI * carrierHz * i / SAMPLE_RATE) + modulator) * attack * env * amplitude
            out[i] = (wave * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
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
