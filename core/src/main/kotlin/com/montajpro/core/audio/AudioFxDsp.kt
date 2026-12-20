package com.montajpro.core.audio

import com.montajpro.core.model.AudioFx
import com.montajpro.core.model.EqPreset
import com.montajpro.core.model.VoiceFx
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** One second-order filter (the RBJ audio cookbook), with its own memory for one channel. */
class Biquad private constructor(
    private val b0: Float, private val b1: Float, private val b2: Float,
    private val a1: Float, private val a2: Float,
) {
    private var x1 = 0f
    private var x2 = 0f
    private var y1 = 0f
    private var y2 = 0f

    fun process(x: Float): Float {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }

    companion object {
        private fun make(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
            Biquad((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b2 / a0).toFloat(), (a1 / a0).toFloat(), (a2 / a0).toFloat())

        private fun w(freq: Double, rate: Int) = 2 * PI * (freq.coerceAtMost(rate * 0.45)) / rate

        fun highPass(freq: Double, rate: Int, q: Double = 0.707): Biquad {
            val w = w(freq, rate); val a = sin(w) / (2 * q); val c = cos(w)
            return make((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + a, -2 * c, 1 - a)
        }

        fun lowPass(freq: Double, rate: Int, q: Double = 0.707): Biquad {
            val w = w(freq, rate); val a = sin(w) / (2 * q); val c = cos(w)
            return make((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + a, -2 * c, 1 - a)
        }

        fun peak(freq: Double, rate: Int, db: Double, q: Double = 1.0): Biquad {
            val w = w(freq, rate); val a = sin(w) / (2 * q); val c = cos(w); val g = 10.0.pow(db / 40)
            return make(1 + a * g, -2 * c, 1 - a * g, 1 + a / g, -2 * c, 1 - a / g)
        }

        fun lowShelf(freq: Double, rate: Int, db: Double): Biquad {
            val w = w(freq, rate); val c = cos(w); val g = 10.0.pow(db / 40)
            val a = sin(w) / 2 * sqrt(2.0); val s = 2 * sqrt(g) * a
            return make(
                g * ((g + 1) - (g - 1) * c + s), 2 * g * ((g - 1) - (g + 1) * c), g * ((g + 1) - (g - 1) * c - s),
                (g + 1) + (g - 1) * c + s, -2 * ((g - 1) + (g + 1) * c), (g + 1) + (g - 1) * c - s,
            )
        }

        fun highShelf(freq: Double, rate: Int, db: Double): Biquad {
            val w = w(freq, rate); val c = cos(w); val g = 10.0.pow(db / 40)
            val a = sin(w) / 2 * sqrt(2.0); val s = 2 * sqrt(g) * a
            return make(
                g * ((g + 1) + (g - 1) * c + s), -2 * g * ((g - 1) + (g + 1) * c), g * ((g + 1) + (g - 1) * c - s),
                (g + 1) - (g - 1) * c + s, 2 * ((g - 1) - (g + 1) * c), (g + 1) - (g - 1) * c - s,
            )
        }
    }
}

/** A delay line for one channel. */
private class Delay(length: Int) {
    private val buf = FloatArray(length.coerceAtLeast(1))
    private var i = 0
    fun read(): Float = buf[i]
    fun write(x: Float) { buf[i] = x; i = (i + 1) % buf.size }
}

/**
 * The sound chain for one clip: tone, noise reduction, a voice effect, then left and right and the
 * stretches where it steps back. Works on interleaved float samples in -1..1, one frame at a time,
 * so the preview and the export sound the same. Pitch changes are left to the resampler.
 */
class AudioFxDsp(private val fx: AudioFx, private val rate: Int, private val channels: Int) {

    private val eq: List<Array<Biquad>> = List(channels) { eqFor(fx.eq, rate) }
    private val clean: List<Array<Biquad>> = List(channels) {
        if (fx.denoise > 0) arrayOf(Biquad.highPass(60.0 + fx.denoise * 1.2, rate)) else emptyArray()
    }
    private val band: List<Array<Biquad>> = List(channels) {
        when (fx.voice) {
            VoiceFx.RADIO -> arrayOf(Biquad.highPass(500.0, rate), Biquad.lowPass(3500.0, rate), Biquad.peak(1500.0, rate, 4.0))
            VoiceFx.PHONE -> arrayOf(Biquad.highPass(320.0, rate, 1.0), Biquad.lowPass(3200.0, rate, 1.0), Biquad.highPass(320.0, rate), Biquad.lowPass(3200.0, rate))
            else -> emptyArray()
        }
    }
    private val echo: List<Delay> = List(channels) { Delay(if (fx.voice == VoiceFx.ECHO) rate * 280 / 1000 else 1) }
    private val combs: List<List<Delay>> = List(channels) { ch ->
        if (fx.voice == VoiceFx.HALL) HALL_COMBS.map { Delay(it * rate / 44100 + ch * 23) } else emptyList()
    }
    private val allPasses: List<List<Delay>> = List(channels) {
        if (fx.voice == VoiceFx.HALL) HALL_ALLPASS.map { Delay(it * rate / 44100) } else emptyList()
    }
    private val gate = FloatArray(channels)
    private val gateGain = FloatArray(channels) { 1f }
    private val gateThreshold = (fx.denoise / 100f).pow(2) * 0.06f
    private val attack = (1 - exp(-1.0 / (rate * 0.005))).toFloat()
    private val release = (1 - exp(-1.0 / (rate * 0.12))).toFloat()
    // Room echo: a quick and a slow follower of the level; where the quick one has fallen well below
    // the slow one, the sound is a dying tail and is turned down.
    private val tailFast = FloatArray(channels)
    private val tailSlow = FloatArray(channels)
    private val tailGain = FloatArray(channels) { 1f }
    private val tailHighPass: List<Biquad?> = List(channels) { if (fx.dereverb > 0) Biquad.highPass(90.0, rate) else null }
    private val tailStrength = fx.dereverb / 100f
    private val fastRelease = (1 - exp(-1.0 / (rate * 0.012))).toFloat()
    private val slowRelease = (1 - exp(-1.0 / (rate * 0.25))).toFloat()
    private val tailSmooth = (1 - exp(-1.0 / (rate * 0.006))).toFloat()
    private var robotPhase = 0.0
    private val robotStep = 2 * PI * 55.0 / rate
    private val leftGain: Float
    private val rightGain: Float

    init {
        val angle = (fx.pan.coerceIn(-100, 100) + 100) / 200.0 * PI / 2
        // Constant power, scaled so the middle stays at full level.
        leftGain = (cos(angle) * sqrt(2.0)).toFloat().coerceAtMost(1f)
        rightGain = (sin(angle) * sqrt(2.0)).toFloat().coerceAtMost(1f)
    }

    /** Processes one frame of [frame] in place; [positionUs] is from the clip's start on the timeline. */
    fun processFrame(frame: FloatArray, positionUs: Long) {
        if (fx.voice == VoiceFx.NO_VOCALS && channels >= 2) {
            val side = (frame[0] - frame[1]) * 0.9f
            frame[0] = side
            frame[1] = -side
        }
        for (ch in 0 until channels) {
            var x = frame[ch]
            for (f in clean[ch]) x = f.process(x)
            if (fx.denoise > 0) x = gateSample(ch, x)
            if (fx.dereverb > 0) x = tailSample(ch, x)
            for (f in eq[ch]) x = f.process(x)
            x = voiceSample(ch, x)
            frame[ch] = x
        }
        if (channels >= 2 && fx.pan != 0) {
            frame[0] *= leftGain
            frame[1] *= rightGain
        }
        val duck = duckGain(positionUs)
        for (ch in 0 until channels) frame[ch] = (frame[ch] * duck).coerceIn(-1f, 1f)
        robotPhase += robotStep
        if (robotPhase > 2 * PI) robotPhase -= 2 * PI
    }

    private fun gateSample(ch: Int, x: Float): Float {
        val level = abs(x)
        gate[ch] += (level - gate[ch]) * (if (level > gate[ch]) attack else release)
        val target = if (gate[ch] >= gateThreshold) 1f else (gate[ch] / gateThreshold).pow(2)
        gateGain[ch] += (target - gateGain[ch]) * (if (target > gateGain[ch]) attack else release)
        return x * gateGain[ch]
    }

    private fun tailSample(ch: Int, input: Float): Float {
        val x = tailHighPass[ch]?.process(input) ?: input
        val level = abs(x)
        tailFast[ch] += (level - tailFast[ch]) * (if (level > tailFast[ch]) attack else fastRelease)
        tailSlow[ch] += (level - tailSlow[ch]) * (if (level > tailSlow[ch]) attack else slowRelease)
        val ratio = (tailFast[ch] / (tailSlow[ch] + 1e-5f)).coerceIn(0f, 1f)
        // Near 1 at the start of a sound; falls as it dies away. The tail is pushed down, never to silence.
        val target = (ratio.pow(1f + tailStrength * 3f)).coerceAtLeast(1f - tailStrength * 0.85f)
        tailGain[ch] += (target - tailGain[ch]) * tailSmooth
        return x * tailGain[ch]
    }

    /** Ready for tests: how much of [samples] (mono, -1..1) is left after the tail cut, in energy. */
    fun energyAfter(samples: FloatArray): Float {
        var total = 0f
        val frame = FloatArray(channels)
        samples.forEachIndexed { i, v ->
            for (c in 0 until channels) frame[c] = v
            processFrame(frame, i * 1_000_000L / rate)
            total += frame[0] * frame[0]
        }
        return total
    }

    private fun voiceSample(ch: Int, input: Float): Float {
        var x = input
        when (fx.voice) {
            VoiceFx.ECHO -> {
                val d = echo[ch]
                val delayed = d.read()
                d.write(x + delayed * 0.38f)
                x += delayed * 0.45f
            }
            VoiceFx.HALL -> {
                var wet = 0f
                combs[ch].forEach { d -> val y = d.read(); d.write(x + y * 0.78f); wet += y }
                wet /= HALL_COMBS.size
                allPasses[ch].forEach { d -> val y = d.read(); val v = wet + y * 0.5f; d.write(v); wet = y - v * 0.5f }
                x = x * 0.75f + wet * 0.55f
            }
            VoiceFx.RADIO -> {
                for (f in band[ch]) x = f.process(x)
                x = tanh(x * 2.2f) * 0.75f
            }
            VoiceFx.PHONE -> {
                for (f in band[ch]) x = f.process(x)
                x = (tanh(x * 3f) * 0.7f * 64f).toInt() / 64f
            }
            VoiceFx.ROBOT -> x = (x * (0.35f + 0.65f * sin(robotPhase).toFloat())) * 1.4f
            else -> Unit
        }
        return x
    }

    /** The gain the ducks give at [positionUs], with 150 ms ramps in and 300 ms out. */
    fun duckGain(positionUs: Long): Float = duckGainAt(fx, positionUs)

    companion object {
        private val HALL_COMBS = intArrayOf(1557, 1617, 1491, 1422)
        private val HALL_ALLPASS = intArrayOf(556, 441)
        private const val DUCK_IN_US = 150_000L
        private const val DUCK_OUT_US = 300_000L

        fun duckGainAt(fx: AudioFx, positionUs: Long): Float {
            if (fx.duckPercent == 0 || fx.ducks.size < 2) return 1f
            var depth = 0f
            var i = 0
            while (i + 1 < fx.ducks.size) {
                val start = fx.ducks[i]
                val end = fx.ducks[i + 1]
                val d = when {
                    positionUs < start - DUCK_IN_US || positionUs > end + DUCK_OUT_US -> 0f
                    positionUs < start -> 1f - (start - positionUs).toFloat() / DUCK_IN_US
                    positionUs <= end -> 1f
                    else -> 1f - (positionUs - end).toFloat() / DUCK_OUT_US
                }
                depth = max(depth, d)
                if (start > positionUs + DUCK_IN_US) break
                i += 2
            }
            return 1f - depth * fx.duckPercent / 100f
        }

        private fun eqFor(preset: EqPreset, rate: Int): Array<Biquad> = when (preset) {
            EqPreset.FLAT -> emptyArray()
            EqPreset.CLEAR_VOICE -> arrayOf(Biquad.highPass(90.0, rate), Biquad.peak(300.0, rate, -2.5), Biquad.peak(3000.0, rate, 4.0, 0.9))
            EqPreset.BASS_BOOST -> arrayOf(Biquad.lowShelf(120.0, rate, 6.0))
            EqPreset.TREBLE -> arrayOf(Biquad.highShelf(6000.0, rate, 5.0))
            EqPreset.WARM -> arrayOf(Biquad.lowShelf(200.0, rate, 3.0), Biquad.highShelf(8000.0, rate, -3.0))
            EqPreset.PODCAST -> arrayOf(Biquad.highPass(80.0, rate), Biquad.peak(250.0, rate, -3.0), Biquad.peak(4500.0, rate, 3.0))
            EqPreset.LOUD -> arrayOf(Biquad.lowShelf(100.0, rate, 4.0), Biquad.highShelf(7000.0, rate, 4.0), Biquad.peak(1000.0, rate, -1.5))
        }
    }
}
