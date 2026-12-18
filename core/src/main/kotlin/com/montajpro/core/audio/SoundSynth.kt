package com.montajpro.core.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** A sound the app makes itself, so it is free to use anywhere. */
enum class MadeSound(val seconds: Double) {
    BLEEP(3.0),
    CROWD(12.0),
    CHEER(6.0),
    GROAN(3.0),
    WHISTLE(1.2),
    FINAL_WHISTLE(3.6),
    CLICK(0.06),
    TICK(0.25),
    DRUM_ROLL(3.0),
}

/**
 * Makes simple sounds from nothing: a censor beep, crowd noise, a cheer, a groan, a referee's
 * whistle, a typing click. Built from sine waves and filtered noise, so nothing is borrowed.
 */
object SoundSynth {
    const val SAMPLE_RATE = 44_100

    fun make(sound: MadeSound, seed: Int = 7): ShortArray {
        val n = (sound.seconds * SAMPLE_RATE).toInt()
        val out = FloatArray(n)
        val random = Random(seed)
        when (sound) {
            MadeSound.BLEEP -> for (i in 0 until n) out[i] = 0.5f * sin(2 * PI * 1000 * i / SAMPLE_RATE).toFloat()
            MadeSound.CROWD -> crowd(out, random, swell = 0.0)
            MadeSound.CHEER -> crowd(out, random, swell = 1.0)
            MadeSound.GROAN -> groan(out, random)
            MadeSound.WHISTLE -> whistle(out, random, blasts = listOf(0.0 to 1.0))
            MadeSound.FINAL_WHISTLE -> whistle(out, random, blasts = listOf(0.0 to 0.6, 0.9 to 1.5, 1.8 to 3.4))
            MadeSound.CLICK -> for (i in 0 until n) {
                val t = i.toFloat() / n
                out[i] = (random.nextFloat() * 2 - 1) * exp(-t * 9).toFloat() * 0.6f
            }
            MadeSound.TICK -> for (i in 0 until n) {
                val t = i.toDouble() / SAMPLE_RATE
                out[i] = (0.6 * sin(2 * PI * 1800 * t) * exp(-t * 40)).toFloat()
            }
            MadeSound.DRUM_ROLL -> drumRoll(out, random)
        }
        fade(out, edgeSeconds = if (sound == MadeSound.CLICK || sound == MadeSound.TICK) 0.002 else 0.02)
        return toPcm(out)
    }

    /** Many voices: noise shaped to the band of speech, with slow waves of loudness. */
    private fun crowd(out: FloatArray, random: Random, swell: Double) {
        var low = 0f
        var band = 0f
        val total = out.size.toDouble()
        for (i in out.indices) {
            val white = random.nextFloat() * 2 - 1
            low += 0.08f * (white - low)          // takes away hiss
            band += 0.25f * (low - band)          // and the deepest rumble stays
            val t = i / SAMPLE_RATE.toDouble()
            val murmur = 0.75 + 0.15 * sin(2 * PI * 0.31 * t) + 0.1 * sin(2 * PI * 0.73 * t + 1.3)
            val rise = if (swell > 0) {
                val p = i / total
                // A cheer climbs fast, holds and dies down.
                if (p < 0.15) 0.4 + 0.6 * p / 0.15 else if (p < 0.6) 1.0 else 1.0 - 0.6 * (p - 0.6) / 0.4
            } else 1.0
            out[i] = ((low - band * 0.5f) * 2.6f * murmur * rise).toFloat()
        }
    }

    private fun groan(out: FloatArray, random: Random) {
        crowd(out, random, swell = 0.0)
        for (i in out.indices) {
            val p = i.toDouble() / out.size
            val shape = if (p < 0.2) p / 0.2 else 1.0 - 0.8 * (p - 0.2) / 0.8
            val t = i / SAMPLE_RATE.toDouble()
            // A falling "oh" sung by many voices over the murmur.
            val pitch = 260 - 90 * p
            val voice = 0.18 * sin(2 * PI * pitch * t) + 0.08 * sin(2 * PI * pitch * 2 * t)
            out[i] = ((out[i] * 0.7 + voice) * shape).toFloat()
        }
    }

    /** A pea whistle: a high tone that trills as the pea rattles. */
    private fun whistle(out: FloatArray, random: Random, blasts: List<Pair<Double, Double>>) {
        var phase = 0.0
        for (i in out.indices) {
            val t = i / SAMPLE_RATE.toDouble()
            val blast = blasts.firstOrNull { t >= it.first && t < it.second } ?: continue
            val local = t - blast.first
            val length = blast.second - blast.first
            val env = minOf(1.0, local / 0.02, (length - local) / 0.05).coerceAtLeast(0.0)
            val trill = 1 + 0.5 * sin(2 * PI * 32 * t)
            phase += 2 * PI * (2900 + 60 * sin(2 * PI * 32 * t)) / SAMPLE_RATE
            val breath = (random.nextFloat() * 2 - 1) * 0.04
            out[i] = ((0.45 * sin(phase) * trill / 1.5 + breath) * env).toFloat()
        }
    }

    private fun drumRoll(out: FloatArray, random: Random) {
        val hit = (SAMPLE_RATE / 18.0).toInt()
        for (i in out.indices) {
            val since = i % hit
            val p = i.toDouble() / out.size
            val env = exp(-since / (SAMPLE_RATE * 0.02))
            val t = i / SAMPLE_RATE.toDouble()
            val body = 0.4 * sin(2 * PI * 180 * t)
            val snare = (random.nextFloat() * 2 - 1) * 0.5
            out[i] = ((body + snare) * env * (0.4 + 0.6 * p)).toFloat()
        }
    }

    private fun fade(out: FloatArray, edgeSeconds: Double) {
        val edge = (edgeSeconds * SAMPLE_RATE).toInt().coerceAtMost(out.size / 2)
        for (i in 0 until edge) {
            val g = i.toFloat() / edge
            out[i] *= g
            out[out.size - 1 - i] *= g
        }
    }

    /**
     * A typewriter: a key strike at each of [strokesUs], each one a little different, in a sound
     * [lengthUs] long.
     */
    fun typing(strokesUs: List<Long>, lengthUs: Long, seed: Int = 11): ShortArray {
        val n = (lengthUs * SAMPLE_RATE / 1_000_000L).toInt().coerceAtLeast(1)
        val out = FloatArray(n)
        val random = Random(seed)
        val strike = (0.035 * SAMPLE_RATE).toInt()
        for (at in strokesUs) {
            val start = (at * SAMPLE_RATE / 1_000_000L).toInt()
            val pitch = 2200.0 + random.nextDouble() * 900.0
            val loud = 0.7f + random.nextFloat() * 0.3f
            for (i in 0 until strike) {
                val k = start + i
                if (k !in 0 until n) break
                val t = i.toDouble() / SAMPLE_RATE
                val body = sin(2 * PI * pitch * t) * exp(-t * 160)
                val noise = (random.nextFloat() * 2 - 1) * exp(-t * 90)
                out[k] += (loud * (0.5 * body + 0.5 * noise)).toFloat()
            }
        }
        fade(out, edgeSeconds = 0.002)
        return toPcm(out)
    }

    /** Scales to a safe loudness and turns into 16-bit samples. */
    private fun toPcm(out: FloatArray): ShortArray {
        var peak = 0f
        for (v in out) peak = maxOf(peak, abs(v))
        val gain = if (peak > 0f) 0.8f / peak else 0f
        return ShortArray(out.size) { (out[it] * gain * Short.MAX_VALUE).toInt().coerceIn(-32767, 32767).toShort() }
    }

    /** A mono 16-bit WAV file. */
    fun wav(samples: ShortArray, sampleRate: Int = SAMPLE_RATE): ByteArray {
        val dataSize = samples.size * 2
        val out = ByteArray(44 + dataSize)
        fun int(at: Int, v: Int) { for (i in 0..3) out[at + i] = (v shr (8 * i)).toByte() }
        fun short(at: Int, v: Int) { out[at] = v.toByte(); out[at + 1] = (v shr 8).toByte() }
        "RIFF".forEachIndexed { i, c -> out[i] = c.code.toByte() }
        int(4, 36 + dataSize)
        "WAVEfmt ".forEachIndexed { i, c -> out[8 + i] = c.code.toByte() }
        int(16, 16); short(20, 1); short(22, 1); int(24, sampleRate); int(28, sampleRate * 2); short(32, 2); short(34, 16)
        "data".forEachIndexed { i, c -> out[36 + i] = c.code.toByte() }
        int(40, dataSize)
        for (i in samples.indices) short(44 + i * 2, samples[i].toInt())
        return out
    }
}
