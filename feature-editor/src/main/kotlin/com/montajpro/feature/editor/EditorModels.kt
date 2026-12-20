package com.montajpro.feature.editor

import com.montajpro.core.domain.PreviewQuality
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.export.Resolution
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType
import com.montajpro.feature.effects.LookTab
import com.montajpro.feature.football.StudioPage
import com.montajpro.feature.text.TextTab

/** Where media chosen in the picker should go. */
sealed interface PickTarget {
    data object Main : PickTarget
    data class Audio(val type: TrackType) : PickTarget
    data class Replace(val clipId: String, val audioOnly: Boolean) : PickTarget
    data object Overlay : PickTarget

    /** A video whose chosen part goes into the film at the playhead (three-point editing). */
    data object Range : PickTarget

    /** A video that takes the place of [clipId] and is sped up or slowed down to last as long. */
    data class Fit(val clipId: String) : PickTarget

    /** Two to four videos of the same moment, to line up by sound and switch between. */
    data object Multicam : PickTarget

    /** A sound recorded with the video [clipId], such as an outside microphone, to line up with it. */
    data class MicSync(val clipId: String) : PickTarget
}

/** Lining cameras or a microphone up by sound. [lined] is how sure each match is, 0..1. */
data class SyncState(
    val working: Boolean = false,
    val lined: List<Float> = emptyList(),
    val problem: Int? = null,
)

enum class EditorPanel { NONE, TEXT, VOLUME, SPEED, PROJECT, LOOK, GRAPHIC, CAPTIONS, RECORD, BEAT, MATTE, PIN, HISTORY, LABEL, PASTE, OVERLAY, BRAND, COVER, AI, CAMERA, NOTES, SOUNDS, CHECKS, LIBRARY, CROWD, TIMELINE_TOOLS, CLIP_CUT, MIXER, LEVELS, GRAPH, SCOPES, MULTICAM, VERSIONS }

/** The caption being written or edited; [clipId] is null until it has been added. */
data class TextDraft(
    val clipId: String?,
    val text: String,
    val style: TextStyleSpec,
    val motion: MotionSpec = MotionSpec(),
    /** A caption holding Quran text, whose words cannot be edited. */
    val scripture: Boolean = false,
)

sealed interface EditorMessage {
    data class Rejected(val reason: RejectReason) : EditorMessage
    data class SubtitlesImported(val count: Int) : EditorMessage
    data object SubtitlesExported : EditorMessage
    data object SubtitlesFailed : EditorMessage
    data object NoCaptions : EditorMessage
    data class Unsupported(val names: String) : EditorMessage
    data object SaveFailed : EditorMessage
    data object NothingToSplit : EditorMessage
    data object NoClipForLook : EditorMessage
    data class AppliedToAll(val captions: Boolean) : EditorMessage
    data class GraphicsAdded(val count: Int) : EditorMessage
    data object GraphicsNeedVideo : EditorMessage

    /** A plain note given by its string resource, with optional arguments. */
    data class Note(val res: Int, val args: List<Any> = emptyList()) : EditorMessage
}

enum class LoadError { NOT_FOUND, CORRUPT }

data class EditorUiState(
    val loading: Boolean = true,
    val loadError: LoadError? = null,
    val project: Project? = null,
    val selectedClipId: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val panel: EditorPanel = EditorPanel.NONE,
    /** Non-null while the media picker is open over the editor. */
    val pickTarget: PickTarget? = null,
    val textDraft: TextDraft? = null,
    val textTab: TextTab = TextTab.TEXT,
    /** The part of the look panel being used, while [panel] is [EditorPanel.LOOK]. */
    val lookTab: LookTab = LookTab.EFFECTS,
    val message: EditorMessage? = null,
    val missingMedia: List<String> = emptyList(),
    val unsaved: Boolean = false,
    val rippleEdit: Boolean = false,
    val snapping: Boolean = true,
    val exportResolution: Resolution = Resolution.P1080,
    /** Non-null while the football studio is open over the editor. */
    val studio: StudioPage? = null,
    /** Rises with every undo and redo, so that text boxes take the restored words. */
    val revision: Int = 0,
    /** Shorter side, in pixels, of the preview's frame. */
    val previewShortSide: Int = PreviewQuality.BALANCED.shortSide,
    /** Shows where the apps' buttons and captions cover the picture. */
    val safeZones: Boolean = false,
    /** Starred effects, filters and transitions. */
    val favorites: Set<String> = emptySet(),
    /** The channel's saved logo, font and colours. */
    val brand: com.montajpro.core.engine.BrandKit = com.montajpro.core.engine.BrandKit(),
    /** Tools whose first-use tip was already shown. */
    val seenTips: Set<String>? = null,
    /** True once a clip's look has been copied and can be pasted on others. */
    val hasCopiedLook: Boolean = false,
    /** True while the box that asks for a time to go to is open. */
    val goToOpen: Boolean = false,
    /** The camera with the scrolling script is open. */
    val cameraOpen: Boolean = false,
    /** The user asked to record the phone's screen; the screen asks Android for leave. */
    val screenRequest: Boolean = false,
    /** Long work on the selected clip, such as turning it backwards, from 0 to 100. */
    val busyPercent: Int? = null,
    /** A short stretch of the film made at the export quality, waiting to be watched. */
    val finalPreview: String? = null,
    /** A video picked for three-point editing, waiting for its part to be chosen. */
    val rangeSource: com.montajpro.core.model.MediaRef? = null,
)

/** What the checks before export found. */
data class ChecksState(
    val items: List<com.montajpro.core.checks.CheckItem> = emptyList(),
    val loudness: com.montajpro.core.checks.LoudnessEstimate? = null,
    val measuring: Boolean = false,
    val measured: Boolean = false,
)

/** The moments the stands answer, while the stands panel is open. */
data class CrowdState(
    val moments: List<com.montajpro.core.audio.MarkedMoment> = emptyList(),
    /** Set while the clip is read, from 0 to 100. */
    val detectingPercent: Int? = null,
    val withBed: Boolean = true,
    val playingId: String? = null,
)
