package com.montajpro.feature.text

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.montajpro.core.codec.ProjectCodec
import com.montajpro.core.model.SavedTextStyle
import com.montajpro.core.model.TextStyleSpec
import com.montajpro.ui.MpActionButton
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpDropdown
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpSection
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.R

/** Text looks kept on the phone, shared by every project. */
internal object TextStyleShelf {
    private const val FILE = "text_styles"
    private const val KEY = "styles"

    fun load(context: Context): List<SavedTextStyle> =
        ProjectCodec.decodeTextStyles(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null) ?: "[]")

    fun save(context: Context, styles: List<SavedTextStyle>) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY, ProjectCodec.encodeTextStyles(styles.take(SavedTextStyle.MOST))).apply()
    }
}

/** Keep this caption's look under a name, and give a kept look to this caption. */
@Composable
internal fun SavedStylesSection(style: TextStyleSpec, choose: (TextStyleSpec) -> Unit) {
    val context = LocalContext.current
    var styles by remember { mutableStateOf(TextStyleShelf.load(context)) }
    var naming by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<SavedTextStyle?>(null) }
    fun keep(list: List<SavedTextStyle>) {
        styles = list
        TextStyleShelf.save(context, list)
    }
    MpSection(
        stringResource(R.string.text_styles_title), icon = MpIcons.Bookmark, startOpen = false,
        summary = styles.size.takeIf { it > 0 }?.toString(), tag = "text-styles",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
            if (styles.isEmpty()) {
                Text(stringResource(R.string.text_styles_empty), style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
            } else {
                val current = picked?.takeIf { it in styles } ?: styles.first()
                MpDropdown(
                    options = styles,
                    selected = current,
                    label = { it.name },
                    onSelect = { picked = it },
                    modifier = Modifier.testTag("text-styles-pick"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS)) {
                    MpActionButton(
                        MpIcons.CopyStyle, stringResource(R.string.text_styles_use),
                        // The look only: the caption keeps its own place on the frame.
                        { choose(current.style.copy(posXPermille = style.posXPermille, posYPermille = style.posYPermille)) },
                        Modifier.testTag("text-styles-use"),
                    )
                    MpActionButton(
                        MpIcons.Trash, stringResource(R.string.text_styles_delete),
                        { keep(styles - current); picked = null },
                        Modifier.testTag("text-styles-delete"),
                    )
                }
            }
            MpActionButton(
                MpIcons.Plus, stringResource(R.string.text_styles_save), { naming = true },
                Modifier.testTag("text-styles-save"),
                enabled = styles.size < SavedTextStyle.MOST,
            )
        }
    }
    if (naming) {
        MpTextDialog(
            title = stringResource(R.string.text_styles_name),
            initial = stringResource(R.string.text_styles_default_name, styles.size + 1),
            onConfirm = { name ->
                naming = false
                val clean = name.trim().take(SavedTextStyle.MAX_NAME)
                if (clean.isNotEmpty()) {
                    val saved = SavedTextStyle(clean, style)
                    keep(listOf(saved) + styles.filterNot { it.name == clean })
                    picked = saved
                }
            },
            onDismiss = { naming = false },
        )
    }
}
