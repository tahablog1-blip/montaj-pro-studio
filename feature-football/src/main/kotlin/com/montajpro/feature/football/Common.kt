package com.montajpro.feature.football

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.montajpro.core.graphics.GraphicRanges
import com.montajpro.ui.CaptionFonts
import com.montajpro.ui.CaptionTypefaces
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIconAction
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = modifier.padding(top = MpDimens.SpaceS))
}

@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MpColors.Muted, modifier = modifier)
}

@Composable
internal fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    number: Boolean = false,
    maxLength: Int = GraphicRanges.MAX_TEXT,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { typed ->
            val kept = if (number) typed.filter { it.isDigit() }.take(maxLength) else typed.take(maxLength)
            onChange(kept)
        },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        modifier = modifier,
    )
}

/** Arabic keyboards type their own digits. */
internal fun toNumber(text: String): Int =
    text.mapNotNull { if (it.isDigit()) Character.digit(it, 10) else null }
        .take(6)
        .fold(0) { total, digit -> total * 10 + digit }

@Composable
internal fun Stepper(
    label: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tag: String = "",
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        MpIconButton(
            MpIcons.Minus,
            stringResource(R.string.fb_decrease, label),
            { onChange((value - 1).coerceIn(range)) },
            Modifier.testTag("$tag-minus"),
            enabled = value > range.first,
        )
        Text(
            "\u2066$value\u2069",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.width(36.dp).testTag("$tag-value"),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        MpIconButton(
            MpIcons.Plus,
            stringResource(R.string.fb_increase, label),
            { onChange((value + 1).coerceIn(range)) },
            Modifier.testTag("$tag-plus"),
            enabled = value < range.last,
        )
    }
}

@Composable
internal fun SwitchLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = MpDimens.Touch).clickable(role = Role.Switch) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = label })
    }
}

/** A picture from the app's own storage, read off the main thread. */
@Composable
internal fun rememberFileImage(path: String): ImageBitmap? {
    val image by produceState<ImageBitmap?>(null, path) {
        value = if (path.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 256) sample *= 2
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }
        }
    }
    return image
}

/** A crest or photo: what is there, and buttons to choose another or take it away. */
@Composable
internal fun PictureLine(
    label: String,
    path: String,
    chooseLabel: String,
    onChoose: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = "",
) {
    val image = rememberFileImage(path)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(MpDimens.Touch)
                .clip(MaterialTheme.shapes.small)
                .background(MpColors.SurfaceHigh)
                .border(1.dp, MpColors.Outline, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                Image(image, contentDescription = label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else {
                Icon(MpIcons.Image, contentDescription = null, tint = MpColors.Muted)
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = MpDimens.SpaceS)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
                MpIconAction(MpIcons.Gallery, chooseLabel, onChoose, Modifier.testTag("$tag-choose"))
                if (path.isNotBlank()) {
                    MpIconAction(MpIcons.Trash, stringResource(R.string.fb_remove_picture), onRemove)
                }
            }
        }
    }
}

/**
 * One photo picker for a whole screen. The screen says what it is picking for with a key, which
 * comes back with the picture even if the screen was rebuilt in between.
 */
@Composable
internal fun rememberPicturePicker(
    viewModel: FootballViewModel,
    onFailed: () -> Unit,
    onPicked: (key: String, path: String) -> Unit,
): (key: String) -> Unit {
    var wanted by rememberSaveable { mutableStateOf("") }
    val picked by rememberUpdatedState(onPicked)
    val failed by rememberUpdatedState(onFailed)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        val key = wanted
        if (uri != null && key.isNotEmpty()) {
            viewModel.importPicture(uri) { path -> if (path == null) failed() else picked(key, path) }
        }
    }
    return { key ->
        wanted = key
        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}

/**
 * Fonts shown by their own letters; the names are only for screen readers.
 *
 * @param current null means "the match's font" when [followLabel] offers that choice.
 */
@Composable
internal fun FontStrip(current: String?, onSelect: (String?) -> Unit, followLabel: String? = null) {
    val context = LocalContext.current
    val sample = stringResource(R.string.fb_font_sample)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS), modifier = Modifier.testTag("fb-fonts")) {
        if (followLabel != null) {
            item {
                FontTile(followLabel, null, followLabel, current == null) { onSelect(null) }
            }
        }
        items(CaptionFonts.all, key = { it.id }) { font ->
            val family = remember(font) { FontFamily(Typeface(CaptionTypefaces.load(context, font, true))) }
            FontTile(sample, family, font.label, current == font.id) { onSelect(font.id) }
        }
    }
}

@Composable
private fun FontTile(text: String, family: FontFamily?, description: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(MpDimens.Touch)
            .clip(MaterialTheme.shapes.medium)
            .background(if (isSelected) MpColors.SurfaceHigh else MpColors.Surface)
            .border(
                if (isSelected) 2.dp else 1.dp,
                if (isSelected) MpColors.VioletLight else MpColors.Outline,
                MaterialTheme.shapes.medium,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = isSelected
            }
            .padding(horizontal = MpDimens.SpaceM),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontFamily = family, fontSize = 18.sp, maxLines = 1)
    }
}

/** "4.5 ث", kept in order inside either language. */
@Composable
internal fun seconds(tenths: Int): String =
    stringResource(R.string.fb_seconds, "\u2066${tenths / 10}.${tenths % 10}\u2069")
