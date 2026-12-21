package com.montajpro.core.model

/** Ready-made tone settings for a clip's sound. */
enum class EqPreset { FLAT, CLEAR_VOICE, BASS_BOOST, TREBLE, WARM, PODCAST, LOUD }

/** A change to the character of a voice or sound. */
enum class VoiceFx {
    NONE, ECHO, HALL, RADIO, PHONE, ROBOT, DEEP, CHIPMUNK,

    /** Takes away what sits in the middle of a stereo mix, which is usually the singer. Rough. */
    NO_VOCALS,
}

/** A moving picture of the sound drawn over the video while the clip plays. */
enum class VisualizerStyle { NONE, BARS, MIRROR, CIRCLE, LINE }

/**
 * How a clip's sound is processed beyond volume and fades: tone, a voice effect, left and right,
 * noise reduction, and the stretches where music steps back for speech.
 */
data class AudioFx(
    val eq: EqPreset = EqPreset.FLAT,
    val voice: VoiceFx = VoiceFx.NONE,
    /** -100 is fully left, 100 fully right. */
    val pan: Int = 0,
    /** 0 is off; higher takes away more steady background noise and rumble. */
    val denoise: Int = 0,
    /** Start and end pairs, in microseconds from the clip's start on the timeline, where it is quieter. */
    val ducks: List<Long> = emptyList(),
    /** How much quieter it gets inside [ducks], in percent. */
    val duckPercent: Int = 0,
    /** Sound bars drawn over the video while this clip plays; changes nothing in the sound itself. */
    val visualizer: VisualizerStyle = VisualizerStyle.NONE,
    val visualizerArgb: Long = 0xFFFFFFFF,
    /** Height of the picture's centre, thousandths of the frame height. */
    val visualizerYPermille: Int = 820,
    /** 0 is off; higher cuts more of the room's echo tail after each sound. An approximation, not a true dereverb. */
    val dereverb: Int = 0,
) {
    val isNeutral: Boolean
        get() = eq == EqPreset.FLAT && voice == VoiceFx.NONE && pan == 0 && denoise == 0 && dereverb == 0 &&
            (ducks.isEmpty() || duckPercent == 0)

    /** Semitones the voice effect moves the pitch, done by the resampler rather than the filter chain. */
    val pitchSemitones: Float
        get() = when (voice) {
            VoiceFx.DEEP -> -4f
            VoiceFx.CHIPMUNK -> 5f
            else -> 0f
        }

    fun clamped(): AudioFx = copy(
        pan = pan.coerceIn(-100, 100),
        denoise = denoise.coerceIn(0, 100),
        dereverb = dereverb.coerceIn(0, 100),
        duckPercent = duckPercent.coerceIn(0, 95),
        visualizerYPermille = visualizerYPermille.coerceIn(80, 920),
        ducks = ducks.chunked(2).filter { it.size == 2 && it[1] > it[0] }.take(MAX_DUCKS).flatten(),
    )

    companion object {
        const val MAX_DUCKS = 400
    }
}
