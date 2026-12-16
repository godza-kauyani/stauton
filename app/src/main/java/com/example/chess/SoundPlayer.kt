package com.example.chess

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class ChessSound {
    MOVE,
    CAPTURE,
    CASTLE,
    CHECK,
    SUCCESS,
    ERROR
}

/**
 * Lightweight zero-asset synthesizer for crisp wooden chess piece taps and chimes.
 */
object SoundPlayer {
    @Volatile
    var enabled: Boolean = true

    fun play(sound: ChessSound) {
        if (!enabled) return
        thread(isDaemon = true, name = "staunton-sfx") {
            try {
                val sampleRate = 22050
                val samples = when (sound) {
                    ChessSound.MOVE -> synthWoodTap(sampleRate, baseFreq = 260.0, durMs = 45, decay = 75.0, amp = 0.55)
                    ChessSound.CAPTURE -> synthWoodTap(sampleRate, baseFreq = 190.0, durMs = 62, decay = 55.0, amp = 0.72)
                    ChessSound.CASTLE -> {
                        val a = synthWoodTap(sampleRate, 250.0, 38, 85.0, 0.5)
                        val gap = ShortArray(sampleRate / 16)
                        val b = synthWoodTap(sampleRate, 310.0, 42, 80.0, 0.55)
                        a + gap + b
                    }
                    ChessSound.CHECK -> synthTone(sampleRate, 520.0, 680.0, 95, 22.0, 0.45)
                    ChessSound.SUCCESS -> synthTone(sampleRate, 440.0, 660.0, 140, 14.0, 0.42)
                    ChessSound.ERROR -> synthTone(sampleRate, 220.0, 165.0, 110, 18.0, 0.35)
                }
                val bufBytes = samples.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep((samples.size * 1000L / sampleRate) + 30L)
                track.release()
            } catch (_: Throwable) {
                // Ignore audio errors on headless/muted environments
            }
        }
    }

    private fun synthWoodTap(sr: Int, baseFreq: Double, durMs: Int, decay: Double, amp: Double): ShortArray {
        val count = (sr * durMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val env = exp(-decay * t)
            val freq = baseFreq * (1.0 + 1.2 * exp(-180.0 * t))
            val wave = sin(2.0 * PI * freq * t) * 0.7 + sin(2.0 * PI * freq * 2.3 * t) * 0.3
            out[i] = (wave * env * amp * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun synthTone(sr: Int, f1: Double, f2: Double, durMs: Int, decay: Double, amp: Double): ShortArray {
        val count = (sr * durMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val env = exp(-decay * t)
            val freq = if (i < count / 2) f1 else f2
            val wave = sin(2.0 * PI * freq * t)
            out[i] = (wave * env * amp * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }
}
