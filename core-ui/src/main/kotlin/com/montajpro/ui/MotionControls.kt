package com.montajpro.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.montajpro.core.model.EdgeMotion
import com.montajpro.core.model.LoopMotion
import com.montajpro.core.model.MAX_MOTION_US
import com.montajpro.core.model.MIN_MOTION_US
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.motion.MotionMath
import com.montajpro.core.motion.MotionTarget
import com.montajpro.core.motion.Pose
import java.util.Locale
import kotlin.math.ceil

private const val SAMPLE_US = 2_000_000L
private const val SAMPLE_EDGE_US = 900_000L
private const val TENTH_US = 100_000L

/** A duration chosen in tenths of a second, shown as "0.5 s". */
@Composable
fun MpDurationSlider(
    label: String,
    valueUs: Long,
    range: LongRange,
    onChange: (Long) -> Unit,
    onChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MpLabeledSlider(
        label = label,
        value = (valueUs / TENTH_US).toInt(),
        range = (range.first / TENTH_US).toInt()..(range.last / TENTH_US).toInt(),
        onChange = { onChange(it * TENTH_US) },
        onChangeFinished = onChangeFinished,
        valueText = stringResource(R.string.seconds_value, "%.1f".format(Locale.US, valueUs / 1_000_000.0)),
        modifier = modifier,
    )
}

/**
 * Entrance, exit and continuous movement of a clip or caption. Each choice plays itself, drawn by
 * the same maths that moves the real picture.
 *
 * @param picture shown moving for a clip; captions show letters instead.
 * @param onChoose a complete change. [onDrag] reports a slider while it moves.
 */
@Composable
fun MpMotionControls(
    motion: MotionSpec,
    isText: Boolean,
    picture: Bitmap?,
    onChoose: (MotionSpec) -> Unit,
    onDrag: (MotionSpec) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clock = rememberInfiniteTransition(label = "motion").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(SAMPLE_US.toInt() / 1000, easing = LinearEasing)),
        label = "motion-clock",
    )
    val target = if (isText) MotionTarget.CAPTION else MotionTarget.PICTURE
    val edges = remember(isText) { EdgeMotion.entries.filter { isText || !it.textOnly } }
    val range = MIN_MOTION_US..MAX_MOTION_US

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
        val enter = stringResource(R.string.motion_enter)
        Choices(enter) {
            edges.forEach { option ->
                MotionTile(
                    tag = "motion-enter-${option.name}",
                    group = enter,
                    name = stringResource(option.labelRes),
                    selected = motion.enter == option,
                    sample = MotionSpec(enter = option, enterUs = SAMPLE_EDGE_US),
                    target = target,
                    picture = picture,
                    clock = clock,
                    onClick = { onChoose(motion.copy(enter = option)) },
                )
            }
        }
        if (motion.enter != EdgeMotion.NONE) {
            MpDurationSlider(
                stringResource(R.string.motion_enter_duration),
                motion.enterUs,
                range,
                { onDrag(motion.copy(enterUs = it)) },
                onDragEnd,
            )
        }

        val exit = stringResource(R.string.motion_exit)
        Choices(exit) {
            edges.forEach { option ->
                MotionTile(
                    tag = "motion-exit-${option.name}",
                    group = exit,
                    name = stringResource(option.labelRes),
                    selected = motion.exit == option,
                    sample = MotionSpec(exit = option, exitUs = SAMPLE_EDGE_US),
                    target = target,
                    picture = picture,
                    clock = clock,
                    onClick = { onChoose(motion.copy(exit = option)) },
                )
            }
        }
        if (motion.exit != EdgeMotion.NONE) {
            MpDurationSlider(
                stringResource(R.string.motion_exit_duration),
                motion.exitUs,
                range,
                { onDrag(motion.copy(exitUs = it)) },
                onDragEnd,
            )
        }

        val loop = stringResource(R.string.motion_loop)
        Choices(loop) {
            LoopMotion.entries.forEach { option ->
                MotionTile(
                    tag = "motion-loop-${option.name}",
                    group = loop,
                    name = stringResource(option.labelRes),
                    selected = motion.loop == option,
                    sample = MotionSpec(loop = option, loopPercent = 80),
                    target = target,
                    picture = picture,
                    clock = clock,
                    onClick = { onChoose(motion.copy(loop = option)) },
                )
            }
        }
        if (motion.loop != LoopMotion.NONE) {
            MpLabeledSlider(
                label = stringResource(R.string.motion_strength),
                value = motion.loopPercent,
                range = 1..100,
                onChange = { onDrag(motion.copy(loopPercent = it)) },
                onChangeFinished = onDragEnd,
                valueText = "${motion.loopPercent}%",
            )
        }
    }
}

@Composable
private fun Choices(title: String, tiles: @Composable () -> Unit) {
    Text(title, style = MaterialTheme.typography.labelMedium)
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) { tiles() }
}

@Composable
private fun MotionTile(
    tag: String,
    group: String,
    name: String,
    selected: Boolean,
    sample: MotionSpec,
    target: MotionTarget,
    picture: Bitmap?,
    clock: State<Float>,
    onClick: () -> Unit,
) {
    val description = stringResource(R.string.motion_tile, group, name)
    fun pose(): Pose = MotionMath.pose(sample, (clock.value * SAMPLE_US).toLong(), SAMPLE_US, target)
    Column(
        Modifier
            .width(76.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = selected
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(width = 76.dp, height = 52.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MpColors.SurfaceHigh)
                .border(
                    if (selected) 2.dp else 1.dp,
                    if (selected) MpColors.VioletLight else MpColors.Outline,
                    MaterialTheme.shapes.small,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(width = 56.dp, height = 36.dp)
                    // Read while drawing, so an animation frame does not recompose anything.
                    .graphicsLayer {
                        val now = pose()
                        translationX = now.dx * size.width
                        translationY = now.dy * size.height
                        scaleX = now.scale
                        scaleY = now.scale
                        rotationZ = now.rotationDegrees
                        alpha = now.alpha.coerceIn(0f, 1f)
                    }
                    .drawWithContent {
                        val shown = pose().wipe.coerceIn(0f, 1f)
                        val left = if (layoutDirection == LayoutDirection.Rtl) size.width * (1f - shown) else 0f
                        clipRect(left = left, right = left + size.width * shown) { this@drawWithContent.drawContent() }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (picture != null) {
                    Image(
                        picture.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
                        listOf("أ", "ب", "ج").forEachIndexed { index, letter ->
                            Text(
                                letter,
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.graphicsLayer {
                                    alpha = if (index < ceil(pose().words * 3f)) 1f else 0f
                                },
                            )
                        }
                    }
                }
            }
        }
        Text(
            name,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MpColors.VioletLight else MpColors.OnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
