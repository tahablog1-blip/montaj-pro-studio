package com.montajpro.feature.editor

import android.content.Context
import androidx.compose.foundation.verticalScroll
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.montajpro.core.engine.CLIP_LABELS
import com.montajpro.core.engine.LookPart
import com.montajpro.core.model.Clip
import com.montajpro.core.model.MediaKind
import com.montajpro.core.model.MediaRef
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import com.montajpro.ui.ClipLabelColors

/** The look last copied from a clip; it lives as long as the app, so it can go to another project. */
internal object LookClipboard {
    @Volatile
    var clip: Clip? = null
}

/** Reads one picture from a video or a still at full size. */
internal object FrameGrabber {
    fun grab(context: Context, media: MediaRef, sourceUs: Long): Bitmap? {
        val uri = Uri.parse(media.uri)
        if (media.kind == MediaKind.IMAGE) {
            return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(sourceUs.coerceAtLeast(0L), MediaMetadataRetriever.OPTION_CLOSEST)
        } catch (e: RuntimeException) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}

@Composable
private fun PanelHeader(title: Int, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
    }
}

/** Every saved step of the editing, to go straight back to any of them. */
@Composable
internal fun HistoryPanel(count: Int, present: Int, onJump: (Int) -> Unit, onClose: () -> Unit) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = present.coerceAtLeast(0))
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).testTag("history-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        PanelHeader(R.string.history_title, onClose)
        Text(stringResource(R.string.history_hint), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        LazyColumn(Modifier.heightIn(max = 260.dp), state = list) {
            items((0 until count).toList()) { index ->
                val now = index == present
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (now) MpColors.SurfaceHigh else Color.Transparent)
                        .clickable(enabled = !now) { onJump(index) }
                        .padding(horizontal = MpDimens.SpaceM, vertical = MpDimens.SpaceS)
                        .testTag("history-step-$index"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (index == 0) stringResource(R.string.history_start) else stringResource(R.string.history_step, index),
                        modifier = Modifier.weight(1f),
                    )
                    if (now) Text(stringResource(R.string.history_now), color = MpColors.Violet, style = MaterialTheme.typography.labelMedium)
                    if (index > present) Text(stringResource(R.string.history_undone), color = MpColors.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** A colour mark for the selected clip, to sort the timeline by eye. */
@Composable
internal fun LabelPanel(current: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL).testTag("label-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        PanelHeader(R.string.label_title, onClose)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(bottom = MpDimens.SpaceL),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
        ) {
            val none = stringResource(R.string.label_none)
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .border(2.dp, if (current == 0) MpColors.Violet else MpColors.Muted, CircleShape)
                    .clickable { onPick(0) }
                    .semantics { contentDescription = none }
                    .testTag("label-0"),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Icon(MpIcons.Close, null, tint = MpColors.Muted)
            }
            for (label in 1..CLIP_LABELS) {
                val name = stringResource(R.string.label_color, label)
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ClipLabelColors[label - 1])
                        .border(3.dp, if (current == label) Color.White else Color.Transparent, CircleShape)
                        .clickable { onPick(label) }
                        .semantics { contentDescription = name }
                        .testTag("label-$label"),
                )
            }
        }
    }
}

/** Puts parts of the copied look on this clip or on every clip of the video track. */
@Composable
internal fun PasteLookPanel(onPaste: (Set<LookPart>, Boolean) -> Unit, onClose: () -> Unit) {
    var parts by rememberSaveable { mutableStateOf(setOf(LookPart.EFFECTS, LookPart.COLOR)) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceL).testTag("paste-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
    ) {
        PanelHeader(R.string.paste_title, onClose)
        val options = listOf(
            LookPart.EFFECTS to R.string.paste_effects,
            LookPart.COLOR to R.string.paste_color,
            LookPart.MOTION to R.string.paste_motion,
            LookPart.TRANSITION to R.string.paste_transition,
        )
        for ((part, label) in options) {
            Row(
                Modifier.fillMaxWidth().clickable { parts = if (part in parts) parts - part else parts + part }.testTag("paste-$part"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = part in parts, onCheckedChange = null)
                Text(stringResource(label))
            }
        }
        Row(Modifier.padding(bottom = MpDimens.SpaceL), horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            MpPrimaryButton(
                text = stringResource(R.string.paste_here),
                onClick = { onPaste(parts, false) },
                icon = MpIcons.PasteStyle,
                enabled = parts.isNotEmpty(),
                modifier = Modifier.weight(1f).testTag("paste-here"),
            )
            MpPrimaryButton(
                text = stringResource(R.string.paste_all),
                onClick = { onPaste(parts, true) },
                icon = MpIcons.ApplyAll,
                enabled = parts.isNotEmpty(),
                modifier = Modifier.weight(1f).testTag("paste-all"),
            )
        }
    }
}

/** Asks for a time like 1:30 and moves the playhead there. */
@Composable
internal fun GoToDialog(onGo: (String) -> Boolean, onDismiss: () -> Unit) {
    var value by rememberSaveable { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goto_title)) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = {
                    value = it.take(12)
                    wrong = false
                },
                singleLine = true,
                isError = wrong,
                placeholder = { Text("1:30") },
                supportingText = { Text(stringResource(if (wrong) R.string.goto_wrong else R.string.goto_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.testTag("goto-field"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (onGo(value)) onDismiss() else wrong = true },
                enabled = value.isNotBlank(),
                modifier = Modifier.testTag("goto-confirm"),
            ) { Text(stringResource(R.string.goto_go)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/**
 * The parts of a short-video app's screen that its own buttons and captions cover: the top bar,
 * the caption at the bottom and the column of buttons at the side. Drawn over the preview only.
 */
@Composable
internal fun SafeZonesOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize().testTag("safe-zones")) {
        val shade = Color.Black.copy(alpha = 0.28f)
        val line = Color.White.copy(alpha = 0.7f)
        val top = size.height * 0.10f
        val bottom = size.height * 0.20f
        val side = size.width * 0.15f
        drawRect(shade, Offset.Zero, Size(size.width, top))
        drawRect(shade, Offset(0f, size.height - bottom), Size(size.width, bottom))
        drawRect(shade, Offset(size.width - side, top), Size(side, size.height - top - bottom))
        drawRect(
            line,
            Offset(0f, top),
            Size(size.width - side, size.height - top - bottom),
            style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
        )
    }
}
