package com.montajpro.feature.effects

import android.graphics.Bitmap
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.montajpro.core.effects.ColorGrade
import com.montajpro.core.effects.ShaderUniforms
import com.montajpro.core.effects.Shaders
import com.montajpro.core.model.Clip
import com.montajpro.core.model.ClipEffect
import com.montajpro.core.model.ColorAdjustment
import com.montajpro.core.model.ColorFilter
import com.montajpro.core.model.ColorSpec
import com.montajpro.core.model.EffectCategory
import com.montajpro.core.model.EffectPreset
import com.montajpro.core.model.EffectValue
import com.montajpro.core.model.FilterCategory
import com.montajpro.core.model.MAX_TRANSITION_US
import com.montajpro.core.model.MIN_TRANSITION_US
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.TransitionCategory
import com.montajpro.core.model.TransitionKind
import com.montajpro.core.model.TransitionSpec
import com.montajpro.core.model.VisualEffect
import com.montajpro.core.motion.sourceTime
import com.montajpro.core.motion.valueAt
import com.montajpro.core.render.TransitionMoment
import com.montajpro.rendering.ShaderThumbnailer
import com.montajpro.rendering.ThumbnailPass
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpDurationSlider
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpTextTabs
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpMotionControls
import com.montajpro.ui.R
import com.montajpro.ui.labelRes
import kotlin.math.roundToInt

enum class LookTab { EFFECTS, FILTERS, COLOR, MOTION, TRANSITION }

/** True while the panel edits an adjustment layer, which has no movement, changes or colour tables. */
private val LocalLayerLook = androidx.compose.runtime.staticCompositionLocalOf { false }

/** The tabs an adjustment layer can use. */
private val LayerTabs = listOf(LookTab.EFFECTS, LookTab.FILTERS, LookTab.COLOR)

/**
 * What the panel asks of the editor. The "drag" calls arrive many times while a slider moves and are
 * closed by [gestureEnd]; the others are complete changes.
 */
interface LookActions {
    fun toggleEffect(effect: VisualEffect)
    fun dragEffect(effect: VisualEffect, intensity: Int)

    /** [change] receives the effect as it is now and the playhead's moment of the source. */
    fun dragSettings(effect: VisualEffect, change: (ClipEffect, Long) -> ClipEffect)
    fun changeSettings(effect: VisualEffect, change: (ClipEffect, Long) -> ClipEffect)
    fun moveEffect(effect: VisualEffect, by: Int)
    fun clearEffects()
    fun savePreset(name: String)
    fun applyPreset(preset: EffectPreset)
    fun deletePreset(preset: EffectPreset)

    /** [change] receives the clip as it is now and the playhead's moment of the source. */
    fun dragTransform(change: (Clip, Long) -> Clip)
    fun changeTransform(change: (Clip, Long) -> Clip)

    /** Moves the playhead to [offsetUs] after the start of the clip. */
    fun seekInClip(offsetUs: Long)
    fun chooseFilter(filter: ColorFilter)
    fun dragColor(color: ColorSpec)
    fun resetColor()

    /** Sets the colour sliders from a frame of the clip. */
    fun autoColor() {}

    /** Sets the colour sliders so the clip looks like the clip before it. */
    fun matchColor() {}
    fun importLut(uri: android.net.Uri)
    fun chooseMotion(motion: MotionSpec)
    fun dragMotion(motion: MotionSpec)
    fun chooseTransition(kind: TransitionKind)
    fun dragTransition(transition: TransitionSpec)
    fun applyToAll(tab: LookTab)
    fun gestureEnd()

    /** Stars or unstars one effect, filter or transition, named by a "kind:NAME" key. */
    fun toggleFavorite(key: String) {}
}

/** The key under which a look tile is kept in the favorites. */
fun favoriteKey(kind: String, name: String) = "$kind:$name"


/** Strength and moment at which the effect previews are drawn. */
private const val SAMPLE_INTENSITY = 85
private const val SAMPLE_SECONDS = 0.6f
private const val SAMPLE_PROGRESS = 0.55f

/**
 * Effects, filters, colour, movement and transitions of one clip of the video track.
 *
 * @param frame a frame of that clip, on which every preview is drawn.
 * @param playhead the playhead on the film. It is read only where a value that follows it is shown,
 * so that playing does not redraw the whole panel on every tick.
 */
@Composable
fun LookPanel(
    tab: LookTab,
    clip: Clip,
    isFirstClip: Boolean,
    frame: Bitmap?,
    thumbnailer: ShaderThumbnailer,
    playhead: () -> Long,
    presets: List<EffectPreset>,
    actions: LookActions,
    onTab: (LookTab) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    favorites: Set<String> = emptySet(),
    layer: Boolean = false,
) {
    androidx.compose.runtime.CompositionLocalProvider(LocalLayerLook provides layer) {
        LookBody(tab, clip, isFirstClip, frame, thumbnailer, playhead, presets, actions, onTab, onClose, modifier, favorites, layer)
    }
}

@Composable
private fun LookBody(
    requestedTab: LookTab,
    clip: Clip,
    isFirstClip: Boolean,
    frame: Bitmap?,
    thumbnailer: ShaderThumbnailer,
    playhead: () -> Long,
    presets: List<EffectPreset>,
    actions: LookActions,
    onTab: (LookTab) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
    favorites: Set<String>,
    layer: Boolean,
) {
    val tabs = if (layer) LayerTabs else LookTab.entries
    val tab = if (requestedTab in tabs) requestedTab else LookTab.EFFECTS
    Column(modifier.fillMaxSize().padding(horizontal = MpDimens.SpaceM)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MpTextTabs(
                options = tabs,
                selected = tab,
                label = {
                    stringResource(
                        when (it) {
                            LookTab.EFFECTS -> R.string.look_tab_effects
                            LookTab.FILTERS -> R.string.look_tab_filters
                            LookTab.COLOR -> R.string.look_tab_adjust
                            LookTab.MOTION -> R.string.look_tab_motion
                            LookTab.TRANSITION -> R.string.look_tab_transition
                        },
                    )
                },
                onSelect = onTab,
                tag = { "look-tab-${it.name}" },
                modifier = Modifier.weight(1f).testTag("look-tabs"),
            )
            MpIconButton(
                MpIcons.Close,
                stringResource(R.string.common_close),
                onClose,
                Modifier.testTag("panel-close"),
            )
        }
        val body = Modifier.weight(1f).fillMaxWidth()
        var focused by remember(clip.id) { mutableStateOf<VisualEffect?>(null) }
        var settings by rememberSaveable(clip.id) { mutableStateOf(false) }
        var byHand by rememberSaveable(clip.id) {
            mutableStateOf(clip.transform.isNotEmpty() || clip.transformKeys.isNotEmpty())
        }
        when (tab) {
            LookTab.EFFECTS -> if (settings) {
                EffectSettings(
                    clip = clip,
                    playhead = playhead,
                    selected = focused,
                    onSelect = { focused = it },
                    presets = presets,
                    actions = actions,
                    onBack = { settings = false },
                    modifier = body,
                )
            } else {
                Effects(
                    clip = clip,
                    playhead = playhead,
                    focused = focused,
                    onFocus = { focused = it },
                    hasPresets = presets.isNotEmpty(),
                    onSettings = { settings = true },
                    frame = frame,
                    thumbnailer = thumbnailer,
                    actions = actions,
                    favorites = favorites,
                    modifier = body,
                )
            }

            LookTab.FILTERS -> Filters(clip, frame, thumbnailer, actions, favorites, body)
            LookTab.COLOR -> Colors(clip, actions, body)
            LookTab.MOTION -> Column(body.verticalScroll(rememberScrollState())) {
                MpChoiceRow(
                    options = listOf(false, true),
                    selected = byHand,
                    label = { stringResource(if (it) R.string.motion_manual else R.string.motion_ready) },
                    onSelect = { byHand = it },
                    tag = { if (it) "motion-manual" else "motion-ready" },
                )
                if (byHand) {
                    TransformControls(clip, playhead, actions)
                } else {
                    MpMotionControls(
                        motion = clip.motion,
                        isText = false,
                        picture = frame,
                        onChoose = actions::chooseMotion,
                        onDrag = actions::dragMotion,
                        onDragEnd = actions::gestureEnd,
                    )
                }
                ApplyAll { actions.applyToAll(LookTab.MOTION) }
            }

            LookTab.TRANSITION -> Transitions(clip, isFirstClip, frame, thumbnailer, actions, favorites, body)
        }
    }
}

@Composable
private fun Effects(
    clip: Clip,
    playhead: () -> Long,
    focused: VisualEffect?,
    onFocus: (VisualEffect) -> Unit,
    hasPresets: Boolean,
    onSettings: () -> Unit,
    frame: Bitmap?,
    thumbnailer: ShaderThumbnailer,
    actions: LookActions,
    favorites: Set<String>,
    modifier: Modifier,
) {
    var category by rememberSaveable { mutableStateOf<EffectCategory?>(null) }
    var starredOnly by rememberSaveable { mutableStateOf(false) }
    val applied = clip.effects.associateBy { it.type }
    // The strength slider follows the effect last touched, or else the first one the clip has.
    val adjusting = focused?.let(applied::get) ?: clip.effects.firstOrNull()
    val shown = VisualEffect.entries
        .filter { category == null || it.category == category }
        .filter { !starredOnly || favoriteKey(KIND_EFFECT, it.name) in favorites }
        .sortedBy { it.category }

    ScrollingBody(modifier) { grid ->
        CategoryBar(starredOnly, { starredOnly = it }) {
            MpChoiceRow(
                options = listOf<EffectCategory?>(null) + EffectCategory.entries,
                selected = category,
                label = { stringResource(it?.labelRes ?: R.string.fx_cat_all) },
                onSelect = { category = it },
            )
        }
        if (starredOnly && shown.isEmpty()) Hint(stringResource(R.string.look_favorites_empty))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(76.dp),
            modifier = grid.fillMaxWidth().testTag("effect-grid"),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
        ) {
            items(shown, key = { it.name }) { effect ->
                val isApplied = effect in applied
                val picture = preview(frame, thumbnailer, effect) { width, height ->
                    val sample = ClipEffect(effect, intensity = SAMPLE_INTENSITY)
                    val uniforms = ShaderUniforms.effect(sample, width, height, SAMPLE_SECONDS)
                    listOf(ThumbnailPass(Shaders.effect(effect), uniforms))
                }
                val key = favoriteKey(KIND_EFFECT, effect.name)
                Tile(
                    tag = "effect-${effect.name}",
                    name = stringResource(effect.labelRes),
                    picture = picture,
                    selected = isApplied,
                    focused = adjusting?.type == effect,
                    favorite = key in favorites,
                    onLongClick = { actions.toggleFavorite(key) },
                    onClick = {
                        when {
                            !isApplied -> {
                                onFocus(effect)
                                actions.toggleEffect(effect)
                            }
                            // A first tap on an effect already there only brings up its strength.
                            adjusting?.type != effect -> onFocus(effect)
                            else -> actions.toggleEffect(effect)
                        }
                    },
                )
            }
        }
        if (adjusting == null) {
            Hint(stringResource(R.string.look_effect_hint))
            // Presets can be applied to a clip that has no effect yet.
            if (hasPresets) SettingsButton(onSettings)
        } else {
            // Redrawn only when the strength itself changes, not on every tick of the playhead.
            val strength by remember(clip, adjusting.type, playhead) {
                derivedStateOf {
                    adjusting.valueAt(EffectValue.STRENGTH, clip.sourceTime(playhead())).roundToInt()
                }
            }
            MpLabeledSlider(
                label = stringResource(R.string.look_intensity, stringResource(adjusting.type.labelRes)),
                value = strength,
                range = EffectValue.STRENGTH.range,
                onChange = { actions.dragEffect(adjusting.type, it) },
                onChangeFinished = actions::gestureEnd,
                valueText = "$strength%",
            )
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                SettingsButton {
                    onFocus(adjusting.type)
                    onSettings()
                }
                ApplyAll { actions.applyToAll(LookTab.EFFECTS) }
                MpIconAction(
                    MpIcons.Trash,
                    stringResource(R.string.look_clear),
                    actions::clearEffects,
                    Modifier.testTag("look-clear"),
                )
            }
        }
    }
}

@Composable
private fun Filters(
    clip: Clip,
    frame: Bitmap?,
    thumbnailer: ShaderThumbnailer,
    actions: LookActions,
    favorites: Set<String>,
    modifier: Modifier,
) {
    val color = clip.color
    var category by rememberSaveable { mutableStateOf<FilterCategory?>(null) }
    var starredOnly by rememberSaveable { mutableStateOf(false) }
    // "None" stays first in every category, so that a filter can always be taken off.
    val shown = remember(category, starredOnly, favorites) {
        listOf(ColorFilter.NONE) + ColorFilter.entries
            .filter { it != ColorFilter.NONE && (category == null || it.category == category) }
            .filter { !starredOnly || favoriteKey(KIND_FILTER, it.name) in favorites }
            .sortedBy { it.category }
    }
    ScrollingBody(modifier) { grid ->
        CategoryBar(starredOnly, { starredOnly = it }) {
            MpChoiceRow(
                options = listOf<FilterCategory?>(null) + FilterCategory.entries,
                selected = category,
                label = { stringResource(it?.labelRes ?: R.string.fx_cat_all) },
                onSelect = { category = it },
                tag = { "filter-cat-${it?.name ?: "ALL"}" },
            )
        }
        if (starredOnly && shown.size == 1) Hint(stringResource(R.string.look_favorites_empty))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(76.dp),
            modifier = grid.fillMaxWidth().testTag("filter-grid"),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
        ) {
            items(shown, key = { it.name }) { filter ->
                val picture = preview(frame, thumbnailer, filter) { width, height ->
                    if (filter == ColorFilter.NONE) {
                        emptyList()
                    } else {
                        val uniforms = ShaderUniforms.color(ColorGrade.uniforms(ColorSpec(filter)), width, height)
                        listOf(ThumbnailPass(Shaders.color, uniforms))
                    }
                }
                val key = favoriteKey(KIND_FILTER, filter.name)
                Tile(
                    tag = "filter-${filter.name}",
                    name = stringResource(filter.labelRes),
                    picture = picture,
                    selected = color.filter == filter,
                    focused = color.filter == filter,
                    favorite = key in favorites,
                    onLongClick = if (filter == ColorFilter.NONE) null else ({ actions.toggleFavorite(key) }),
                    onClick = { actions.chooseFilter(filter) },
                )
            }
        }
        if (color.filter != ColorFilter.NONE) {
            MpLabeledSlider(
                label = stringResource(R.string.look_filter_strength),
                value = color.filterPercent,
                range = 0..100,
                onChange = { actions.dragColor(color.copy(filterPercent = it)) },
                onChangeFinished = actions::gestureEnd,
                valueText = "${color.filterPercent}%",
            )
        }
        ApplyAll { actions.applyToAll(LookTab.FILTERS) }
    }
}

@Composable
private fun Colors(clip: Clip, actions: LookActions, modifier: Modifier) {
    val color = clip.color
    Column(modifier.verticalScroll(rememberScrollState())) {
        ColorAdjustment.entries.forEach { adjustment ->
            MpLabeledSlider(
                label = stringResource(adjustment.labelRes),
                value = color.value(adjustment),
                range = -100..100,
                onChange = { actions.dragColor(color.with(adjustment, it)) },
                onChangeFinished = actions::gestureEnd,
                resetTo = 0,
            )
        }
        Row {
            ApplyAll { actions.applyToAll(LookTab.COLOR) }
            if (!LocalLayerLook.current) MpIconAction(
                MpIcons.AutoColor,
                stringResource(R.string.look_auto_color),
                actions::autoColor,
                Modifier.testTag("look-auto-color"),
            )
            if (!LocalLayerLook.current) MpIconAction(
                MpIcons.MatchColor,
                stringResource(R.string.look_match_color),
                actions::matchColor,
                Modifier.testTag("look-match-color"),
            )
            MpIconAction(
                MpIcons.Reset,
                stringResource(R.string.look_reset_colors),
                actions::resetColor,
                Modifier.testTag("look-reset-colors"),
                enabled = color.adjustments.isNotEmpty() || !color.hsl.isNeutral,
            )
        }
        // Colour tables are made per clip, so an adjustment layer keeps to the sliders above.
        if (!LocalLayerLook.current) {
            HslSection(color, actions)
            CurvesSection(color, actions)
        }
    }
}

@Composable
private fun Transitions(
    clip: Clip,
    isFirstClip: Boolean,
    frame: Bitmap?,
    thumbnailer: ShaderThumbnailer,
    actions: LookActions,
    favorites: Set<String>,
    modifier: Modifier,
) {
    val transition = clip.transition
    var category by rememberSaveable { mutableStateOf<TransitionCategory?>(null) }
    var starredOnly by rememberSaveable { mutableStateOf(false) }
    // "None" stays first in every category, so that a change can always be taken off.
    val shown = remember(category, starredOnly, favorites) {
        listOf(TransitionKind.NONE) + TransitionKind.entries
            .filter { it != TransitionKind.NONE && (category == null || it.category == category) }
            .filter { !starredOnly || favoriteKey(KIND_TRANSITION, it.name) in favorites }
            .sortedBy { it.category }
    }
    // A mixing change needs a picture to leave from: the same frame, turned violet.
    val leaving = remember(frame) { frame?.let(::violet) }
    ScrollingBody(modifier) { grid ->
        if (isFirstClip) {
            Hint(stringResource(R.string.look_first_clip))
            return@ScrollingBody
        }
        CategoryBar(starredOnly, { starredOnly = it }) {
            MpChoiceRow(
                options = listOf<TransitionCategory?>(null) + TransitionCategory.entries,
                selected = category,
                label = { stringResource(it?.labelRes ?: R.string.fx_cat_all) },
                onSelect = { category = it },
                tag = { "transition-cat-${it?.name ?: "ALL"}" },
            )
        }
        if (starredOnly && shown.size == 1) Hint(stringResource(R.string.look_favorites_empty))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(76.dp),
            modifier = grid.fillMaxWidth().testTag("transition-grid"),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
        ) {
            items(shown, key = { it.name }) { kind ->
                val picture = preview(frame, thumbnailer, kind) { width, height ->
                    if (kind == TransitionKind.NONE) {
                        emptyList()
                    } else if (kind.mixes) {
                        val uniforms = ShaderUniforms.mix(SAMPLE_PROGRESS, width, height)
                        listOf(ThumbnailPass(Shaders.transition(kind), uniforms, leaving))
                    } else {
                        val moment = TransitionMoment(kind, SAMPLE_PROGRESS, 1)
                        val uniforms = ShaderUniforms.transition(moment, width, height, SAMPLE_SECONDS)
                        listOf(ThumbnailPass(Shaders.transition(kind), uniforms))
                    }
                }
                val key = favoriteKey(KIND_TRANSITION, kind.name)
                Tile(
                    tag = "transition-${kind.name}",
                    name = stringResource(kind.labelRes),
                    picture = picture,
                    selected = transition.kind == kind,
                    focused = transition.kind == kind,
                    favorite = key in favorites,
                    onLongClick = if (kind == TransitionKind.NONE) null else ({ actions.toggleFavorite(key) }),
                    onClick = { actions.chooseTransition(kind) },
                )
            }
        }
        if (transition.kind != TransitionKind.NONE) {
            MpDurationSlider(
                stringResource(R.string.look_transition_duration),
                transition.durationUs,
                MIN_TRANSITION_US..MAX_TRANSITION_US,
                { actions.dragTransition(transition.copy(durationUs = it)) },
                actions::gestureEnd,
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            ApplyAll { actions.applyToAll(LookTab.TRANSITION) }
            Hint(stringResource(R.string.look_transition_note))
        }
    }
}

/** [source] in violet tones, to stand for the other clip in a preview. */
private fun violet(source: Bitmap): Bitmap {
    val soft = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
    val grey = ColorMatrix().apply { setSaturation(0f) }
    grey.postConcat(
        ColorMatrix(
            floatArrayOf(
                0.55f, 0f, 0f, 0f, 60f,
                0f, 0.4f, 0f, 0f, 20f,
                0f, 0f, 0.8f, 0f, 110f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    val result = Bitmap.createBitmap(soft.width, soft.height, Bitmap.Config.ARGB_8888)
    Canvas(result).drawBitmap(soft, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(grey) })
    return result
}

/** [frame] as [passes] would draw it; the frame itself until that is ready. */
@Composable
private fun preview(
    frame: Bitmap?,
    thumbnailer: ShaderThumbnailer,
    key: Any,
    passes: (width: Int, height: Int) -> List<ThumbnailPass>,
): Bitmap? {
    val drawn by produceState<Bitmap?>(null, frame, key) {
        value = frame?.let { source ->
            val wanted = passes(source.width, source.height)
            if (wanted.isEmpty()) source else thumbnailer.render(source, wanted)
        }
    }
    return drawn ?: frame
}

@Composable
private fun Tile(
    tag: String,
    name: String,
    picture: Bitmap?,
    selected: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
    favorite: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val applied = stringResource(R.string.look_effect_applied)
    val haptics = LocalHapticFeedback.current
    Column(
        Modifier
            .width(76.dp)
            .clip(MaterialTheme.shapes.small)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick?.let { toggle ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        toggle()
                    }
                },
            )
            .testTag(tag)
            .semantics(mergeDescendants = true) {
                contentDescription = name
                this.selected = selected
                if (selected) stateDescription = applied
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(width = 76.dp, height = 56.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MpColors.SurfaceHigh)
                .border(
                    if (focused) 3.dp else 1.dp,
                    if (selected) MpColors.VioletLight else MpColors.Outline,
                    MaterialTheme.shapes.small,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (picture != null) {
                Image(
                    picture.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (selected) 3.dp else 1.dp),
                )
            }
            if (favorite) {
                Icon(
                    MpIcons.StarFull,
                    contentDescription = null,
                    tint = MpColors.Warning,
                    modifier = Modifier.align(Alignment.TopStart).padding(3.dp).size(14.dp).testTag("$tag-favorite"),
                )
            }
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .size(18.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(MpColors.Violet),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        MpIcons.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                    )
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
        )
    }
}

private const val KIND_EFFECT = "effect"
private const val KIND_FILTER = "filter"
private const val KIND_TRANSITION = "transition"

/** A star that shows only the favorites, then the category choices. */
@Composable
private fun CategoryBar(starredOnly: Boolean, onStarredOnly: (Boolean) -> Unit, categories: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MpIconButton(
            if (starredOnly) MpIcons.StarFull else MpIcons.Star,
            stringResource(R.string.look_favorites),
            { onStarredOnly(!starredOnly) },
            Modifier.testTag("look-favorites"),
            tint = if (starredOnly) MpColors.Warning else MpColors.Muted,
        )
        Box(Modifier.weight(1f)) { categories() }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MpColors.Muted,
        modifier = Modifier.padding(vertical = MpDimens.SpaceS),
    )
}

@Composable
private fun SettingsButton(onClick: () -> Unit) {
    MpIconAction(
        MpIcons.Settings,
        stringResource(R.string.look_effect_settings),
        onClick,
        Modifier.testTag("effect-settings"),
    )
}

@Composable
private fun ApplyAll(onClick: () -> Unit) {
    // An adjustment layer already covers every clip under it.
    if (LocalLayerLook.current) return
    MpIconAction(
        MpIcons.ApplyAll,
        stringResource(R.string.look_apply_all),
        onClick,
        Modifier.testTag("look-apply-all"),
    )
}

/** Space kept under and over a grid of looks for its categories, strength and buttons. */
private val GRID_RESERVED = 190.dp

/** A grid of looks always shows at least two rows; with less room the whole tab scrolls. */
private val MIN_GRID = 214.dp

/**
 * A tab with a grid of looks: the grid takes the room left by the controls around it, and never
 * less than [MIN_GRID]; on a short screen the tab scrolls to bring the controls under it into view.
 */
@Composable
private fun ScrollingBody(modifier: Modifier, content: @Composable ColumnScope.(grid: Modifier) -> Unit) {
    BoxWithConstraints(modifier) {
        val room = if (maxHeight == Dp.Infinity) MIN_GRID * 2 else maxHeight - GRID_RESERVED
        val grid = Modifier.height(maxOf(MIN_GRID, room))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { content(grid) }
    }
}
