package com.montajpro.feature.editor

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import com.montajpro.core.audio.CrowdSound
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The stands recordings that come with the app. They live in the app's assets and are copied to
 * its files on first use, so a project can point at them like any other sound.
 */
object CrowdSounds {
    const val FOLDER = "crowd"

    fun isCrowd(media: MediaRef?): Boolean = media?.uri?.contains("/$FOLDER/") == true && media.kind == MediaKind.AUDIO

    suspend fun file(context: Context, sound: CrowdSound): File = withContext(Dispatchers.IO) {
        val folder = File(context.filesDir, FOLDER).apply { mkdirs() }
        val file = File(folder, "${sound.id}.mp3")
        if (!file.exists() || file.length() < 1000) {
            val temp = File(folder, file.name + ".part")
            context.assets.open("$FOLDER/${sound.id}.mp3").use { input -> temp.outputStream().use { input.copyTo(it) } }
            temp.renameTo(file)
        }
        file
    }

    suspend fun media(context: Context, sound: CrowdSound, name: String): MediaRef = MediaRef(
        uri = Uri.fromFile(file(context, sound)).toString(),
        name = name,
        kind = MediaKind.AUDIO,
        durationUs = sound.durationUs,
        hasAudio = true,
    )
}

/** Plays one stands recording at a time to listen to it before it goes on the film. */
class CrowdPreview {
    private var player: MediaPlayer? = null
    var playingId: String? = null
        private set

    fun play(file: File, id: String, onEnd: () -> Unit) {
        stop()
        val p = MediaPlayer()
        runCatching {
            p.setDataSource(file.absolutePath)
            p.setOnCompletionListener { stop(); onEnd() }
            p.prepare()
            p.start()
            player = p
            playingId = id
        }.onFailure { p.release() }
    }

    fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        playingId = null
    }
}
