@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.montajpro.feature.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.montajpro.ui.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.unit.dp
import com.montajpro.core.engine.BRAND_OPACITY_RANGE
import com.montajpro.core.engine.BRAND_SIZE_RANGE
import com.montajpro.core.engine.BrandCorner
import com.montajpro.core.engine.BrandKit
import com.montajpro.ui.CaptionFonts
import com.montajpro.ui.CaptionTypefaces
import com.montajpro.ui.MpColorChoice
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpLabeledSlider
import com.montajpro.ui.MpPrimaryButton
import com.montajpro.ui.UserFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun Header(title: Int, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
    }
}

/** A row of small choices, each shown as a pill, the chosen one filled. */
@Composable
private fun <T> Pills(options: List<Pair<T, String>>, selected: T, tag: String, onSelect: (T) -> Unit) {
    // Pills wrap onto a new line rather than running off the screen.
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
    ) {
        for ((value, label) in options) {
            val chosen = value == selected
            Box(
                Modifier
                    .background(
                        if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.shapes.small,
                    )
                    .clickable { onSelect(value) }
                    .padding(horizontal = MpDimens.SpaceM, vertical = MpDimens.SpaceXs)
                    .testTag("$tag-$value"),
            ) {
                Text(
                    label,
                    color = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
internal fun BrandPanel(
    brand: BrandKit,
    onLogo: (Uri) -> Unit,
    onRemoveLogo: () -> Unit,
    onChange: (BrandKit) -> Unit,
    onApply: () -> Unit,
    onClose: () -> Unit,
) {
    val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onLogo(uri)
    }
    var draft by remember(brand) { mutableStateOf(brand) }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MpDimens.SpaceL)
            .testTag("brand-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Header(R.string.brand_title, onClose)
        Text(stringResource(R.string.brand_note), style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            val logo = brand.logo
            val thumb = remember(logo?.uri) {
                logo?.uri?.let { Uri.parse(it).path }?.let { runCatching { android.graphics.BitmapFactory.decodeFile(it) }.getOrNull() }
            }
            Box(
                Modifier.size(56.dp).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) {
                    Image(thumb.asImageBitmap(), stringResource(R.string.brand_logo), Modifier.size(52.dp))
                } else {
                    Icon(MpIcons.Image, null, tint = MaterialTheme.colorScheme.outline)
                }
            }
            MpIconButton(
                MpIcons.Image,
                stringResource(R.string.brand_logo_pick),
                { pickLogo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                Modifier.testTag("brand-logo-pick"),
            )
            if (logo != null) {
                MpIconButton(MpIcons.Trash, stringResource(R.string.brand_logo_remove), onRemoveLogo, Modifier.testTag("brand-logo-remove"))
            }
        }
        Text(stringResource(R.string.brand_corner), style = MaterialTheme.typography.labelLarge)
        Pills(
            listOf(
                BrandCorner.TOP_END to stringResource(R.string.brand_corner_top_right),
                BrandCorner.TOP_START to stringResource(R.string.brand_corner_top_left),
                BrandCorner.BOTTOM_END to stringResource(R.string.brand_corner_bottom_right),
                BrandCorner.BOTTOM_START to stringResource(R.string.brand_corner_bottom_left),
            ),
            draft.corner,
            "brand-corner",
        ) { draft = draft.copy(corner = it); onChange(draft) }
        MpLabeledSlider(
            label = stringResource(R.string.brand_size),
            value = draft.sizePercent,
            range = BRAND_SIZE_RANGE,
            onChange = { draft = draft.copy(sizePercent = it) },
            onChangeFinished = { onChange(draft) },
            valueText = "${draft.sizePercent}%",
        )
        MpLabeledSlider(
            label = stringResource(R.string.brand_opacity),
            value = draft.opacityPercent,
            range = BRAND_OPACITY_RANGE,
            onChange = { draft = draft.copy(opacityPercent = it) },
            onChangeFinished = { onChange(draft) },
            valueText = "${draft.opacityPercent}%",
        )
        Text(stringResource(R.string.brand_font), style = MaterialTheme.typography.labelLarge)
        FontPills(draft.font) { draft = draft.copy(font = it); onChange(draft) }
        MpColorChoice(
            tag = "brand-text",
            label = stringResource(R.string.brand_text_color),
            current = draft.textArgb,
            allowNone = false,
            onChoose = { draft = draft.copy(textArgb = it); onChange(draft) },
            onDrag = { draft = draft.copy(textArgb = it) },
            onDragEnd = { onChange(draft) },
        )
        MpColorChoice(
            tag = "brand-accent",
            label = stringResource(R.string.brand_accent_color),
            current = draft.accentArgb,
            allowNone = false,
            onChoose = { draft = draft.copy(accentArgb = it); onChange(draft) },
            onDrag = { draft = draft.copy(accentArgb = it) },
            onDragEnd = { onChange(draft) },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.brand_restyle), Modifier.weight(1f))
            Switch(
                draft.restyleCaptions,
                { draft = draft.copy(restyleCaptions = it); onChange(draft) },
                Modifier.testTag("brand-restyle"),
            )
        }
        MpPrimaryButton(
            text = stringResource(R.string.brand_apply),
            onClick = onApply,
            icon = MpIcons.Brand,
            modifier = Modifier.fillMaxWidth().padding(bottom = MpDimens.SpaceL).testTag("brand-apply"),
        )
    }
}

/** Every caption font, each written in itself. */
@Composable
private fun FontPills(selected: String, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    val userFonts by UserFonts.fonts.collectAsState()
    val fonts = remember(userFonts) { CaptionFonts.all }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
    ) {
        for (font in fonts) {
            val family = remember(font.id) { FontFamily(Typeface(CaptionTypefaces.load(context, font, bold = false))) }
            val chosen = font.id == selected
            Box(
                Modifier
                    .border(
                        if (chosen) 2.dp else 1.dp,
                        if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        MaterialTheme.shapes.small,
                    )
                    .clickable { onSelect(font.id) }
                    .padding(horizontal = MpDimens.SpaceM, vertical = MpDimens.SpaceXs)
                    .testTag("brand-font-${font.id}"),
            ) {
                Text(font.label, fontFamily = family)
            }
        }
    }
}

@Composable
internal fun CoverPanel(
    frame: Bitmap?,
    brand: BrandKit,
    onSave: (CoverSpec) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf("") }
    var subtitle by rememberSaveable { mutableStateOf("") }
    var layout by rememberSaveable { mutableStateOf(CoverLayout.BOTTOM) }
    var size by rememberSaveable { mutableStateOf(CoverSize.VERTICAL) }
    val spec = CoverSpec(title, subtitle, layout, size)
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(frame, spec, brand) {
        val source = frame ?: return@LaunchedEffect
        preview = withContext(Dispatchers.Default) {
            runCatching { CoverMaker.render(context, source, spec, brand, scale = 0.25f) }.getOrNull()
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = MpDimens.SpaceL)
            .testTag("cover-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Header(R.string.cover_title, onClose)
        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 200.dp), contentAlignment = Alignment.Center) {
            val shown = preview
            if (frame == null) {
                Text(stringResource(R.string.cover_no_frame), style = MaterialTheme.typography.bodySmall)
            } else if (shown != null) {
                Image(shown.asImageBitmap(), stringResource(R.string.cover_preview), Modifier.heightIn(max = 200.dp).testTag("cover-preview"))
            }
        }
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(80) },
            label = { Text(stringResource(R.string.cover_heading)) },
            modifier = Modifier.fillMaxWidth().testTag("cover-heading"),
        )
        OutlinedTextField(
            value = subtitle,
            onValueChange = { subtitle = it.take(40) },
            label = { Text(stringResource(R.string.cover_subtitle)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("cover-subtitle"),
        )
        Pills(
            listOf(
                CoverLayout.BOTTOM to stringResource(R.string.cover_layout_bottom),
                CoverLayout.CENTER to stringResource(R.string.cover_layout_center),
                CoverLayout.TOP to stringResource(R.string.cover_layout_top),
            ),
            layout,
            "cover-layout",
        ) { layout = it }
        Pills(
            listOf(
                CoverSize.VERTICAL to stringResource(R.string.cover_size_vertical),
                CoverSize.WIDE to stringResource(R.string.cover_size_wide),
                CoverSize.SQUARE to stringResource(R.string.cover_size_square),
            ),
            size,
            "cover-size",
        ) { size = it }
        MpPrimaryButton(
            text = stringResource(R.string.cover_save),
            onClick = { onSave(spec) },
            icon = MpIcons.Download,
            enabled = frame != null && (title.isNotBlank() || subtitle.isNotBlank()),
            modifier = Modifier.fillMaxWidth().padding(bottom = MpDimens.SpaceL).testTag("cover-save"),
        )
    }
}
