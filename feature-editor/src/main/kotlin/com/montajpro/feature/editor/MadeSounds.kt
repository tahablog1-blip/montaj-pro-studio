package com.montajpro.feature.editor

import android.content.Context
import android.net.Uri
import com.montajpro.core.audio.MadeSound
import com.montajpro.core.audio.SoundSynth
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.core.model.US_PER_SECOND
import com.montajpro.core.motion.TypedLetters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Sounds the app makes itself and keeps as files, so a project can point at them like any other. */
object MadeSounds {
    /** Bump when a sound's recipe changes, so old files are made again. */
    private const val VERSION = 1

    suspend fun media(context: Context, sound: MadeSound, name: String): MediaRef = withContext(Dispatchers.IO) {
        val folder = File(context.filesDir, "sounds").apply { mkdirs() }
        val file = File(folder, "${sound.name.lowercase()}-v$VERSION.wav")
        if (!file.exists() || file.length() < 44) {
            val temp = File(folder, file.name + ".part")
            temp.writeBytes(SoundSynth.wav(SoundSynth.make(sound)))
            temp.renameTo(file)
        }
        MediaRef(
            uri = Uri.fromFile(file).toString(),
            name = name,
            kind = MediaKind.AUDIO,
            durationUs = (sound.seconds * US_PER_SECOND).toLong(),
            hasAudio = true,
        )
    }

    /** The keys of a typewriter for [text], typed in [typingUs]; the same text makes the same file. */
    suspend fun typing(context: Context, text: String, typingUs: Long, name: String): MediaRef = withContext(Dispatchers.IO) {
        val folder = File(context.filesDir, "sounds").apply { mkdirs() }
        val lengthUs = typingUs + 150_000L
        val key = "${text.hashCode().toUInt()}-${text.length}-$typingUs"
        val file = File(folder, "typing-$key-v$VERSION.wav")
        if (!file.exists() || file.length() < 44) {
            val temp = File(folder, file.name + ".part")
            temp.writeBytes(SoundSynth.wav(SoundSynth.typing(TypedLetters.strokesUs(text, typingUs), lengthUs)))
            temp.renameTo(file)
        }
        MediaRef(
            uri = Uri.fromFile(file).toString(),
            name = name,
            kind = MediaKind.AUDIO,
            durationUs = lengthUs,
            hasAudio = true,
        )
    }
}
