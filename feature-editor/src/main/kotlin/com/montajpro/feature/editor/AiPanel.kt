@file:OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.montajpro.feature.editor

import com.montajpro.ui.MpActionButton
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.montajpro.core.captions.Karaoke
import com.montajpro.core.coach.AiImage
import com.montajpro.core.coach.AiLanguage
import com.montajpro.core.coach.AiTasks
import com.montajpro.core.coach.CoachProvider
import com.montajpro.ui.MpActionStyle
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import androidx.compose.ui.graphics.Color as ComposeColor

@Composable
fun AiPanel(state: AiState, controller: AiController, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).testTag("ai-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ai_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            AiTool.entries.forEach { tool ->
                MpIconAction(
                    toolIcon(tool),
                    stringResource(toolName(tool)),
                    { controller.choose(tool) },
                    Modifier.testTag("ai-tool-${tool.name.lowercase()}"),
                    enabled = !state.running,
                    style = if (tool == state.tool) MpActionStyle.PRIMARY else MpActionStyle.TONAL,
                )
            }
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = MpDimens.SpaceL),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            Text(stringResource(toolName(state.tool)), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(toolNote(state.tool)), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
            if (state.providers.isNotEmpty()) KeyBox(state, controller)
            if (state.providers.isEmpty() || state.hasKey) ToolBody(state, controller)
            if (state.running) {
                if (state.total > 1) {
                    LinearProgressIndicator(progress = { state.done.toFloat() / state.total }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.ai_working_steps, state.done + 1, state.total), style = MaterialTheme.typography.bodySmall)
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                MpIconAction(MpIcons.Close, stringResource(R.string.common_cancel), controller::cancel)
            }
            state.result?.let { Text(resultText(it, state.count), color = MpColors.OnSurface) }
            state.problem?.let { Text(problemText(it, state.detail), color = MpColors.Danger) }
        }
    }
}

@Composable
private fun KeyBox(state: AiState, controller: AiController) {
    if (state.providers.size > 1) {
        MpChoiceRow(
            options = state.providers,
            selected = state.provider,
            label = { stringResource(providerName(it)) },
            onSelect = controller::provider,
            tag = { "ai-${it.name.lowercase()}" },
        )
    }
    if (!state.hasKey) {
        Text(stringResource(keyWhere(state.provider)), style = MaterialTheme.typography.bodySmall)
        var typed by rememberSaveable(state.provider) { mutableStateOf("") }
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it.trim().take(300) },
            label = { Text(stringResource(R.string.coach_key_label)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth().testTag("ai-key"),
        )
        MpPrimaryButton(stringResource(R.string.coach_key_save), { controller.saveKey(typed) }, enabled = typed.length >= 10, icon = MpIcons.Key)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.coach_key_saved), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            MpIconAction(MpIcons.KeyOff, stringResource(R.string.coach_key_remove), controller::removeKey, style = MpActionStyle.DANGER)
        }
    }
}

@Composable
private fun LanguageRow(state: AiState, controller: AiController, label: Int) {
    Text(stringResource(label), style = MaterialTheme.typography.bodySmall)
    MpChoiceRow(
        options = AiLanguage.entries,
        selected = state.language,
        label = { stringResource(languageName(it)) },
        onSelect = controller::language,
        tag = { "ai-lang-${it.code}" },
    )
}

@Composable
private fun RunButton(text: Int, controller: AiController, enabled: Boolean = true, icon: androidx.compose.ui.graphics.vector.ImageVector = MpIcons.Ai) {
    MpPrimaryButton(stringResource(text), controller::run, Modifier.fillMaxWidth().testTag("ai-run"), icon = icon, enabled = enabled)
}

@Composable
private fun ToolBody(state: AiState, controller: AiController) {
    val context = LocalContext.current
    when (state.tool) {
        AiTool.SCRIPT -> {
            OutlinedTextField(
                value = state.idea,
                onValueChange = controller::idea,
                label = { Text(stringResource(R.string.ai_idea_label)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).testTag("ai-idea"),
            )
            Text(stringResource(R.string.ai_seconds, state.seconds), style = MaterialTheme.typography.bodySmall)
            Slider(state.seconds.toFloat(), { controller.seconds(it.toInt()) }, valueRange = 15f..600f, modifier = Modifier.testTag("ai-seconds"))
            LanguageRow(state, controller, R.string.ai_language)
            if (!state.running) RunButton(R.string.ai_script_run, controller, enabled = state.idea.isNotBlank())
            if (state.script.isNotBlank()) {
                OutlinedTextField(
                    value = state.script,
                    onValueChange = controller::script,
                    label = { Text(stringResource(R.string.ai_script_label)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp).testTag("ai-script"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                    MpIconAction(MpIcons.Copy, stringResource(R.string.ai_copy), { copy(context, state.script) })
                    MpIconAction(MpIcons.Speak, stringResource(R.string.ai_voice_it), controller::voiceScript)
                }
            }
        }
        AiTool.VOICE -> {
            OutlinedTextField(
                value = state.speech,
                onValueChange = controller::speech,
                label = { Text(stringResource(R.string.ai_speech_label)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp).testTag("ai-speech"),
            )
            LanguageRow(state, controller, R.string.ai_voice_language)
            if (!state.running) RunButton(R.string.ai_voice_run, controller, enabled = state.speech.isNotBlank(), icon = MpIcons.Speak)
        }
        AiTool.TRANSLATE, AiTool.DUB -> {
            LanguageRow(state, controller, R.string.ai_to_language)
            if (!state.running) {
                RunButton(
                    if (state.tool == AiTool.DUB) R.string.ai_dub_run else R.string.ai_translate_run,
                    controller,
                    icon = if (state.tool == AiTool.DUB) MpIcons.Dub else MpIcons.Translate,
                )
            }
        }
        AiTool.KARAOKE -> {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                Karaoke.LOOKS.forEach { look ->
                    MpIconAction(
                        MpIcons.Karaoke,
                        stringResource(karaokeName(look.id)),
                        { controller.karaoke(look) },
                        Modifier.testTag("ai-karaoke-${look.id}"),
                        tint = ComposeColor(look.highlightArgb.toInt()),
                    )
                }
                MpIconAction(MpIcons.Reset, stringResource(R.string.ai_karaoke_off), { controller.karaoke(null) }, Modifier.testTag("ai-karaoke-off"))
            }
        }
        AiTool.FILLERS -> {
            LanguageRow(state, controller, R.string.ai_spoken_language)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ai_fillers_words), modifier = Modifier.weight(1f))
                Switch(state.withWords, controller::withWords, Modifier.testTag("ai-fillers-words"))
            }
            if (!state.running) RunButton(R.string.ai_fillers_run, controller, icon = MpIcons.Clean)
        }
        AiTool.TEXT_EDIT -> {
            LanguageRow(state, controller, R.string.ai_spoken_language)
            if (!state.running) RunButton(R.string.ai_text_edit_run, controller, icon = MpIcons.Edit)
            if (state.words.isNotEmpty()) {
                Text(stringResource(R.string.ai_text_edit_hint), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
                FlowRow(
                    Modifier.fillMaxWidth().testTag("ai-words"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    state.words.forEachIndexed { i, word ->
                        val struck = i in state.struck
                        Text(
                            word.text,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDecoration = if (struck) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                            color = if (struck) MpColors.Danger else MpColors.OnSurface,
                            modifier = Modifier
                                .combinedClickable(
                                    onClick = { controller.toggleWord(i) },
                                    onLongClick = { controller.hearWord(i) },
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("ai-word-$i"),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MpActionButton(
                        MpIcons.Mute,
                        stringResource(R.string.ai_text_edit_bleep),
                        controller::bleepStruck,
                        Modifier.testTag("ai-words-bleep"),
                        enabled = state.struck.isNotEmpty() && !state.running,
                    )
                    MpPrimaryButton(
                        stringResource(R.string.ai_text_edit_cut, state.struck.size),
                        controller::cutStruck,
                        Modifier.weight(1f).testTag("ai-words-cut"),
                        enabled = state.struck.isNotEmpty() && !state.running,
                        icon = MpIcons.Split,
                    )
                }
            }
        }
        AiTool.YOUTUBE -> {
            LanguageRow(state, controller, R.string.ai_language)
            if (!state.running) RunButton(R.string.ai_youtube_run, controller, icon = MpIcons.YouTube)
            if (state.youtube.isNotBlank()) {
                Text(state.youtube, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("ai-youtube-text"))
                MpIconAction(MpIcons.Copy, stringResource(R.string.ai_copy), { copy(context, state.youtube) })
            }
        }
        AiTool.SHORTS -> {
            LanguageRow(state, controller, R.string.ai_language)
            if (!state.running) RunButton(R.string.ai_shorts_run, controller, icon = MpIcons.Shorts)
            state.shorts.forEachIndexed { i, clip ->
                Row(
                    Modifier.fillMaxWidth().clickable { controller.jumpTo(clip) }.padding(vertical = MpDimens.SpaceS).testTag("ai-short-$i"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${AiTasks.clock(clip.startSec.toInt())} - ${AiTasks.clock(clip.endSec.toInt())}",
                        color = MpColors.Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(clip.title, modifier = Modifier.weight(1f).padding(start = MpDimens.SpaceS))
                }
            }
        }
        AiTool.IMAGE -> {
            OutlinedTextField(
                value = state.idea,
                onValueChange = controller::idea,
                label = { Text(stringResource(R.string.ai_picture_label)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).testTag("ai-picture-text"),
            )
            MpChoiceRow(
                options = AiImage.Shape.entries,
                selected = state.shape,
                label = { stringResource(shapeName(it)) },
                onSelect = controller::shape,
                tag = { "ai-shape-${it.name.lowercase()}" },
            )
            if (!state.running) RunButton(R.string.ai_picture_run, controller, enabled = state.idea.isNotBlank(), icon = MpIcons.Paint)
            state.picture?.let { file ->
                val bitmap = remember(file) { BitmapFactory.decodeFile(file.path) }
                if (bitmap != null) {
                    Image(
                        bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                    MpIconAction(MpIcons.Plus, stringResource(R.string.ai_picture_add), { controller.usePicture(onTop = false) })
                    MpIconAction(MpIcons.Pip, stringResource(R.string.ai_picture_on_top), { controller.usePicture(onTop = true) })
                }
            }
        }
    }
}

private fun copy(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Montaj Pro", text))
}

private fun toolIcon(tool: AiTool) = when (tool) {
    AiTool.SCRIPT -> MpIcons.Script
    AiTool.VOICE -> MpIcons.Speak
    AiTool.TRANSLATE -> MpIcons.Translate
    AiTool.KARAOKE -> MpIcons.Karaoke
    AiTool.FILLERS -> MpIcons.Clean
    AiTool.TEXT_EDIT -> MpIcons.Edit
    AiTool.YOUTUBE -> MpIcons.Chapters
    AiTool.SHORTS -> MpIcons.Shorts
    AiTool.DUB -> MpIcons.Dub
    AiTool.IMAGE -> MpIcons.Paint
}

private fun toolName(tool: AiTool) = when (tool) {
    AiTool.SCRIPT -> R.string.ai_tool_script
    AiTool.VOICE -> R.string.ai_tool_voice
    AiTool.TRANSLATE -> R.string.ai_tool_translate
    AiTool.KARAOKE -> R.string.ai_tool_karaoke
    AiTool.FILLERS -> R.string.ai_tool_fillers
    AiTool.TEXT_EDIT -> R.string.ai_tool_text_edit
    AiTool.YOUTUBE -> R.string.ai_tool_youtube
    AiTool.SHORTS -> R.string.ai_tool_shorts
    AiTool.DUB -> R.string.ai_tool_dub
    AiTool.IMAGE -> R.string.ai_tool_picture
}

private fun toolNote(tool: AiTool) = when (tool) {
    AiTool.SCRIPT -> R.string.ai_note_script
    AiTool.VOICE -> R.string.ai_note_voice
    AiTool.TRANSLATE -> R.string.ai_note_translate
    AiTool.KARAOKE -> R.string.ai_note_karaoke
    AiTool.FILLERS -> R.string.ai_note_fillers
    AiTool.TEXT_EDIT -> R.string.ai_note_text_edit
    AiTool.YOUTUBE -> R.string.ai_note_youtube
    AiTool.SHORTS -> R.string.ai_note_shorts
    AiTool.DUB -> R.string.ai_note_dub
    AiTool.IMAGE -> R.string.ai_note_picture
}

private fun providerName(provider: CoachProvider) = when (provider) {
    CoachProvider.CLAUDE -> R.string.coach_claude
    CoachProvider.GEMINI -> R.string.coach_gemini
    CoachProvider.GROQ -> R.string.coach_groq
}

private fun keyWhere(provider: CoachProvider) = when (provider) {
    CoachProvider.CLAUDE -> R.string.coach_key_where_claude
    CoachProvider.GEMINI -> R.string.coach_key_where_gemini
    CoachProvider.GROQ -> R.string.coach_key_where_groq
}

private fun languageName(language: AiLanguage) = when (language) {
    AiLanguage.ARABIC -> R.string.ai_lang_ar
    AiLanguage.ENGLISH -> R.string.ai_lang_en
    AiLanguage.FRENCH -> R.string.ai_lang_fr
    AiLanguage.SPANISH -> R.string.ai_lang_es
    AiLanguage.TURKISH -> R.string.ai_lang_tr
    AiLanguage.URDU -> R.string.ai_lang_ur
    AiLanguage.GERMAN -> R.string.ai_lang_de
    AiLanguage.INDONESIAN -> R.string.ai_lang_id
}

private fun shapeName(shape: AiImage.Shape) = when (shape) {
    AiImage.Shape.TALL -> R.string.ai_shape_tall
    AiImage.Shape.WIDE -> R.string.ai_shape_wide
    AiImage.Shape.SQUARE -> R.string.ai_shape_square
}

private fun karaokeName(id: String) = when (id) {
    "yellow" -> R.string.ai_karaoke_yellow
    "green" -> R.string.ai_karaoke_green
    "red" -> R.string.ai_karaoke_red
    "blue" -> R.string.ai_karaoke_blue
    "box" -> R.string.ai_karaoke_box
    else -> R.string.ai_karaoke_pink
}

@Composable
private fun resultText(done: AiDone, count: Int): String = when (done) {
    AiDone.TRANSLATED -> stringResource(R.string.ai_done_translated, count)
    AiDone.KARAOKE_ON -> stringResource(R.string.ai_done_karaoke_on, count)
    AiDone.KARAOKE_OFF -> stringResource(R.string.ai_done_karaoke_off, count)
    AiDone.FILLERS_CUT -> stringResource(R.string.ai_done_fillers, count)
    AiDone.NO_FILLERS -> stringResource(R.string.ai_done_no_fillers)
    AiDone.VOICE_ADDED -> stringResource(R.string.ai_done_voice, count)
    AiDone.DUB_ADDED -> stringResource(R.string.ai_done_dub, count)
    AiDone.IMAGE_ADDED -> stringResource(R.string.ai_done_picture)
    AiDone.NO_CAPTIONS -> stringResource(R.string.ai_done_no_captions)
    AiDone.NO_CLIP -> stringResource(R.string.ai_done_no_clip)
    AiDone.NO_VOICE -> stringResource(R.string.ai_done_no_voice)
    AiDone.NO_SOUND -> stringResource(R.string.auto_captions_no_sound)
    AiDone.WORDS_READY -> stringResource(R.string.ai_done_words, count)
    AiDone.WORDS_CUT -> stringResource(R.string.ai_done_words_cut, count)
    AiDone.WORDS_BLEEPED -> stringResource(R.string.ai_done_words_bleeped, count)
}
