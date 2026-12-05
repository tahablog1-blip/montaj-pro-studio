@file:androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class,
    androidx.media3.common.util.ExperimentalApi::class,
)

package com.montajpro.feature.editor

import android.content.Context
import android.util.Log
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.transformer.CompositionPlayer
import com.montajpro.core.export.FrameSize
import com.montajpro.core.render.RenderPlan
import com.montajpro.rendering.CompositionFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Owns the real preview player. It plays the same composition the exporter writes, so what is seen
 * is what is rendered. All calls must come from the main thread.
 */
class PreviewController(
    private val context: Context,
    private val compositions: CompositionFactory,
    private val scope: CoroutineScope,
    /** Starts again from the beginning at the end, for a film that is only being shown. */
    private val loops: Boolean = false,
) {
    private val mutablePlayer = MutableStateFlow<CompositionPlayer?>(null)
    val player: StateFlow<CompositionPlayer?> = mutablePlayer.asStateFlow()

    private val mutablePosition = MutableStateFlow(0L)
    val positionUs: StateFlow<Long> = mutablePosition.asStateFlow()

    private val mutablePlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = mutablePlaying.asStateFlow()

    private val mutableError = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = mutableError.asStateFlow()

    private var plan: RenderPlan? = null
    private var size: FrameSize? = null
    private var ticker: Job? = null
    private var pendingSeek: Job? = null
    private var redraw: Job? = null
    private var recoveries = 0

    /** Asked for by [playWhenShown], and played once the composition shows the change. */
    private var requested: LongRange? = null
    private var stopAtUs: Long? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            mutablePlaying.value = isPlaying
            ticker?.cancel()
            if (isPlaying) ticker = scope.launch { followPlayback() }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) recoveries = 0
            if (playbackState == Player.STATE_ENDED) {
                mutablePosition.value = plan?.durationUs ?: 0L
                mutablePlayer.value?.pause()
                // Posted: the player is still reporting, and is not asked to move from inside that.
                if (loops) scope.launch(Dispatchers.Main) { play() }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val failed = mutablePlayer.value ?: return
            // This can arrive from inside setComposition, where releasing the player would leave it
            // half built. Dispatchers.Main always posts, so it is handled once that call returns.
            scope.launch(Dispatchers.Main) { onFailed(failed, error) }
        }
    }

    /** Rebuilds the composition when the picture or sound actually changed. */
    fun show(newPlan: RenderPlan?, newSize: FrameSize) {
        if (newPlan == plan && newSize == size && mutablePlayer.value != null) {
            playRequested()
            return
        }
        plan = newPlan
        size = newSize
        mutableError.value = null
        if (newPlan == null) {
            discardPlayer()
            mutablePosition.value = 0
            return
        }
        mutablePosition.value = mutablePosition.value.coerceIn(0, newPlan.durationUs)
        build()
        playRequested()
    }

    /** Plays [rangeUs] once, after the next [show], so that a movement just chosen can be seen. */
    fun playWhenShown(rangeUs: LongRange) {
        requested = rangeUs
    }

    private fun playRequested() {
        val range = requested ?: return
        requested = null
        val current = mutablePlayer.value ?: return
        val duration = plan?.durationUs ?: return
        pendingSeek?.cancel()
        redraw?.cancel()
        mutablePosition.value = range.first.coerceIn(0, duration)
        stopAtUs = range.last.coerceAtMost(duration)
        current.seekTo(toMs(mutablePosition.value))
        current.play()
    }

    private fun forgetRange() {
        requested = null
        stopAtUs = null
        redraw?.cancel()
    }

    private fun build() {
        val wanted = plan ?: return
        val frame = size ?: return
        try {
            val current = mutablePlayer.value ?: CompositionPlayer.Builder(context).build().also {
                it.addListener(listener)
                mutablePlayer.value = it
            }
            current.pause()
            current.setComposition(compositions.create(wanted, frame), toMs(mutablePosition.value))
            if (current.playbackState == Player.STATE_IDLE) current.prepare()
        } catch (e: RuntimeException) {
            Log.e(TAG, "Could not build the preview", e)
            mutableError.value = e.message ?: e.javaClass.simpleName
            discardPlayer()
        }
    }

    /** A failed composition player cannot be reused: it is dropped, and rebuilt after a timeout. */
    private fun onFailed(failed: CompositionPlayer, error: PlaybackException) {
        if (mutablePlayer.value !== failed) return
        discardPlayer()
        // The player allows a fixed half second for releasing the previous clips' decoders, which a
        // slow device can overrun. Nothing is wrong with the composition itself.
        if (error.errorCode == PlaybackException.ERROR_CODE_TIMEOUT && recoveries < MAX_RECOVERIES) {
            recoveries++
            Log.w(TAG, "The preview timed out; building it again", error)
            build()
            // A movement that was being shown when the player failed is still wanted.
            if (stopAtUs != null) mutablePlayer.value?.play()
        } else {
            Log.e(TAG, "Preview failed", error)
            mutableError.value = error.errorCodeName
        }
    }

    fun play() {
        forgetRange()
        val current = mutablePlayer.value ?: return
        val duration = plan?.durationUs ?: return
        if (mutablePosition.value >= duration - END_TOLERANCE_US) seekTo(0)
        // A throttled seek may still be waiting; send what is on screen before playing.
        if (pendingSeek?.isActive == true) {
            pendingSeek?.cancel()
            current.seekTo(toMs(mutablePosition.value))
        }
        current.play()
    }

    fun pause() {
        forgetRange()
        mutablePlayer.value?.pause()
    }

    /** The shown position moves at once; decoder seeks are throttled while scrubbing. */
    fun seekTo(positionUs: Long) {
        forgetRange()
        mutablePosition.value = positionUs.coerceIn(0, plan?.durationUs ?: 0)
        if (pendingSeek?.isActive == true) return
        pendingSeek = scope.launch {
            var sent = -1L
            while (sent != mutablePosition.value) {
                sent = mutablePosition.value
                mutablePlayer.value?.seekTo(toMs(sent))
                delay(SEEK_INTERVAL_MS)
                if (mutablePlaying.value) break
            }
        }
    }

    /** Draws the frame on screen again, for a surface that has only just appeared. */
    fun redrawFrame() {
        val current = mutablePlayer.value ?: return
        if (mutablePlaying.value) return
        redraw?.cancel()
        redrawWhenSettled(current)
    }

    fun release() {
        forgetRange()
        discardPlayer()
        plan = null
    }

    private suspend fun followPlayback() {
        while (true) {
            val current = mutablePlayer.value ?: return
            mutablePosition.value = (current.currentPosition * 1000).coerceIn(0, plan?.durationUs ?: 0)
            val stop = stopAtUs
            if (stop != null && mutablePosition.value >= stop) {
                stopAtUs = null
                current.pause()
                redrawWhenSettled(current)
            }
            delay(FRAME_MS)
        }
    }

    /**
     * A device that fell behind is left showing an earlier frame after an automatic stop; seeking
     * draws the right one. The player ignores a seek to the millisecond it is already on, so this
     * waits for the pause to take effect and then goes one millisecond back. It runs outside the
     * ticker, which the pause cancels.
     */
    private fun redrawWhenSettled(stopped: CompositionPlayer) {
        redraw = scope.launch {
            delay(SETTLE_MS)
            if (mutablePlayer.value === stopped) {
                val at = stopped.currentPosition
                stopped.seekTo(if (at > 0) at - 1 else at + 1)
            }
        }
    }

    private fun discardPlayer() {
        ticker?.cancel()
        pendingSeek?.cancel()
        redraw?.cancel()
        mutablePlaying.value = false
        mutablePlayer.value?.let {
            it.removeListener(listener)
            it.release()
        }
        mutablePlayer.value = null
    }

    // Rounded up, so that stepping one frame forward really reaches that frame.
    private fun toMs(us: Long): Long = (us + 999) / 1000

    private companion object {
        const val TAG = "Preview"
        const val FRAME_MS = 33L
        const val SEEK_INTERVAL_MS = 60L
        const val SETTLE_MS = 120L
        const val END_TOLERANCE_US = 50_000L
        const val MAX_RECOVERIES = 2
    }
}
