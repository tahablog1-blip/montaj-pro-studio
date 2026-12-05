package com.montajpro.ai

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.montajpro.core.tracking.FollowOutcome
import com.montajpro.core.tracking.FollowTarget
import com.montajpro.core.tracking.Place
import com.montajpro.core.tracking.PlayerFollowing
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MODEL = "models/yolox_tiny.onnx"
private const val TAG = "PlayerTracking"

/** Follows a player through a clip. The video and the model both stay on the phone. */
class PlayerTrackingEngine @Inject constructor(@ApplicationContext private val context: Context) {

    /**
     * Follows the player at [tap] (a place on the film) through [target]. Cancel the coroutine to
     * throw the work away; answer true to [stopRequested] to keep what has been followed.
     * Throws when the video cannot be decoded or the model cannot run.
     */
    suspend fun follow(
        target: FollowTarget,
        tap: Place,
        stopRequested: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): FollowOutcome = withContext(Dispatchers.Default) {
        val started = SystemClock.elapsedRealtime()
        val model = context.assets.open(MODEL).use { it.readBytes() }
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        OnnxPlayerDetector(model, threads).use { detector ->
            val frames = VideoFrames(context, Uri.parse(target.segment.media.uri))
            val outcome = PlayerFollowing.follow(detector, frames, target, tap, stopRequested, onProgress)
            val seconds = (SystemClock.elapsedRealtime() - started) / 1000f
            val summary = if (outcome is FollowOutcome.Followed) {
                "${outcome.points.size} frames, ${outcome.end}, ${outcome.doubts.size} doubtful stretches"
            } else {
                outcome.toString()
            }
            Log.i(TAG, "Followed in ${seconds}s on $threads threads: $summary")
            outcome
        }
    }
}
