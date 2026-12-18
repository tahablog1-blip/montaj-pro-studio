package com.montajpro.ai

import android.content.Context
import android.net.Uri
import com.montajpro.core.camera.AutoCamera
import com.montajpro.core.camera.CameraLook
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads a stretch of a video for the automatic camera: how the camera shook, and where the main person
 * stands. Everything stays on the phone.
 */
class SmartCameraEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val players: PlayerTrackingEngine,
) {
    /** Camera movement between [fromUs] and [toUs] of the source, read often enough to see a shake. */
    suspend fun shake(uri: String, fromUs: Long, toUs: Long, onProgress: (Float) -> Unit = {}): List<CameraLook> =
        withContext(Dispatchers.Default) {
            val step = maxOf(SHAKE_STEP_US, (toUs - fromUs) / MOST_LOOKS)
            AutoCamera.look(VideoFrames(context, Uri.parse(uri)), fromUs, toUs, step, onProgress = onProgress)
        }

    /** Where the main person stands between [fromUs] and [toUs], twice a second. */
    suspend fun people(uri: String, fromUs: Long, toUs: Long, onProgress: (Float) -> Unit = {}): List<CameraLook> =
        withContext(Dispatchers.Default) {
            val step = maxOf(PEOPLE_STEP_US, (toUs - fromUs) / MOST_LOOKS)
            players.withDetector { detector ->
                AutoCamera.look(VideoFrames(context, Uri.parse(uri)), fromUs, toUs, step, detector, onProgress)
            }
        }

    private companion object {
        const val SHAKE_STEP_US = 83_000L
        const val PEOPLE_STEP_US = 500_000L
        const val MOST_LOOKS = 720L
    }
}
