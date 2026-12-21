package com.montajpro.feature.audio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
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
import com.montajpro.core.model.AudioFx
import com.montajpro.core.model.Clip
import com.montajpro.core.model.EqPreset
import com.montajpro.core.model.VoiceFx
import com.montajpro.core.model.VisualizerStyle
import com.montajpro.core.model.MAX_VOLUME_PERCENT
import com.montajpro.core.model.US_PER_MS
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpIconAction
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
    tools: SoundTools? = null,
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
            if (tools != null) SoundSection(clip.audio, tools, onGestureEnd)
        }
    }
}

/** What the sound panel can do beyond volume and fades. A null action is not offered for this clip. */
data class SoundTools(
    val onFx: (AudioFx) -> Unit,
    val onRemoveSilence: (() -> Unit)?,
    val onLevel: (() -> Unit)?,
    val onDuck: (() -> Unit)?,
    val onFit: (() -> Unit)?,
    val onExtract: (() -> Unit)?,
    val onFavorite: (() -> Unit)?,
    val favorite: Boolean = false,
    /** Fades the sound at every cut in the project, so cuts do not click. */
    val onSmoothCuts: (() -> Unit)? = null,
)

@Composable
private fun SoundSection(fx: AudioFx, tools: SoundTools, onGestureEnd: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = MpDimens.SpaceS),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            tools.onRemoveSilence?.let {
                MpIconAction(MpIcons.Scenes, stringResource(R.string.sound_remove_silence), it, Modifier.testTag("sound-silence"))
            }
            tools.onLevel?.let {
                MpIconAction(MpIcons.Adjust, stringResource(R.string.sound_level), it, Modifier.testTag("sound-level"))
            }
            tools.onDuck?.let {
                MpIconAction(MpIcons.Volume, stringResource(R.string.sound_duck), it, Modifier.testTag("sound-duck"))
            }
            tools.onFit?.let {
                MpIconAction(MpIcons.Music, stringResource(R.string.sound_fit), it, Modifier.testTag("sound-fit"))
            }
            tools.onSmoothCuts?.let {
                MpIconAction(MpIcons.Wave, stringResource(R.string.sound_smooth_cuts), it, Modifier.testTag("sound-smooth-cuts"))
            }
            tools.onExtract?.let {
                MpIconAction(MpIcons.Download, stringResource(R.string.sound_extract), it, Modifier.testTag("sound-extract"))
            }
            tools.onFavorite?.let {
                MpIconAction(
                    if (tools.favorite) MpIcons.StarFull else MpIcons.Star,
                    stringResource(R.string.sound_favorite),
                    it,
                    Modifier.testTag("sound-favorite"),
                )
            }
        }
        Text(stringResource(R.string.sound_eq), style = MaterialTheme.typography.labelLarge)
        MpChoiceRow(
            options = EqPreset.entries,
            selected = fx.eq,
            label = { stringResource(eqLabel(it)) },
            onSelect = { tools.onFx(fx.copy(eq = it)); onGestureEnd() },
            tag = { "sound-eq-${it.name.lowercase()}" },
        )
        Text(stringResource(R.string.sound_voice), style = MaterialTheme.typography.labelLarge)
        MpChoiceRow(
            options = VoiceFx.entries,
            selected = fx.voice,
            label = { stringResource(voiceLabel(it)) },
            onSelect = { tools.onFx(fx.copy(voice = it)); onGestureEnd() },
            tag = { "sound-voice-${it.name.lowercase()}" },
        )
        MpLabeledSlider(
            label = stringResource(R.string.sound_denoise),
            value = fx.denoise,
            range = 0..100,
            onChange = { tools.onFx(fx.copy(denoise = it)) },
            onChangeFinished = onGestureEnd,
            valueText = "${fx.denoise}%",
            resetTo = 0,
        )
        MpLabeledSlider(
            label = stringResource(R.string.sound_dereverb),
            value = fx.dereverb,
            range = 0..100,
            onChange = { tools.onFx(fx.copy(dereverb = it)) },
            onChangeFinished = onGestureEnd,
            valueText = "${fx.dereverb}%",
            resetTo = 0,
            modifier = Modifier.testTag("sound-dereverb"),
        )
        Text(stringResource(R.string.sound_dereverb_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        MpLabeledSlider(
            label = stringResource(R.string.sound_pan),
            value = fx.pan,
            range = -100..100,
            onChange = { tools.onFx(fx.copy(pan = it)) },
            onChangeFinished = onGestureEnd,
            valueText = when {
                fx.pan < 0 -> stringResource(R.string.sound_pan_left, -fx.pan)
                fx.pan > 0 -> stringResource(R.string.sound_pan_right, fx.pan)
                else -> stringResource(R.string.sound_pan_centre)
            },
            resetTo = 0,
        )
        Text(stringResource(R.string.sound_viz), style = MaterialTheme.typography.labelLarge)
        MpChoiceRow(
            options = VisualizerStyle.entries,
            selected = fx.visualizer,
            label = { stringResource(vizLabel(it)) },
            onSelect = { tools.onFx(fx.copy(visualizer = it)); onGestureEnd() },
            tag = { "sound-viz-${it.name.lowercase()}" },
        )
        if (fx.visualizer != VisualizerStyle.NONE) {
            MpChoiceRow(
                options = VIZ_COLORS,
                selected = VIZ_COLORS.firstOrNull { it.first == fx.visualizerArgb } ?: VIZ_COLORS.first(),
                label = { stringResource(it.second) },
                onSelect = { tools.onFx(fx.copy(visualizerArgb = it.first)); onGestureEnd() },
                tag = { "sound-viz-color-${it.second}" },
            )
            MpLabeledSlider(
                label = stringResource(R.string.sound_viz_position),
                value = fx.visualizerYPermille / 10,
                range = 8..92,
                onChange = { tools.onFx(fx.copy(visualizerYPermille = it * 10)) },
                onChangeFinished = onGestureEnd,
                valueText = "${fx.visualizerYPermille / 10}%",
                resetTo = 82,
            )
        }
        if (fx.ducks.isNotEmpty()) {
            MpLabeledSlider(
                label = stringResource(R.string.sound_duck_depth),
                value = fx.duckPercent,
                range = 0..95,
                onChange = { tools.onFx(fx.copy(duckPercent = it)) },
                onChangeFinished = onGestureEnd,
                valueText = "${fx.duckPercent}%",
                resetTo = 70,
            )
        }
    }
}

private val VIZ_COLORS: List<Pair<Long, Int>> = listOf(
    0xFFFFFFFFL to R.string.sound_viz_white,
    0xFFFFD54FL to R.string.sound_viz_gold,
    0xFF4FC3F7L to R.string.sound_viz_blue,
    0xFF81C784L to R.string.sound_viz_green,
    0xFFFF5252L to R.string.sound_viz_red,
)

private fun vizLabel(style: VisualizerStyle): Int = when (style) {
    VisualizerStyle.NONE -> R.string.sound_viz_none
    VisualizerStyle.BARS -> R.string.sound_viz_bars
    VisualizerStyle.MIRROR -> R.string.sound_viz_mirror
    VisualizerStyle.CIRCLE -> R.string.sound_viz_circle
    VisualizerStyle.LINE -> R.string.sound_viz_line
}

private fun eqLabel(preset: EqPreset): Int = when (preset) {
    EqPreset.FLAT -> R.string.sound_eq_flat
    EqPreset.CLEAR_VOICE -> R.string.sound_eq_voice
    EqPreset.BASS_BOOST -> R.string.sound_eq_bass
    EqPreset.TREBLE -> R.string.sound_eq_treble
    EqPreset.WARM -> R.string.sound_eq_warm
    EqPreset.PODCAST -> R.string.sound_eq_podcast
    EqPreset.LOUD -> R.string.sound_eq_loud
}

private fun voiceLabel(voice: VoiceFx): Int = when (voice) {
    VoiceFx.NONE -> R.string.sound_voice_none
    VoiceFx.ECHO -> R.string.sound_voice_echo
    VoiceFx.HALL -> R.string.sound_voice_hall
    VoiceFx.RADIO -> R.string.sound_voice_radio
    VoiceFx.PHONE -> R.string.sound_voice_phone
    VoiceFx.ROBOT -> R.string.sound_voice_robot
    VoiceFx.DEEP -> R.string.sound_voice_deep
    VoiceFx.CHIPMUNK -> R.string.sound_voice_chipmunk
    VoiceFx.NO_VOCALS -> R.string.sound_voice_no_vocals
}

private fun seconds(milliseconds: Int): String = "${milliseconds / 1000}.${milliseconds % 1000 / 100}s"
