package com.livingbuddy.launcher

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class Snd { Launch, Boom, Pop, Zap, Jump, Poof, Ding, Hammer, Freeze, Bubble }

/** All sound effects are synthesised in code (no asset files needed). */
object SoundFx {
    private const val SR = 22050
    private val cache = HashMap<Snd, ShortArray>()
    private val handler = Handler(Looper.getMainLooper())

    fun play(s: Snd, volume: Float) {
        if (volume <= 0.01f) return
        val data = cache.getOrPut(s) { synth(s) }
        try {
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
                        .setSampleRate(SR)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(data.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(data, 0, data.size)
            track.setVolume(volume.coerceIn(0f, 1f))
            track.play()
            handler.postDelayed({ try { track.release() } catch (e: Exception) { } }, data.size * 1000L / SR + 400)
        } catch (e: Exception) {
        }
    }

    private fun gen(ms: Int, f: (Float, Float) -> Float): ShortArray {
        val n = SR * ms / 1000
        return ShortArray(n) { i ->
            val t = i / SR.toFloat()
            val p = i / n.toFloat()
            (f(t, p).coerceIn(-1f, 1f) * 20000f).toInt().toShort()
        }
    }

    private fun noise() = Random.nextFloat() * 2f - 1f

    private fun tone(freq: Float, t: Float): Float = sin(2.0 * PI * freq * t).toFloat()

    private fun synth(s: Snd): ShortArray = when (s) {
        Snd.Boom -> gen(700) { t, p -> noise() * (1f - p).pow(3f) * 0.9f + tone(60f * (1f - p), t) * 0.6f * (1f - p) }
        Snd.Launch -> gen(450) { _, p -> noise() * 0.6f * (1f - p) * (if (p < 0.1f) p * 10f else 1f) }
        Snd.Pop -> gen(120) { t, p -> tone(500f + 800f * p, t) * (1f - p) }
        Snd.Zap -> gen(250) { t, p -> tone(1800f - 1400f * p, t) * (1f - p) * 0.6f }
        Snd.Jump -> gen(200) { t, p -> tone(300f + 500f * p, t) * (1f - p) * 0.6f }
        Snd.Poof -> gen(300) { _, p -> noise() * (1f - p) * 0.4f }
        Snd.Ding -> gen(300) { t, p -> tone(880f, t) * (1f - p) * 0.6f }
        Snd.Hammer -> gen(350) { t, p -> tone(90f, t) * (1f - p) * (1f - p) + noise() * (1f - p).pow(4f) * 0.5f }
        Snd.Freeze -> gen(400) { t, p -> tone(2400f + 600f * tone(20f, t), t) * (1f - p) * 0.4f }
        Snd.Bubble -> gen(100) { t, p -> tone(700f + 1200f * p, t) * (1f - p) * 0.5f }
    }
}
