package com.montajpro.feature.quran

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.montajpro.core.model.AspectRatio
import com.montajpro.core.quran.MAX_AYAT_PER_VIDEO
import com.montajpro.core.quran.MEANING_BOOKS
import com.montajpro.core.quran.QURAN_LOOKS
import com.montajpro.core.quran.QuranFonts
import com.montajpro.core.quran.QuranLook
import com.montajpro.core.quran.RECITERS
import com.montajpro.core.quran.SURAHS
import com.montajpro.core.quran.SurahInfo
import com.montajpro.core.quran.meaningBook
import com.montajpro.ui.MpBanner
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpSection
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpActionStyle
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.R
import com.montajpro.ui.ltr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val SHAPES = listOf(AspectRatio.R9_16, AspectRatio.R1_1, AspectRatio.R16_9)

private const val NO_MEANING = ""

@Composable
internal fun inArabic(): Boolean = LocalConfiguration.current.locales[0].language == "ar"

/**
 * The maker of Quran videos: surah, ayat, reciter, look and font, with a still of the result, then
 * one button that fetches what is missing and builds the project.
 */
@Composable
fun QuranScreen(
    viewModel: QuranViewModel,
    scroll: ScrollState,
    onBack: () -> Unit,
    onRecitations: () -> Unit,
) {
    val arabic = inArabic()
    val form = viewModel.form
    val surah = SURAHS[form.surah - 1]
    val surahName = if (arabic) surah.arabic else surah.english
    val range = if (form.from == form.to) "${form.from}" else "${form.from}-${form.to}"
    val projectName = stringResource(R.string.quran_project_name, surahName, ltr(range))
    // Which picker is open; kept so that it survives turning the phone.
    var picking by rememberSaveable { mutableStateOf<String?>(null) }

    // The downloads screen may have added or removed files since this screen was last in front.
    LaunchedEffect(Unit) { viewModel.count() }

    Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
        Box(Modifier.systemBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MpIconButton(MpIcons.Back, stringResource(R.string.common_back), onBack)
                    Text(
                        stringResource(R.string.quran_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    MpIconAction(
                        MpIcons.Mic,
                        stringResource(R.string.quran_recitations),
                        onRecitations,
                        Modifier.testTag("quran-recitations"),
                    )
                }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val previewHeight = maxHeight * 0.40f
                    Column(Modifier.fillMaxSize()) {
                        Preview(viewModel, arabic, Modifier.fillMaxWidth().height(previewHeight))
                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(scroll)
                                .padding(MpDimens.SpaceL),
                            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
                        ) {
                            MpSection(stringResource(R.string.quran_section_passage), icon = MpIcons.Book, tag = "quran-section-passage") {
                                Passage(viewModel, surah, arabic) { picking = it }
                            }
                            MpSection(
                                stringResource(R.string.quran_reciter),
                                icon = MpIcons.Mic,
                                summary = viewModel.ownRecitation?.name ?: form.reciter.name.of(arabic),
                                tag = "quran-section-reciter",
                            ) {
                                OwnRecitation(viewModel)
                                if (viewModel.ownRecitation == null) {
                                    MpChoiceRow(
                                        options = RECITERS,
                                        selected = form.reciter,
                                        label = { it.name.of(arabic) },
                                        onSelect = { viewModel.change(form.copy(reciterId = it.id)) },
                                        tag = { "quran-reciter-${it.id}" },
                                        menu = true,
                                    )
                                }
                            }
                            MpSection(stringResource(R.string.quran_section_style), icon = MpIcons.Effects, tag = "quran-section-style") {
                                Looks(viewModel, arabic)
                                Fonts(viewModel)
                                MpChoiceRow(
                                    options = SHAPES,
                                    selected = form.aspect,
                                    label = { ltr("${it.w}:${it.h}") },
                                    onSelect = { viewModel.change(form.copy(aspect = it)) },
                                    tag = { "quran-aspect-${it.name}" },
                                    title = stringResource(R.string.quran_size),
                                    menu = false,
                                )
                                MpChoiceRow(
                                    options = listOf(NO_MEANING) + MEANING_BOOKS.map { it.id },
                                    selected = form.meaningId ?: NO_MEANING,
                                    label = { id ->
                                        meaningBook(id)?.let { if (arabic) it.nameAr else it.nameEn }
                                            ?: stringResource(R.string.quran_meaning_none)
                                    },
                                    onSelect = { viewModel.change(form.copy(meaningId = it.takeIf { id -> id != NO_MEANING })) },
                                    tag = { "quran-meaning-${it.ifEmpty { "none" }}" },
                                    title = stringResource(R.string.quran_meaning),
                                    menu = true,
                                )
                                if (form.meaningId != null) {
                                    Text(
                                        stringResource(R.string.quran_meaning_note),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MpColors.Muted,
                                    )
                                }
                            }
                            MpSection(stringResource(R.string.quran_section_options), icon = MpIcons.Adjust, tag = "quran-section-options") {
                                Switches(viewModel)
                            }
                            Credits()
                        }
                    }
                }
                Bottom(viewModel) { viewModel.create(projectName, arabic) }
            }
        }
    }

    when (picking) {
        PICK_SURAH -> SurahPicker(
            selected = form.surah,
            arabic = arabic,
            onPick = {
                viewModel.choose(it)
                picking = null
            },
            onDismiss = { picking = null },
        )

        PICK_FROM -> AyahPicker(
            title = stringResource(R.string.quran_from),
            ayat = 1..surah.ayat,
            selected = form.from,
            onPick = {
                viewModel.from(it)
                picking = null
            },
            onDismiss = { picking = null },
        )

        PICK_TO -> AyahPicker(
            title = stringResource(R.string.quran_to),
            ayat = viewModel.ends(form.surah, form.from),
            selected = form.to,
            onPick = {
                viewModel.to(it)
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
}

private const val PICK_SURAH = "surah"
private const val PICK_FROM = "from"
private const val PICK_TO = "to"

@Composable
private fun Preview(viewModel: QuranViewModel, arabic: Boolean, modifier: Modifier) {
    val form = viewModel.form
    val media = viewModel.media
    // The last picture stays while the next one is drawn.
    val picture by produceState<ImageBitmap?>(null, form, media, arabic) {
        value = viewModel.preview(form, media, arabic).asImageBitmap()
    }
    Box(modifier.background(Color.Black).testTag("quran-preview"), contentAlignment = Alignment.Center) {
        val shown = picture
        if (shown == null) {
            CircularProgressIndicator()
        } else {
            Image(
                shown,
                contentDescription = stringResource(R.string.quran_preview),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun Section(title: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
        Text(stringResource(title), style = MaterialTheme.typography.labelMedium, color = MpColors.Muted)
        content()
    }
}

@Composable
private fun Passage(viewModel: QuranViewModel, surah: SurahInfo, arabic: Boolean, pick: (String) -> Unit) {
    val form = viewModel.form
    Section(R.string.quran_surah) {
        OutlinedButton(
            onClick = { pick(PICK_SURAH) },
            modifier = Modifier.fillMaxWidth().heightIn(min = MpDimens.Touch).testTag("quran-surah"),
        ) {
            Text(
                "${surah.number}. ${if (arabic) surah.arabic else surah.english}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Text(stringResource(R.string.quran_ayat_count, surah.ayat), style = MaterialTheme.typography.labelMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            listOf(
                Triple(R.string.quran_from, form.from, PICK_FROM),
                Triple(R.string.quran_to, form.to, PICK_TO),
            ).forEach { (label, value, which) ->
                OutlinedButton(
                    onClick = { pick(which) },
                    modifier = Modifier.weight(1f).heightIn(min = MpDimens.Touch).testTag("quran-$which"),
                ) {
                    Text(stringResource(label), modifier = Modifier.weight(1f))
                    Text(ltr("$value"), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Text(
            stringResource(R.string.quran_range_hint, MAX_AYAT_PER_VIDEO),
            style = MaterialTheme.typography.labelSmall,
            color = MpColors.Muted,
        )
    }
}

@Composable
private fun Looks(viewModel: QuranViewModel, arabic: Boolean) {
    val form = viewModel.form
    Section(R.string.quran_look) {
        LazyRow(
            modifier = Modifier.testTag("quran-looks"),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            items(QURAN_LOOKS, key = { it.id }) { look ->
                LookCard(look, look.name.of(arabic), look.id == form.lookId) {
                    viewModel.change(form.copy(lookId = look.id))
                    if (look.ownMedia && viewModel.media.isEmpty()) viewModel.pickMedia()
                }
            }
        }
        if (form.look.ownMedia) {
            OutlinedButton(
                onClick = viewModel::pickMedia,
                modifier = Modifier.heightIn(min = MpDimens.Touch).testTag("quran-media"),
            ) {
                Text(stringResource(R.string.quran_pick_media))
            }
            if (viewModel.media.isNotEmpty()) {
                Text(
                    stringResource(R.string.quran_media_chosen, viewModel.media.size),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                stringResource(R.string.quran_media_note),
                style = MaterialTheme.typography.labelSmall,
                color = MpColors.Muted,
            )
        }
    }
}

@Composable
private fun LookCard(look: QuranLook, name: String, selected: Boolean, onClick: () -> Unit) {
    val picture by produceState<ImageBitmap?>(null, look.id) {
        value = withContext(Dispatchers.Default) { QuranArt.draw(look, LOOK_WIDTH, LOOK_WIDTH * 16 / 9).asImageBitmap() }
    }
    Column(
        Modifier
            .width(72.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag("quran-look-${look.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(MaterialTheme.shapes.medium)
                .background(MpColors.SurfaceHigh)
                .border(
                    if (selected) 3.dp else 1.dp,
                    if (selected) MpColors.VioletLight else MpColors.Outline,
                    MaterialTheme.shapes.medium,
                ),
            contentAlignment = Alignment.Center,
        ) {
            picture?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            if (look.ownMedia) Icon(MpIcons.Image, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
        Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private const val LOOK_WIDTH = 216

/** The fonts are told apart by how they write, not by their names. */
@Composable
private fun Fonts(viewModel: QuranViewModel) {
    val form = viewModel.form
    Section(R.string.quran_font) {
        LazyRow(
            modifier = Modifier.testTag("quran-fonts"),
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        ) {
            items(QuranFonts.all, key = { it.id }) { font ->
                val selected = font.id == form.font
                val sample by produceState<ImageBitmap?>(null, font.id) {
                    value = viewModel.fontSample(font.id)?.asImageBitmap()
                }
                val label = stringResource(R.string.quran_font_option, QuranFonts.all.indexOf(font) + 1)
                Box(
                    Modifier
                        .width(190.dp)
                        .height(60.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MpColors.SurfaceHigh)
                        .border(
                            if (selected) 3.dp else 1.dp,
                            if (selected) MpColors.VioletLight else MpColors.Outline,
                            MaterialTheme.shapes.medium,
                        )
                        .selectable(selected = selected, role = Role.RadioButton) {
                            viewModel.change(form.copy(font = font.id))
                        }
                        .semantics { contentDescription = label }
                        .testTag("quran-font-${font.id}"),
                    contentAlignment = Alignment.Center,
                ) {
                    sample?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize().padding(4.dp)) }
                }
            }
        }
    }
}

/** The user's own recording in place of a reciter: pick one, see which, or go back to the reciters. */
@Composable
private fun OwnRecitation(viewModel: QuranViewModel) {
    val recording = viewModel.ownRecitation
    Row(verticalAlignment = Alignment.CenterVertically) {
        MpIconAction(
            MpIcons.Mic,
            stringResource(R.string.quran_own_recitation),
            viewModel::pickRecitation,
            Modifier.testTag("quran-own-recitation"),
            style = if (recording == null) MpActionStyle.TONAL else MpActionStyle.PRIMARY,
        )
        Spacer(Modifier.width(MpDimens.SpaceS))
        Text(
            recording?.name ?: stringResource(R.string.quran_own_recitation),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (recording != null) {
            MpIconButton(
                MpIcons.Close,
                stringResource(R.string.quran_own_recitation_drop),
                viewModel::dropRecitation,
                Modifier.testTag("quran-own-recitation-drop"),
            )
        }
    }
    if (recording != null) {
        Text(
            stringResource(R.string.quran_own_recitation_note),
            style = MaterialTheme.typography.labelSmall,
            color = MpColors.Muted,
        )
    }
}

@Composable
private fun Switches(viewModel: QuranViewModel) {
    val form = viewModel.form
    Column {
        if (form.basmalaOffered) {
            Choice(R.string.quran_basmala, form.basmala, "quran-basmala") { viewModel.change(form.copy(basmala = it)) }
        }
        Choice(R.string.quran_surah_name, form.surahName, "quran-surah-name") { viewModel.change(form.copy(surahName = it)) }
        if (viewModel.ownRecitation == null) {
            Choice(R.string.quran_reciter_name, form.reciterName, "quran-reciter-name") {
                viewModel.change(form.copy(reciterName = it))
            }
        }
        Choice(R.string.quran_ayah_numbers, form.ayahNumbers, "quran-ayah-numbers") {
            viewModel.change(form.copy(ayahNumbers = it))
        }
    }
}

@Composable
private fun Choice(label: Int, value: Boolean, tag: String, change: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = value, role = Role.Switch, onValueChange = change)
            .heightIn(min = MpDimens.Touch)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = null)
    }
}

/** The licence of the text asks for its source to be named and linked. */
@Composable
internal fun Credits() {
    val links = LocalUriHandler.current
    Column {
        Text(stringResource(R.string.quran_credit_text), style = MaterialTheme.typography.labelSmall, color = MpColors.Muted)
        MpIconAction(MpIcons.OpenLink, ltr("tanzil.net"), { links.openUri("https://tanzil.net") })
        Text(stringResource(R.string.quran_credit_audio), style = MaterialTheme.typography.labelSmall, color = MpColors.Muted)
        Text(stringResource(R.string.quran_long_note), style = MaterialTheme.typography.labelSmall, color = MpColors.Muted)
    }
}

@Composable
private fun Bottom(viewModel: QuranViewModel, create: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL, vertical = MpDimens.SpaceS),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
    ) {
        viewModel.problem?.let { problem ->
            MpBanner(
                message = stringResource(
                    when (problem) {
                        QuranProblem.NO_MEDIA -> R.string.quran_need_media
                        QuranProblem.OFFLINE -> R.string.quran_offline
                        QuranProblem.STORAGE -> R.string.quran_storage
                        QuranProblem.SERVER -> R.string.quran_server
                        QuranProblem.MEANINGS -> R.string.quran_meaning_failed
                        QuranProblem.FAILED -> R.string.quran_failed
                    },
                ),
                onDismiss = viewModel::dismissProblem,
                isError = true,
                modifier = Modifier.testTag("quran-problem"),
            )
        }
        when (val step = viewModel.step) {
            is QuranStep.Downloading -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.quran_downloading, step.done, step.total),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).testTag("quran-progress"),
                    )
                    MpIconAction(
                        MpIcons.Close,
                        stringResource(R.string.common_cancel),
                        viewModel::cancel,
                        Modifier.testTag("quran-cancel"),
                    )
                }
                LinearProgressIndicator(
                    progress = { if (step.total > 0) step.done.toFloat() / step.total else 0f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            QuranStep.Building, is QuranStep.Created -> {
                Text(stringResource(R.string.quran_building), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }

            QuranStep.Editing, QuranStep.PickingMedia, QuranStep.PickingRecitation -> {
                val missing = viewModel.missing
                if (missing != null) {
                    Text(
                        if (missing == 0) {
                            stringResource(R.string.quran_on_device)
                        } else {
                            stringResource(R.string.quran_to_download, missing)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MpColors.Muted,
                    )
                }
                MpPrimaryButton(
                    text = stringResource(if (missing == 0) R.string.quran_create else R.string.quran_download_create),
                    onClick = create,
                    enabled = viewModel.text != null && missing != null,
                    modifier = Modifier.fillMaxWidth().testTag("quran-create"),
                    icon = MpIcons.Check,
                )
            }
        }
    }
}

@Composable
private fun SurahPicker(selected: Int, arabic: Boolean, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val found = SURAHS.filter { matches(it, query) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MpColors.Background) {
            Column(Modifier.systemBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onDismiss)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(40) },
                        label = { Text(stringResource(R.string.quran_surah_search)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).padding(end = MpDimens.SpaceL).testTag("surah-search"),
                    )
                }
                if (found.isEmpty()) {
                    Text(stringResource(R.string.quran_no_surah), modifier = Modifier.padding(MpDimens.SpaceL))
                }
                LazyColumn(Modifier.fillMaxSize().testTag("surah-list")) {
                    items(found, key = { it.number }) { surah ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (surah.number == selected) MpColors.SurfaceHigh else Color.Transparent)
                                .clickable(role = Role.Button) { onPick(surah.number) }
                                .heightIn(min = 56.dp)
                                .padding(horizontal = MpDimens.SpaceL)
                                .testTag("surah-${surah.number}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(ltr("${surah.number}"), color = MpColors.Muted, modifier = Modifier.width(44.dp))
                            Text(
                                if (arabic) surah.arabic else surah.english,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                stringResource(R.string.quran_ayat_count, surah.ayat),
                                style = MaterialTheme.typography.labelMedium,
                                color = MpColors.Muted,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Names are found however their hamzas, final letters and digits are typed. */
private fun matches(surah: SurahInfo, query: String): Boolean {
    val wanted = plain(query)
    if (wanted.isEmpty()) return true
    val number = wanted.toIntOrNull()
    if (number != null) return surah.number == number
    return wanted in plain(surah.arabic) || wanted in plain(surah.english)
}

private fun plain(text: String): String = buildString {
    for (char in text.trim().lowercase()) {
        when (char) {
            in 'ً'..'ْ', 'ـ', '-', '\'', ' ' -> Unit
            'أ', 'إ', 'آ', 'ٱ' -> append('ا')
            'ى' -> append('ي')
            'ة' -> append('ه')
            in '٠'..'٩' -> append('0' + (char - '٠'))
            else -> append(char)
        }
    }
}

@Composable
private fun AyahPicker(title: String, ayat: IntRange, selected: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = (selected - ayat.first).coerceAtLeast(0))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(56.dp),
                state = grid,
                modifier = Modifier.heightIn(max = 360.dp).testTag("ayah-grid"),
            ) {
                items(ayat.toList()) { ayah ->
                    Box(
                        Modifier
                            .padding(2.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(if (ayah == selected) MpColors.Violet else MpColors.SurfaceHigh)
                            .clickable(role = Role.Button) { onPick(ayah) }
                            .heightIn(min = MpDimens.Touch)
                            .testTag("ayah-$ayah"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(ltr("$ayah"))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
