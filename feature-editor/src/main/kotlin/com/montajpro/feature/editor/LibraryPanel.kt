package com.montajpro.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.montajpro.core.model.MediaKind
import com.montajpro.core.time.TimeFormat
import com.montajpro.ui.MpChoiceRow
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpDropdown
import com.montajpro.ui.MpIconButton
import com.montajpro.ui.MpIcons
import com.montajpro.ui.MpTextDialog
import com.montajpro.ui.R

/** What the list shows: every item, or only those with enough stars. */
private enum class StarFilter(val least: Int, val label: Int) {
    ALL(0, R.string.library_all),
    THREE(3, R.string.library_three_stars),
    FIVE(5, R.string.library_five_stars),
}

/** Clips kept for every project, with stars and tags to find them; tap one to add it at the playhead. */
@Composable
internal fun LibraryPanel(
    items: List<LibraryItem>,
    onAdd: (LibraryItem) -> Unit,
    onRemove: (LibraryItem) -> Unit,
    onUpdate: (LibraryItem) -> Unit,
    onClose: () -> Unit,
) {
    var stars by remember { mutableStateOf(StarFilter.ALL) }
    var tag by remember { mutableStateOf<String?>(null) }
    var tagging by remember { mutableStateOf<LibraryItem?>(null) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MpDimens.SpaceL).padding(bottom = MpDimens.SpaceL).testTag("library-panel"),
        verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.library_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onClose, Modifier.testTag("panel-close"))
        }
        if (items.isEmpty()) {
            Text(stringResource(R.string.library_empty), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
            return@Column
        }
        MpChoiceRow(
            options = StarFilter.entries,
            selected = stars,
            label = { stringResource(it.label) },
            onSelect = { stars = it },
            tag = { "library-stars-${it.name.lowercase()}" },
        )
        val tags = items.flatMap { it.tags }.distinct().sorted()
        if (tags.isNotEmpty()) {
            val all = stringResource(R.string.library_all_tags)
            MpDropdown(
                options = listOf<String?>(null) + tags,
                selected = tag,
                label = { it ?: all },
                onSelect = { tag = it },
                modifier = Modifier.testTag("library-tag-filter"),
                title = stringResource(R.string.library_tag_filter),
            )
        }
        val shown = items.filter { it.stars >= stars.least && (tag == null || tag in it.tags) }
        if (shown.isEmpty()) {
            Text(stringResource(R.string.library_none_match), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            shown.forEachIndexed { i, item ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("library-$i")) {
                    Row(
                        Modifier.fillMaxWidth().clickable { onAdd(item) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
                    ) {
                        val icon = when {
                            item.isPart -> MpIcons.Split
                            item.media.kind == MediaKind.VIDEO -> MpIcons.Video
                            item.media.kind == MediaKind.IMAGE -> MpIcons.Image
                            else -> MpIcons.Music
                        }
                        Icon(icon, contentDescription = null, tint = MpColors.Muted)
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            val partOf = stringResource(R.string.library_part_of, item.media.name)
                            val details = buildList {
                                if (item.lengthUs > 0) add(TimeFormat.short(item.lengthUs))
                                if (item.isPart) add(partOf)
                                if (item.tags.isNotEmpty()) add(item.tags.joinToString("، "))
                            }
                            if (details.isNotEmpty()) {
                                Text(details.joinToString(" · "), color = MpColors.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                        }
                        MpIconButton(MpIcons.Tag, stringResource(R.string.library_tags), { tagging = item }, Modifier.testTag("library-tag-$i"))
                        MpIconButton(MpIcons.Trash, stringResource(R.string.library_remove), { onRemove(item) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (n in 1..5) {
                            MpIconButton(
                                if (n <= item.stars) MpIcons.StarFull else MpIcons.Star,
                                stringResource(R.string.library_rate, n),
                                // Tapping the stars it already has takes them off.
                                { onUpdate(item.copy(stars = if (item.stars == n) 0 else n)) },
                                Modifier.size(36.dp).testTag("library-star-$i-$n"),
                            )
                        }
                    }
                }
            }
        }
    }
    tagging?.let { item ->
        MpTextDialog(
            title = stringResource(R.string.library_tags_hint),
            initial = item.tags.joinToString("، "),
            onConfirm = {
                tagging = null
                onUpdate(item.copy(tags = LibraryItem.parseTags(it)))
            },
            onDismiss = { tagging = null },
        )
    }
}
