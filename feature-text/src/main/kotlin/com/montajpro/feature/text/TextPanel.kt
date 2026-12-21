package com.montajpro.feature.text

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.montajpro.core.model.MotionSpec
import com.montajpro.core.model.TextAlignSpec
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.core.model.hasArabic
import com.montajpro.core.quran.QuranFonts
import com.montajpro.core.quran.QuranText
import com.montajpro.ui.CaptionFont
import com.montajpro.ui.CaptionFonts
import com.montajpro.ui.CaptionTypefaces
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColorChoice
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpTextTabs
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpMotionControls
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import com.montajpro.ui.UserFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class TextTab { TEXT, FONT, COLOR, OUTLINE, SHADOW, BACKGROUND, LAYOUT, MOTION }

private const val DEFAULT_GRADIENT = 0xFFA78BFA
private const val DEFAULT_BACKGROUND_ALPHA = 0xB3
private const val SAMPLE_WORDS = 3

/**
 * Everything about one caption. While it is new the caption is created only when the user confirms;
 * afterwards every change is applied to it at once.
 *
 * Values arrive through [onStyleChange] and [onMotionChange]; [onGestureEnd] closes a change, so
 * that a whole slider movement is one undo step.
 */
@Composable
fun TextPanel(
    clipId: String?,
    text: String,
    style: TextStyleSpec,
    motion: MotionSpec,
    tab: TextTab,
    captionCount: Int,
    onTab: (TextTab) -> Unit,
    onTextChange: (String) -> Unit,
    onStyleChange: (TextStyleSpec) -> Unit,
    onMotionChange: (MotionSpec) -> Unit,
    onAdd: () -> Unit,
    onGestureEnd: () -> Unit,
    onApplyToAll: () -> Unit,
    onClose: () -> Unit,
    onImportSubtitles: () -> Unit,
    onExportSubtitles: () -> Unit,
    modifier: Modifier = Modifier,
    /** Quran text: it can be restyled and moved, but its words stay exactly as they are. */
    scripture: Boolean = false,
    /** Gives every text this font and colour only, keeping each one's size and place. */
    onApplyFontColorToAll: () -> Unit = {},
) {
    val isNew = clipId == null
    var value by remember(clipId) { mutableStateOf(text) }
    // Keeps the field in step with undo and redo.
    LaunchedEffect(text) { if (text != value && text.isNotBlank()) value = text }

    // A choice is a whole gesture, so that each one gets its own undo step.
    val choose: (TextStyleSpec) -> Unit = {
        onStyleChange(it)
        onGestureEnd()
    }

    // Removing a focused field does not always take the keyboard with it, so it is closed by hand.
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dismissKeyboard = {
        keyboard?.hide()
        focus.clearFocus()
    }

    Column(modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (isNew) R.string.text_add_title else R.string.text_edit_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            MpIconButton(
                MpIcons.Close,
                stringResource(R.string.common_close),
                {
                    dismissKeyboard()
                    onClose()
                },
                Modifier.testTag("panel-close"),
            )
        }
        MpTextTabs(
            options = TextTab.entries,
            selected = tab,
            label = { stringResource(it.labelRes) },
            onSelect = {
                if (it != TextTab.TEXT) dismissKeyboard()
                onTab(it)
            },
            tag = { "text-tab-${it.name}" },
            modifier = Modifier.testTag("text-tabs"),
        )
        // Each tab starts at its top.
        key(tab) {
            val body = Modifier.weight(1f).fillMaxWidth()
            // The fonts have their own list, which loads only the families on screen.
            if (tab == TextTab.FONT) {
                if (scripture) {
                    VerseFontPicker(style, choose, onStyleChange, onGestureEnd, body)
                } else {
                    FontPicker(value, style, choose, onStyleChange, onGestureEnd, body)
                }
            } else {
                Column(
                    body
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = MpDimens.SpaceL),
                    verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                ) {
                    when (tab) {
                        TextTab.TEXT -> {
                            if (scripture) {
                                Verse(text, style)
                                Note(stringResource(R.string.text_scripture_note))
                            } else {
                                OutlinedTextField(
                                    value = value,
                                    onValueChange = {
                                        value = it.take(500)
                                        onTextChange(value)
                                    },
                                    label = { Text(stringResource(R.string.text_field_label)) },
                                    maxLines = 4,
                                    modifier = Modifier.fillMaxWidth().testTag("text-input"),
                                )
                                if (isNew) {
                                    MpPrimaryButton(
                                        text = stringResource(R.string.text_add_action),
                                        onClick = {
                                            dismissKeyboard()
                                            onAdd()
                                        },
                                        enabled = value.isNotBlank(),
                                        icon = MpIcons.Plus,
                                        modifier = Modifier.fillMaxWidth().testTag("text-add"),
                                    )
                                }
                            }
                            AlignChoice(style, choose)
                            Note(stringResource(R.string.text_drag_hint))
                            if (!isNew && captionCount > 1) {
                                MpIconAction(
                                    MpIcons.ApplyAll,
                                    stringResource(R.string.text_apply_all),
                                    onApplyToAll,
                                    Modifier.testTag("text-apply-all"),
                                )
                                if (!scripture) {
                                    MpIconAction(
                                        MpIcons.CopyStyle,
                                        stringResource(R.string.text_apply_font_color_all),
                                        onApplyFontColorToAll,
                                        Modifier.testTag("text-apply-font-color"),
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                                MpActionButton(MpIcons.Import, stringResource(R.string.text_import_srt), onImportSubtitles)
                                MpActionButton(MpIcons.Export, stringResource(R.string.text_export_srt), onExportSubtitles)
                            }
                            SavedStylesSection(style, choose)
                        }

                        TextTab.FONT -> Unit

                        TextTab.COLOR -> ColorTab(style, choose, onStyleChange, onGestureEnd)

                        TextTab.OUTLINE -> {
                            StyleSlider(R.string.text_stroke, style.strokePermille, 0..150, onGestureEnd) {
                                onStyleChange(style.copy(strokePermille = it))
                            }
                            MpColorChoice(
                                tag = "stroke",
                                label = stringResource(R.string.text_stroke_color),
                                current = style.strokeColorArgb,
                                allowNone = false,
                                onChoose = {
                                    // A colour without a width would show nothing.
                                    val width = style.strokePermille.orDefault(40)
                                    choose(style.copy(strokeColorArgb = it, strokePermille = width))
                                },
                                onDrag = { onStyleChange(style.copy(strokeColorArgb = it)) },
                                onDragEnd = onGestureEnd,
                            )
                        }

                        TextTab.SHADOW -> ShadowTab(style, choose, onStyleChange, onGestureEnd)

                        TextTab.BACKGROUND -> BackgroundTab(style, choose, onStyleChange, onGestureEnd)

                        TextTab.LAYOUT -> LayoutTab(value, style, choose, onStyleChange, onGestureEnd)

                        TextTab.MOTION -> MpMotionControls(
                            motion = motion,
                            isText = true,
                            picture = null,
                            onChoose = {
                                onMotionChange(it)
                                onGestureEnd()
                            },
                            onDrag = onMotionChange,
                            onDragEnd = onGestureEnd,
                        )
                    }
                    Spacer(Modifier.height(MpDimens.SpaceS))
                }
            }
        }
    }
}

private val TextTab.labelRes: Int
    get() = when (this) {
        TextTab.TEXT -> R.string.text_tab_text
        TextTab.FONT -> R.string.text_tab_font
        TextTab.COLOR -> R.string.text_tab_color
        TextTab.OUTLINE -> R.string.text_tab_outline
        TextTab.SHADOW -> R.string.text_tab_shadow
        TextTab.BACKGROUND -> R.string.text_tab_background
        TextTab.LAYOUT -> R.string.text_tab_layout
        TextTab.MOTION -> R.string.text_tab_motion
    }

private fun Int.orDefault(value: Int): Int = if (this == 0) value else this

/** The words of an ayah, shown whole and left alone. */
@Composable
private fun Verse(text: String, style: TextStyleSpec) {
    val context = LocalContext.current
    val font = CaptionFonts.byId(style.font)
    val family = remember(font) { FontFamily(Typeface(CaptionTypefaces.load(context, font, false))) }
    Text(
        text,
        fontFamily = family,
        fontSize = 22.sp,
        lineHeight = 44.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MpColors.Surface)
            .padding(MpDimens.SpaceM)
            .testTag("text-verse"),
    )
}

/**
 * Ayat are set only in fonts that have every letter and mark of the Uthmani text. Each is shown on
 * the whole basmala, never on part of an ayah.
 */
@Composable
private fun VerseFontPicker(
    style: TextStyleSpec,
    choose: (TextStyleSpec) -> Unit,
    onStyleChange: (TextStyleSpec) -> Unit,
    onGestureEnd: () -> Unit,
    modifier: Modifier,
) {
    var basmala by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { basmala = withContext(Dispatchers.Default) { QuranText.bundled.ayah(1, 1) } }
    val fonts = QuranFonts.all.map { CaptionFonts.byId(it.id) }
    LazyVerticalGrid(
        columns = GridCells.Fixed(1),
        modifier = modifier.testTag("font-grid"),
        contentPadding = PaddingValues(bottom = MpDimens.SpaceL),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        item {
            StyleSlider(R.string.text_size, style.sizePermille, 20..250, onGestureEnd) {
                onStyleChange(style.copy(sizePermille = it))
            }
        }
        items(fonts, key = { it.id }) { font ->
            FontCard(font, basmala, false, font.id == style.font, Modifier.fillMaxWidth()) {
                choose(QuranFonts.restyle(style, font.id))
            }
        }
    }
}

/** Each font is chosen by what the user's own words look like in it; no names are written. */
@Composable
private fun FontPicker(
    text: String,
    style: TextStyleSpec,
    choose: (TextStyleSpec) -> Unit,
    onStyleChange: (TextStyleSpec) -> Unit,
    onGestureEnd: () -> Unit,
    modifier: Modifier,
) {
    val own = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(SAMPLE_WORDS).joinToString(" ")
    val sample = own.ifEmpty { stringResource(R.string.text_font_sample) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val userFonts by UserFonts.fonts.collectAsState()
    var importFailed by remember { mutableStateOf(false) }
    val importFont = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val font = withContext(Dispatchers.IO) { UserFonts.import(context, uri) }
            importFailed = font == null
            if (font != null) choose(style.copy(font = font.id))
        }
    }
    val fonts = remember(userFonts) { CaptionFonts.all }
    val chosen = CaptionFonts.byId(style.font)
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.testTag("font-grid"),
        contentPadding = PaddingValues(bottom = MpDimens.SpaceL),
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                SwitchRow(stringResource(R.string.text_bold), style.bold) { choose(style.copy(bold = it)) }
                StyleSlider(R.string.text_size, style.sizePermille, 20..250, onGestureEnd) {
                    onStyleChange(style.copy(sizePermille = it))
                }
                Note(stringResource(R.string.text_font_count, fonts.size))
                MpIconAction(
                    MpIcons.Import,
                    stringResource(R.string.text_font_import),
                    onClick = { importFont.launch(arrayOf("font/ttf", "font/otf", "font/*", "application/x-font-ttf", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth().testTag("font-import"),
                )
                if (importFailed) Note(stringResource(R.string.text_font_import_failed))
            }
        }
        items(fonts, key = { it.id }) { font ->
            Box {
                FontCard(font, sample, style.bold, font == chosen, Modifier.fillMaxWidth()) {
                    choose(style.copy(font = font.id))
                }
                if (font.id.startsWith(UserFonts.PREFIX)) {
                    MpIconButton(
                        MpIcons.Close,
                        stringResource(R.string.text_font_remove, font.label),
                        onClick = {
                            if (style.font == font.id) choose(style.copy(font = "cairo"))
                            UserFonts.remove(context, font)
                        },
                        modifier = Modifier.align(Alignment.TopEnd).size(32.dp).testTag("font-remove-${font.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun FontCard(
    font: CaptionFont,
    sample: String,
    bold: Boolean,
    isSelected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val family = remember(font, bold) { FontFamily(Typeface(CaptionTypefaces.load(context, font, bold))) }
    Box(
        modifier
            .height(64.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (isSelected) MpColors.SurfaceHigh else MpColors.Surface)
            .border(
                if (isSelected) 2.dp else 1.dp,
                if (isSelected) MpColors.VioletLight else MpColors.Outline,
                MaterialTheme.shapes.medium,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("font-${font.id}")
            // The name is only for screen readers, which cannot see the letter shapes.
            .semantics(mergeDescendants = true) {
                contentDescription = font.label
                selected = isSelected
            }
            .padding(horizontal = MpDimens.SpaceS),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            sample,
            fontFamily = family,
            fontSize = 22.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ColorTab(
    style: TextStyleSpec,
    choose: (TextStyleSpec) -> Unit,
    onStyleChange: (TextStyleSpec) -> Unit,
    onGestureEnd: () -> Unit,
) {
    MpColorChoice(
        tag = "fill",
        label = stringResource(R.string.text_color),
        current = style.colorArgb,
        allowNone = false,
        onChoose = { choose(style.copy(colorArgb = it)) },
        onDrag = { onStyleChange(style.copy(colorArgb = it)) },
        onDragEnd = onGestureEnd,
    )
    val gradient = style.gradientArgb ushr 24 != 0L
    SwitchRow(stringResource(R.string.text_gradient), gradient) {
        choose(style.copy(gradientArgb = if (it) DEFAULT_GRADIENT else 0))
    }
    if (gradient) {
        MpColorChoice(
            tag = "gradient",
            label = stringResource(R.string.text_gradient),
            current = style.gradientArgb,
            allowNone = false,
            onChoose = { choose(style.copy(gradientArgb = it)) },
            onDrag = { onStyleChange(style.copy(gradientArgb = it)) },
            onDragEnd = onGestureEnd,
        )
        SwitchRow(stringResource(R.string.text_gradient_vertical), style.gradientVertical) {
            choose(style.copy(gradientVertical = it))
        }
    }
    StyleSlider(R.string.text_opacity, style.opacityPercent, 0..100, onGestureEnd, "${style.opacityPercent}%") {
        onStyleChange(style.copy(opacityPercent = it))
    }
    MpColorChoice(
        tag = "glow",
        label = stringResource(R.string.text_glow),
        current = style.glowArgb,
        allowNone = true,
        onChoose = { choose(style.copy(glowArgb = it)) },
        onDrag = { onStyleChange(style.copy(glowArgb = it)) },
        onDragEnd = onGestureEnd,
    )
    if (style.glowArgb ushr 24 != 0L) {
        StyleSlider(R.string.text_glow_size, style.glowPermille, 50..800, onGestureEnd) {
            onStyleChange(style.copy(glowPermille = it))
        }
    }
}

@Composable
private fun ShadowTab(
    style: TextStyleSpec,
    choose: (TextStyleSpec) -> Unit,
    onStyleChange: (TextStyleSpec) -> Unit,
    onGestureEnd: () -> Unit,
) {
    SwitchRow(stringResource(R.string.text_shadow), style.shadow) { choose(style.copy(shadow = it)) }
    if (!style.shadow) return
    MpColorChoice(
        tag = "shadow",
        label = stringResource(R.string.text_shadow_color),
        current = style.shadowArgb,
        allowNone = false,
        onChoose = { choose(style.copy(shadowArgb = it)) },
        onDrag = { onStyleChange(style.copy(shadowArgb = it)) },
        onDragEnd = onGestureEnd,
    )
    StyleSlider(
        R.string.text_shadow_opacity,
        style.shadowOpacityPercent,
        0..100,
        onGestureEnd,
        "${style.shadowOpacityPercent}%",
    ) { onStyleChange(style.copy(shadowOpacityPercent = it)) }
    StyleSlider(R.string.text_shadow_blur, style.shadowBlurPermille, 0..400, onGestureEnd) {
        onStyleChange(style.copy(shadowBlurPermille = it))
    }
    StyleSlider(R.string.text_shadow_distance, style.shadowDistancePermille, 0..300, onGestureEnd) {
        onStyleChange(style.copy(shadowDistancePermille = it))
    }
    StyleSlider(
        R.string.text_shadow_angle,
        style.shadowAngleDegrees,
        0..360,
        onGestureEnd,
        "${style.shadowAngleDegrees}°",
    ) { onStyleChange(style.copy(shadowAngleDegrees = it)) }
}

@Composable
private fun BackgroundTab(
    style: TextStyleSpec,
    choose: (TextStyleSpec) -> Unit,
    onStyleChange: (TextStyleSpec) -> Unit,
    onGestureEnd: () -> Unit,
) {
    val alpha = (style.backgroundArgb ushr 24).toInt()
    // The colour is picked solid; how strong it is has its own slider.
    fun withAlpha(color: Long): Long {
        if (color ushr 24 == 0L) return 0
        val kept = if (alpha == 0) DEFAULT_BACKGROUND_ALPHA else alpha
        return (color and 0x00FFFFFF) or (kept.toLong() shl 24)
    }
    MpColorChoice(
        tag = "background",
        label = stringResource(R.string.text_background),
        current = if (alpha == 0) 0 else style.backgroundArgb or 0xFF000000,
        allowNone = true,
        onChoose = { choose(style.copy(backgroundArgb = withAlpha(it))) },
        onDrag = { onStyleChange(style.copy(backgroundArgb = withAlpha(it))) },
        onDragEnd = onGestureEnd,
    )
    if (alpha == 0) return
    val percent = (alpha * 100 + 127) / 255
    StyleSlider(R.string.text_background_opacity, percent, 5..100, onGestureEnd, "$percent%") {
        val wanted = ((it * 255 + 50) / 100).toLong()
        onStyleChange(style.copy(backgroundArgb = (style.backgroundArgb and 0x00FFFFFF) or (wanted shl 24)))
    }
    StyleSlider(R.string.text_background_radius, style.backgroundRadiusPermille, 0..1000, onGestureEnd) {
        onStyleChange(style.copy(backgroundRadiusPermille = it))
    }
    StyleSlider(R.string.text_background_padding, style.backgroundPaddingPermille, 0..800, onGestureEnd) {
        onStyleChange(style.copy(backgroundPaddingPermille = it))
    }
}

@Composable
private fun LayoutTab(
    text: String,
    style: TextStyleSpec,
    choose: (TextStyleSpec) -> Unit,
    onStyleChange: (TextStyleSpec) -> Unit,
    onGestureEnd: () -> Unit,
) {
    AlignChoice(style, choose)
    StyleSlider(
        R.string.text_position_x,
        style.posXPermille,
        0..1000,
        onGestureEnd,
        "${style.posXPermille / 10}%",
        resetTo = 500,
    ) { onStyleChange(style.copy(posXPermille = it)) }
    StyleSlider(
        R.string.text_position_y,
        style.posYPermille,
        0..1000,
        onGestureEnd,
        "${style.posYPermille / 10}%",
        resetTo = 500,
    ) { onStyleChange(style.copy(posYPermille = it)) }
    StyleSlider(
        R.string.text_rotation,
        style.rotationDegrees,
        -180..180,
        onGestureEnd,
        "${style.rotationDegrees}°",
        resetTo = 0,
    ) { onStyleChange(style.copy(rotationDegrees = it)) }
    StyleSlider(
        R.string.text_line_spacing,
        style.lineSpacingPercent,
        70..200,
        onGestureEnd,
        "${style.lineSpacingPercent}%",
        resetTo = 100,
    ) { onStyleChange(style.copy(lineSpacingPercent = it)) }
    StyleSlider(
        R.string.text_max_width,
        style.maxWidthPercent,
        30..100,
        onGestureEnd,
        "${style.maxWidthPercent}%",
        resetTo = 92,
    ) { onStyleChange(style.copy(maxWidthPercent = it)) }
    val arabic = hasArabic(text)
    StyleSlider(
        R.string.text_letter_spacing,
        style.letterSpacingPermille,
        0..300,
        onGestureEnd,
        resetTo = 0,
        enabled = !arabic,
    ) { onStyleChange(style.copy(letterSpacingPermille = it)) }
    if (arabic) Note(stringResource(R.string.text_spacing_arabic))
    StyleSlider(
        R.string.text_curve,
        style.curvePercent,
        -100..100,
        onGestureEnd,
        "${style.curvePercent}%",
        resetTo = 0,
    ) { onStyleChange(style.copy(curvePercent = it)) }
    if (style.curvePercent != 0) Note(stringResource(R.string.text_curve_note))
    OutlinedTextField(
        value = style.speaker,
        onValueChange = { onStyleChange(style.copy(speaker = it.take(40))) },
        label = { Text(stringResource(R.string.text_speaker)) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("text-speaker")
            .onFocusChanged { if (!it.isFocused) onGestureEnd() },
    )
    if (style.speaker.isNotBlank()) {
        MpColorChoice(
            tag = "speaker",
            label = stringResource(R.string.text_speaker_color),
            current = style.speakerArgb,
            allowNone = false,
            onChoose = { choose(style.copy(speakerArgb = it)) },
            onDrag = { onStyleChange(style.copy(speakerArgb = it)) },
            onDragEnd = onGestureEnd,
        )
    }
}

@Composable
private fun StyleSlider(
    label: Int,
    value: Int,
    range: IntRange,
    onGestureEnd: () -> Unit,
    valueText: String = value.toString(),
    resetTo: Int? = null,
    enabled: Boolean = true,
    onChange: (Int) -> Unit,
) {
    MpLabeledSlider(
        label = stringResource(label),
        value = value,
        range = range,
        onChange = onChange,
        onChangeFinished = onGestureEnd,
        valueText = valueText,
        resetTo = resetTo,
        enabled = enabled,
    )
}

@Composable
private fun AlignChoice(style: TextStyleSpec, choose: (TextStyleSpec) -> Unit) {
    MpChoiceRow(
        options = TextAlignSpec.entries,
        menu = false,
        selected = style.align,
        label = {
            stringResource(
                when (it) {
                    TextAlignSpec.START -> R.string.text_align_start
                    TextAlignSpec.CENTER -> R.string.text_align_center
                    TextAlignSpec.END -> R.string.text_align_end
                },
            )
        },
        onSelect = { choose(style.copy(align = it)) },
    )
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = label })
    }
}
