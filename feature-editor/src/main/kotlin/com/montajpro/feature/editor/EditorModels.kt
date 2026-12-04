package com.montajpro.feature.editor

import com.montajpro.core.domain.PreviewQuality
import com.montajpro.core.engine.RejectReason
import com.montajpro.core.export.Resolution
import com.montajpro.core.model.Project
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.TrackType

/** Where media chosen in the picker should go. */
sealed interface PickTarget {
    data object Main : PickTarget
    data class Audio(val type: TrackType) : PickTarget
    data class Replace(val clipId: String, val audioOnly: Boolean) : PickTarget
}

enum class EditorPanel { NONE, TEXT, VOLUME, PROJECT }

/** The caption being written or edited; [clipId] is null until it has been added. */
data class TextDraft(val clipId: String?, val text: String, val style: TextStyleSpec)

sealed interface EditorMessage {
    data class Rejected(val reason: RejectReason) : EditorMessage
    data class SubtitlesImported(val count: Int) : EditorMessage
    data object SubtitlesExported : EditorMessage
    data object SubtitlesFailed : EditorMessage
    data object NoCaptions : EditorMessage
    data class Unsupported(val names: String) : EditorMessage
    data object SaveFailed : EditorMessage
    data object NothingToSplit : EditorMessage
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
    val message: EditorMessage? = null,
    val missingMedia: List<String> = emptyList(),
    val unsaved: Boolean = false,
    val rippleEdit: Boolean = false,
    val snapping: Boolean = true,
    val exportResolution: Resolution = Resolution.P1080,
    /** Shorter side, in pixels, of the preview's frame. */
    val previewShortSide: Int = PreviewQuality.BALANCED.shortSide,
)
