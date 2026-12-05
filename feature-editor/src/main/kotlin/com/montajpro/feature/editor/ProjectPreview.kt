@file:androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class,
    androidx.media3.common.util.ExperimentalApi::class,
)

package com.montajpro.feature.editor

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.montajpro.core.domain.PreviewQuality
import com.montajpro.core.export.ExportMath
import com.montajpro.core.model.Project
import com.montajpro.core.render.RenderPlanner
import com.montajpro.rendering.CompositionFactory
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

@HiltViewModel
class ProjectPreviewViewModel @Inject constructor(
    @ApplicationContext context: Context,
    compositions: CompositionFactory,
) : ViewModel() {
    val controller = PreviewController(context, compositions, viewModelScope, loops = true)

    override fun onCleared() {
        controller.release()
    }
}

/**
 * Shows a film that is not being edited, over and over, through the same renderer the editor and
 * the export use. A tap pauses and resumes it.
 */
@Composable
fun ProjectPreview(
    project: Project,
    modifier: Modifier = Modifier,
    viewModel: ProjectPreviewViewModel = hiltViewModel(),
) {
    val controller = viewModel.controller
    val player by controller.player.collectAsStateWithLifecycle()
    val playing by controller.isPlaying.collectAsStateWithLifecycle()
    val error by controller.error.collectAsStateWithLifecycle()
    // The user's pause is remembered, so that a change to the film does not start it again.
    var paused by rememberSaveable { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    val size = remember(project.aspect) { ExportMath.frameSize(project, PreviewQuality.BALANCED.shortSide) }
    val (ratioWidth, ratioHeight) = ExportMath.ratioOf(project)

    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose {
            resumed = false
            controller.pause()
        }
    }
    LaunchedEffect(project, size, resumed) {
        controller.show(RenderPlanner.plan(project), size)
        if (resumed && !paused) controller.play()
    }
    // The decoders are given back while the screen is not shown, for the picker to use.
    DisposableEffect(Unit) { onDispose { controller.release() } }

    Box(modifier.background(Color.Black).testTag("template-preview"), contentAlignment = Alignment.Center) {
        PreviewSurface(
            player = player,
            size = size,
            modifier = Modifier.aspectRatio(ratioWidth.toFloat() / ratioHeight),
        )
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = stringResource(R.string.common_play),
                ) {
                    paused = playing
                    if (playing) controller.pause() else controller.play()
                },
        )
        val failure = error
        if (failure != null) {
            Text(
                stringResource(R.string.editor_preview_error, failure),
                style = MaterialTheme.typography.bodySmall,
                color = MpColors.Danger,
                modifier = Modifier.background(MpColors.Surface).padding(8.dp),
            )
        } else if (paused && !playing) {
            Icon(
                MpIcons.Play,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(56.dp)
                    .background(Color(0x99000000), CircleShape)
                    .padding(12.dp),
            )
        }
    }
}
