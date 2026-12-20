package com.montajpro.feature.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MAIN_TRACK_ID
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.Track
import com.montajpro.core.model.TrackType
import com.montajpro.feature.effects.LookTab
import com.montajpro.feature.football.StudioPage
import com.montajpro.feature.text.TextTab
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpToolButton
import com.montajpro.ui.R

private class Tool(
    val id: String,
    val icon: ImageVector,
    val label: Int,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val action: () -> Unit,
)

/** The bottom toolbar. It only offers what applies to the current selection. */
@Composable
fun EditorToolbar(
    selection: Pair<Track, Clip>?,
    viewModel: EditorViewModel,
    /** Opens the tactics studio, on one of its elements when an id is given. */
    onTactics: (elementId: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tools = if (selection == null) {
        projectTools(viewModel, onTactics)
    } else {
        clipTools(selection.first, selection.second, viewModel, onTactics)
    }
    Surface(color = MpColors.Surface, modifier = modifier.fillMaxWidth()) {
        // A new scroll position for each kind of selection, starting at the first tool.
        key(selection?.first?.type) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceXs)) {
                tools.forEach { tool ->
                    MpToolButton(
                        icon = tool.icon,
                        label = stringResource(tool.label),
                        onClick = tool.action,
                        enabled = tool.enabled,
                        selected = tool.selected,
                        modifier = Modifier.testTag("tool-${tool.id}"),
                    )
                }
            }
        }
    }
}

private fun projectTools(vm: EditorViewModel, onTactics: (String?) -> Unit): List<Tool> = listOf(
    Tool("add", MpIcons.Plus, R.string.tool_add) { vm.openPicker(PickTarget.Main) },
    Tool("my-clips", MpIcons.StarFull, R.string.tool_my_clips) { vm.openPanel(EditorPanel.LIBRARY) },
    Tool("tactics", MpIcons.Tactics, R.string.tool_tactics) { onTactics(null) },
    Tool("football", MpIcons.Ball, R.string.tool_football) { vm.showStudio(StudioPage.BROWSE) },
    Tool("text", MpIcons.Text, R.string.tool_text) { vm.newText() },
    Tool("auto-captions", MpIcons.Text, R.string.tool_auto_captions) { vm.openPanel(EditorPanel.CAPTIONS) },
    Tool("ai", MpIcons.Ai, R.string.tool_ai) { vm.openPanel(EditorPanel.AI) },
    Tool("auto-camera", MpIcons.Camera, R.string.tool_camera) { vm.openPanel(EditorPanel.CAMERA) },
    Tool("effects", MpIcons.Effects, R.string.tool_effects) { vm.openLook(LookTab.EFFECTS) },
    Tool("filters", MpIcons.Filters, R.string.tool_filters) { vm.openLook(LookTab.FILTERS) },
    Tool("motion", MpIcons.Motion, R.string.tool_motion) { vm.openLook(LookTab.MOTION) },
    Tool("overlay", MpIcons.Pip, R.string.tool_overlay) { vm.openPicker(PickTarget.Overlay) },
    Tool("adjust-layer", MpIcons.Adjust, R.string.tool_adjust_layer) { vm.addAdjustment() },
    Tool("music", MpIcons.Music, R.string.tool_music) { vm.openPicker(PickTarget.Audio(TrackType.MUSIC)) },
    Tool("beat-sync", MpIcons.Music, R.string.tool_beat) { vm.openPanel(EditorPanel.BEAT) },
    Tool("sfx", MpIcons.Sfx, R.string.tool_sfx) { vm.openPicker(PickTarget.Audio(TrackType.SFX)) },
    Tool("mixer", MpIcons.Volume, R.string.tool_mixer) { vm.openPanel(EditorPanel.MIXER) },
    Tool("scopes", MpIcons.Scope, R.string.tool_scopes) { vm.openPanel(EditorPanel.SCOPES) },
    Tool("multicam", MpIcons.Video, R.string.tool_multicam) { vm.openPanel(EditorPanel.MULTICAM) },
    Tool("versions", MpIcons.History, R.string.tool_versions) { vm.openPanel(EditorPanel.VERSIONS) },
    Tool("stadium-sounds", MpIcons.Ball, R.string.tool_stadium_sounds) { vm.openPanel(EditorPanel.SOUNDS) },
    Tool("stands", MpIcons.Team, R.string.tool_crowd) { vm.openPanel(EditorPanel.CROWD) },
    Tool("voice", MpIcons.Mic, R.string.tool_voice) { vm.openPicker(PickTarget.Audio(TrackType.VOICE)) },
    Tool("record", MpIcons.Mic, R.string.tool_record) { vm.openPanel(EditorPanel.RECORD) },
    Tool("camera-record", MpIcons.Camera, R.string.tool_film) { vm.openCamera() },
    Tool("screen-record", MpIcons.Fullscreen, R.string.tool_screen_record) { vm.requestScreenRecording() },
    Tool("split", MpIcons.Split, R.string.tool_split) { vm.split() },
    Tool("timeline-tools", MpIcons.Guides, R.string.tool_timeline_tools) { vm.openPanel(EditorPanel.TIMELINE_TOOLS) },
    Tool("marker", MpIcons.Bookmark, R.string.tool_marker) { vm.toggleMarker() },
    Tool("insert-range", MpIcons.Scenes, R.string.tool_insert_range) { vm.openPicker(PickTarget.Range) },
    Tool("notes", MpIcons.Book, R.string.tool_notes) { vm.openPanel(EditorPanel.NOTES) },
    Tool("aspect", MpIcons.Aspect, R.string.tool_aspect) { vm.openPanel(EditorPanel.PROJECT) },
    Tool("goto", MpIcons.Clock, R.string.tool_goto) { vm.openGoTo() },
    Tool("history", MpIcons.History, R.string.tool_history) { vm.openPanel(EditorPanel.HISTORY) },
    Tool("save-frame", MpIcons.Image, R.string.tool_save_frame) { vm.saveFrame() },
    Tool("cover", MpIcons.Cover, R.string.tool_cover) { vm.openCover() },
    Tool("brand", MpIcons.Brand, R.string.tool_brand) { vm.openPanel(EditorPanel.BRAND) },
    Tool("smooth-cuts", MpIcons.Wave, R.string.tool_smooth_cuts) { vm.smoothCuts() },
    Tool("checks", MpIcons.Check, R.string.tool_checks) { vm.openPanel(EditorPanel.CHECKS) },
    Tool("safe-zones", MpIcons.SafeArea, R.string.tool_safe_zones, selected = vm.state.value.safeZones) { vm.toggleSafeZones() },
)

private fun clipTools(
    track: Track,
    clip: Clip,
    vm: EditorViewModel,
    onTactics: (String?) -> Unit,
): List<Tool> {
    val free = !track.locked
    val common = listOf(
        Tool("split", MpIcons.Split, R.string.tool_split, free) { vm.split() },
        Tool("trim-start", MpIcons.TrimStart, R.string.tool_trim_start, free) { vm.trimStartToPlayhead() },
        Tool("trim-end", MpIcons.TrimEnd, R.string.tool_trim_end, free) { vm.trimEndToPlayhead() },
        Tool("delete", MpIcons.Trash, R.string.tool_delete, free) { vm.delete() },
        Tool("duplicate", MpIcons.Duplicate, R.string.tool_duplicate, free) { vm.duplicate() },
    )
    val deselect = Tool("deselect", MpIcons.Close, R.string.tool_deselect) { vm.onSelect(null) }
    val specific = when {
        track.id == MAIN_TRACK_ID -> {
            val index = track.clips.indexOfFirst { it.id == clip.id }
            listOf(
                Tool("effects", MpIcons.Effects, R.string.tool_effects, free) { vm.openLook(LookTab.EFFECTS) },
                Tool("filters", MpIcons.Filters, R.string.tool_filters, free) { vm.openLook(LookTab.FILTERS) },
                Tool("adjust", MpIcons.Adjust, R.string.tool_adjust, free) { vm.openLook(LookTab.COLOR) },
                Tool("motion", MpIcons.Motion, R.string.tool_motion, free) { vm.openLook(LookTab.MOTION) },
                Tool("graph", MpIcons.Curve, R.string.tool_graph, free) { vm.openPanel(EditorPanel.GRAPH) },
                Tool("transition", MpIcons.Transition, R.string.tool_transition, free && index > 0) {
                    vm.openLook(LookTab.TRANSITION)
                },
            ) + common + listOf(
                Tool("clip-cut", MpIcons.Ripple, R.string.tool_clip_cut, free && clip.media?.kind == MediaKind.VIDEO) {
                    vm.openPanel(EditorPanel.CLIP_CUT)
                },
                Tool("earlier", MpIcons.Earlier, R.string.tool_earlier, free && index > 0) { vm.shift(-1) },
                Tool("later", MpIcons.Later, R.string.tool_later, free && index < track.clips.lastIndex) {
                    vm.shift(1)
                },
                Tool("replace", MpIcons.Replace, R.string.tool_replace, free) {
                    vm.openPicker(PickTarget.Replace(clip.id, audioOnly = false))
                },
                Tool("to-library", MpIcons.Star, R.string.tool_to_library, clip.media != null) { vm.saveToLibrary() },
                Tool("volume", MpIcons.Volume, R.string.tool_volume, free && clip.media?.hasAudio == true) {
                    vm.openPanel(EditorPanel.VOLUME)
                },
                Tool("levels", MpIcons.Wave, R.string.tool_levels, free && clip.media?.hasAudio == true && clip.media?.kind == MediaKind.VIDEO) {
                    vm.openPanel(EditorPanel.LEVELS)
                },
                Tool("speed", MpIcons.Speed, R.string.tool_speed, free && clip.media?.kind == MediaKind.VIDEO) {
                    vm.openPanel(EditorPanel.SPEED)
                },
                Tool("freeze", MpIcons.Freeze, R.string.tool_freeze, free && clip.media?.kind == MediaKind.VIDEO) {
                    vm.freezeFrame()
                },
                Tool("offside-freeze", MpIcons.OffsideFreeze, R.string.tool_offside_freeze, free && clip.media?.kind == MediaKind.VIDEO) {
                    vm.offsideOnFreeze { id -> onTactics(id) }
                },
                Tool("reverse", MpIcons.Reverse, R.string.tool_reverse, free && clip.media?.kind == MediaKind.VIDEO) {
                    vm.reverse(boomerang = false)
                },
                Tool("boomerang", MpIcons.Boomerang, R.string.tool_boomerang, free && clip.media?.kind == MediaKind.VIDEO) {
                    vm.reverse(boomerang = true)
                },
                Tool("compound", MpIcons.Layers, R.string.tool_compound, free && index < track.clips.lastIndex) {
                    vm.compoundWithNext()
                },
                Tool("scenes", MpIcons.Scenes, R.string.tool_scenes, free && clip.media?.kind == MediaKind.VIDEO) {
                    vm.splitScenes()
                },
                Tool("matte", MpIcons.Mask, R.string.tool_matte, free, clip.matte.isActive) {
                    vm.openPanel(EditorPanel.MATTE)
                },
                Tool("rotate", MpIcons.Rotate, R.string.tool_rotate, free) { vm.rotate() },
                Tool("mirror", MpIcons.Mirror, R.string.tool_mirror, free) { vm.mirror() },
                Tool("fill", MpIcons.Fullscreen, R.string.tool_fill, free, clip.fillFrame) { vm.toggleFill() },
                Tool("copy-look", MpIcons.CopyStyle, R.string.tool_copy_look, free) { vm.copyLook() },
                Tool("paste-look", MpIcons.PasteStyle, R.string.tool_paste_look, free && vm.state.value.hasCopiedLook) {
                    vm.openPanel(EditorPanel.PASTE)
                },
                Tool(
                    "detach-audio",
                    MpIcons.Unlink,
                    R.string.tool_detach_audio,
                    free && clip.media?.kind == MediaKind.VIDEO && clip.media?.hasAudio == true && clip.volumePercent > 0,
                ) { vm.detachAudio() },
                Tool("label", MpIcons.Tag, R.string.tool_label, free, clip.label != 0) { vm.openPanel(EditorPanel.LABEL) },
            )
        }

        track.type == TrackType.GRAPHIC -> listOf(
            Tool("edit-graphic", MpIcons.Adjust, R.string.tool_graphic_edit, free) { vm.editSelectedGraphic() },
            Tool("follow", MpIcons.Locate, R.string.tool_follow, free, clip.pin.isNotEmpty()) { vm.openPanel(EditorPanel.PIN) },
            Tool("match", MpIcons.Settings, R.string.tool_graphic_match) { vm.showStudio(StudioPage.MATCH) },
            Tool("football", MpIcons.Ball, R.string.tool_football) { vm.showStudio(StudioPage.BROWSE) },
            Tool("trim-start", MpIcons.TrimStart, R.string.tool_trim_start, free) { vm.trimStartToPlayhead() },
            Tool("trim-end", MpIcons.TrimEnd, R.string.tool_trim_end, free) { vm.trimEndToPlayhead() },
            Tool("delete", MpIcons.Trash, R.string.tool_delete, free) { vm.delete() },
            Tool("duplicate", MpIcons.Duplicate, R.string.tool_duplicate, free) { vm.duplicate() },
        )

        track.type == TrackType.OVERLAY -> listOf(
            Tool("place", MpIcons.Motion, R.string.tool_overlay_place, free) { vm.openPanel(EditorPanel.OVERLAY) },
            Tool("graph", MpIcons.Curve, R.string.tool_graph, free) { vm.openPanel(EditorPanel.GRAPH) },
            Tool("split-screen", MpIcons.SplitScreen, R.string.tool_split_screen, free) { vm.splitScreen() },
            Tool("grid-screen", MpIcons.Grid, R.string.tool_grid_screen, free) { vm.gridScreen() },
            Tool("corner", MpIcons.Pip, R.string.overlay_corner, free) { vm.overlayToCorner() },
            Tool("layer-matte", MpIcons.Mask, R.string.tool_layer_matte, free, clip.matte.isActive) {
                vm.openPanel(EditorPanel.MATTE)
            },
            Tool("to-library", MpIcons.Star, R.string.tool_to_library, clip.media != null) { vm.saveToLibrary() },
            Tool("rotate", MpIcons.Rotate, R.string.tool_rotate, free) { vm.rotate() },
            Tool("mirror", MpIcons.Mirror, R.string.tool_mirror, free) { vm.mirror() },
        ) + common

        track.type == TrackType.ADJUST -> listOf(
            Tool("layer-effects", MpIcons.Effects, R.string.tool_effects, free) { vm.openLook(LookTab.EFFECTS) },
            Tool("layer-filters", MpIcons.Filters, R.string.tool_filters, free) { vm.openLook(LookTab.FILTERS) },
            Tool("layer-adjust", MpIcons.Adjust, R.string.tool_adjust, free) { vm.openLook(LookTab.COLOR) },
        ) + common

        track.type == TrackType.TACTIC -> listOf(
            Tool("edit-tactic", MpIcons.Tactics, R.string.tool_tactics_edit) { onTactics(clip.id) },
        ) + common

        track.type == TrackType.TEXT -> listOf(
            Tool("edit-text", MpIcons.Text, R.string.tool_edit, free) { vm.editSelectedText() },
            Tool("motion", MpIcons.Motion, R.string.tool_motion, free) { vm.editSelectedText(TextTab.MOTION) },
            Tool("typewriter", MpIcons.Pen, R.string.tool_typewriter, free && clip.verse == null) { vm.typewriter() },
            Tool("follow", MpIcons.Locate, R.string.tool_follow, free, clip.pin.isNotEmpty()) { vm.openPanel(EditorPanel.PIN) },
        ) + common

        else -> listOf(
            Tool("volume", MpIcons.Volume, R.string.tool_volume, free) { vm.openPanel(EditorPanel.VOLUME) },
            Tool("levels", MpIcons.Wave, R.string.tool_levels, free && clip.media != null) { vm.openPanel(EditorPanel.LEVELS) },
        ) +
            common +
            Tool("replace", MpIcons.Replace, R.string.tool_replace, free) {
                vm.openPicker(PickTarget.Replace(clip.id, audioOnly = true))
            }
    }
    return listOf(deselect) + specific
}
