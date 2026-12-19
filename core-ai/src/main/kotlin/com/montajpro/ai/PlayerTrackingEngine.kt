package com.montajpro.ai

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.montajpro.core.tracking.FollowOutcome
import com.montajpro.core.tracking.FollowRequest
import com.montajpro.core.tracking.FollowWay
import com.montajpro.core.tracking.LiveFollow
import com.montajpro.core.tracking.PlayerSpotting
import com.montajpro.core.tracking.Spotted
import com.montajpro.core.tracking.FollowTarget
import com.montajpro.core.tracking.LensPicture
import com.montajpro.core.tracking.Place
import com.montajpro.core.tracking.PlayerFollowing
import com.montajpro.core.tracking.PlayerDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MODEL = "models/yolox_tiny.onnx"
private const val TAG = "PlayerTracking"

/** Follows a player through a clip. The video and the model both stay on the phone. */
class PlayerTrackingEngine @Inject constructor(@ApplicationContext private val context: Context) {

    /**
     * Follows what was pointed at ([requests], places on the film as shown at the start of
     * [target]) forwards or backwards through the clip, all through the same frames. Cancel the
     * coroutine to throw the work away; answer true to [stopRequested] to keep what has been
     * followed. Throws when the video cannot be decoded or the model cannot run.
     */
    suspend fun followMany(
        target: FollowTarget,
        requests: List<FollowRequest>,
        way: FollowWay,
        stopRequested: () -> Boolean,
        onProgress: (Float) -> Unit,
        onLive: (LiveFollow) -> Unit = {},
    ): List<FollowOutcome> = withContext(Dispatchers.Default) {
        val started = SystemClock.elapsedRealtime()
        detector().use { (detector, threads) ->
            val frames = VideoFrames(context, Uri.parse(target.segment.media.uri))
            val outcomes = PlayerFollowing.followMany(detector, frames, target, requests, stopRequested, onProgress, way, onLive)
            val seconds = (SystemClock.elapsedRealtime() - started) / 1000f
            Log.i(TAG, "Followed ${requests.size} ($way) in ${seconds}s on $threads threads: " +
                outcomes.joinToString { if (it is FollowOutcome.Followed) "${it.points.size} frames, ${it.end}" else it.toString() })
            outcomes
        }
    }

    suspend fun follow(
        target: FollowTarget,
        tap: Place,
        stopRequested: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): FollowOutcome = followMany(target, listOf(FollowRequest(tap)), FollowWay.FORWARD, stopRequested, onProgress).first()

    /** Every player and the ball on the frame at the start of [target], with their teams; null when unreadable. */
    suspend fun spot(target: FollowTarget, onPicture: (LensPicture) -> Unit = {}): List<Spotted>? = withContext(Dispatchers.Default) {
        val started = SystemClock.elapsedRealtime()
        detector().use { (detector, _) ->
            val found = PlayerSpotting.spot(detector, VideoFrames(context, Uri.parse(target.segment.media.uri)), target, onPicture)
            Log.i(TAG, "Spotted ${found?.size} in ${(SystemClock.elapsedRealtime() - started) / 1000f}s")
            found
        }
    }

    /** The frame under a tool waiting for a touch, for the lens above the finger. */
    suspend fun picture(target: FollowTarget): LensPicture? = withContext(Dispatchers.Default) {
        PlayerSpotting.picture(VideoFrames(context, Uri.parse(target.segment.media.uri)), target)
    }

    /** Runs [block] with the player finder loaded, and closes it after. */
    internal suspend fun <T> withDetector(block: suspend (PlayerDetector) -> T): T = detector().use { (detector, _) -> block(detector) }

    private class Loaded(val detector: OnnxPlayerDetector, val threads: Int) : AutoCloseable {
        operator fun component1() = detector
        operator fun component2() = threads
        override fun close() = detector.close()
    }

    private fun detector(): Loaded {
        val model = context.assets.open(MODEL).use { it.readBytes() }
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        return Loaded(OnnxPlayerDetector(model, threads), threads)
    }
}
