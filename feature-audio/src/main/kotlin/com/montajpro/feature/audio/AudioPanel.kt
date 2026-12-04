package com.montajpro.feature.audio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MAX_VOLUME_PERCENT
import com.montajpro.core.model.US_PER_MS
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.R

private const val MAX_FADE_MS = 10_000

/** Volume and fades of one clip, on any track that carries sound. */
@Composable
fun AudioPanel(
    clip: Clip,
    onVolume: (Int) -> Unit,
    onFades: (fadeInUs: Long, fadeOutUs: Long) -> Unit,
    onGestureEnd: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val maxFadeMs = (clip.durationUs / US_PER_MS).toInt().coerceAtMost(MAX_FADE_MS)
    Column(
        modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).testTag("audio-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.audio_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = MpDimens.SpaceL)) {
            Text(
                clip.media?.name.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MpColors.Muted,
                maxLines = 1,
            )
            MpLabeledSlider(
                label = stringResource(R.string.audio_volume),
                value = clip.volumePercent,
                range = 0..MAX_VOLUME_PERCENT,
                onChange = onVolume,
                onChangeFinished = onGestureEnd,
                valueText = "${clip.volumePercent}%",
                resetTo = 100,
            )
            val fadeInMs = (clip.fadeInUs / US_PER_MS).toInt()
            val fadeOutMs = (clip.fadeOutUs / US_PER_MS).toInt()
            MpLabeledSlider(
                label = stringResource(R.string.audio_fade_in),
                value = fadeInMs,
                range = 0..maxFadeMs,
                onChange = { onFades(it * US_PER_MS, clip.fadeOutUs) },
                onChangeFinished = onGestureEnd,
                valueText = seconds(fadeInMs),
                resetTo = 0,
            )
            MpLabeledSlider(
                label = stringResource(R.string.audio_fade_out),
                value = fadeOutMs,
                range = 0..maxFadeMs,
                onChange = { onFades(clip.fadeInUs, it * US_PER_MS) },
                onChangeFinished = onGestureEnd,
                valueText = seconds(fadeOutMs),
                resetTo = 0,
            )
        }
    }
}

private fun seconds(milliseconds: Int): String = "${milliseconds / 1000}.${milliseconds % 1000 / 100}s"
