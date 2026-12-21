package com.montajpro.feature.editor

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import com.montajpro.core.export.FrameSize

/**
 * The surface the preview draws into. Its pixel size is pinned to the composition's frame size and
 * the system scales it to the view.
 *
 * A composition player draws only when it has a new frame. A surface that followed the view's size
 * would therefore keep a picture drawn for an old size whenever the layout changed while paused,
 * for instance while the keyboard closes.
 *
 * The output is never cleared by hand: the player already lets go when the surface is destroyed,
 * and it rejects a request to clear any surface other than its current one.
 *
 * [onSurfaceReady] is told whenever there is a new surface to draw into, which starts out black.
 */
@Composable
fun PreviewSurface(
    player: Player?,
    size: FrameSize,
    modifier: Modifier = Modifier,
    onSurfaceReady: () -> Unit = {},
    onView: (SurfaceView) -> Unit = {},
) {
    var surface by remember { mutableStateOf<SurfaceView?>(null) }
    val ready by rememberUpdatedState(onSurfaceReady)
    AndroidView(
        factory = { context ->
            SurfaceView(context).also {
                it.holder.setFixedSize(size.width, size.height)
                it.holder.addCallback(
                    object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) = Unit

                        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) =
                            ready()

                        override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
                    },
                )
                surface = it
                onView(it)
            }
        },
        modifier = modifier,
        update = { it.holder.setFixedSize(size.width, size.height) },
    )
    val view = surface
    LaunchedEffect(view, player) {
        if (view != null) player?.setVideoSurfaceView(view)
    }
}
