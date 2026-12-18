package com.montajpro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The tags of the options a closed menu holds, so a test can open the right menu. */
val MpChoiceTags = SemanticsPropertyKey<List<String>>("MpChoiceTags")
private var SemanticsPropertyReceiver.choiceTags by MpChoiceTags

/**
 * One choice among several. Up to three short options stay as chips that wrap onto a new line;
 * more become a menu that opens downwards, so no row ever runs off the screen.
 * [menu] forces either form: tabs stay chips, long lists always fold into a menu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> MpChoiceRow(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
    tag: ((T) -> String)? = null,
    menu: Boolean? = null,
    title: String? = null,
) {
    if (menu ?: (options.size > 3)) {
        MpDropdown(options, selected, label, onSelect, modifier, enabled, tag, title)
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
        if (title != null) Text(title, style = MaterialTheme.typography.labelMedium, color = MpColors.Muted)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
            verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    enabled = enabled(option),
                    onClick = { onSelect(option) },
                    label = { Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.heightIn(min = 40.dp).testTag(tag?.invoke(option).orEmpty()),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MpColors.Violet,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }
    }
}

/** A labelled field that shows the current choice and opens the full list under it. */
@Composable
fun <T> MpDropdown(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
    tag: ((T) -> String)? = null,
    title: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    val names = options.map { label(it) }
    val current = options.indexOf(selected).takeIf { it >= 0 }?.let { names[it] }
        ?: androidx.compose.ui.res.stringResource(R.string.choice_none)
    val tags = tag?.let { t -> options.map(t) }.orEmpty()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs)) {
        if (title != null) Text(title, style = MaterialTheme.typography.labelMedium, color = MpColors.Muted)
        Box {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MpColors.Surface)
                    .border(BorderStroke(1.dp, if (open) MpColors.Violet else MpColors.Outline), MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button) { open = true }
                    .semantics {
                        choiceTags = tags
                        stateDescription = current
                    }
                    .testTag(tags.firstOrNull()?.let { "${it.substringBeforeLast('-')}-menu" }.orEmpty())
                    .padding(horizontal = MpDimens.SpaceM, vertical = MpDimens.SpaceS),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
            ) {
                Text(
                    current,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (options.contains(selected)) MpColors.OnSurface else MpColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                val turn by animateFloatAsState(if (open) 180f else 0f, label = "menu-arrow")
                Icon(MpIcons.ChevronDown, contentDescription = null, tint = MpColors.Muted, modifier = Modifier.size(20.dp).rotate(turn))
            }
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                modifier = Modifier.heightIn(max = 360.dp),
            ) {
                options.forEachIndexed { i, option ->
                    val on = option == selected
                    DropdownMenuItem(
                        text = {
                            Text(
                                names[i],
                                color = if (on) MpColors.VioletLight else MpColors.OnSurface,
                                style = if (on) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge,
                            )
                        },
                        onClick = {
                            open = false
                            onSelect(option)
                        },
                        enabled = enabled(option),
                        trailingIcon = if (on) {
                            { Icon(MpIcons.Check, contentDescription = null, tint = MpColors.VioletLight) }
                        } else null,
                        modifier = Modifier.testTag(tags.getOrNull(i).orEmpty()),
                    )
                }
            }
        }
    }
}

/**
 * A card with a title that folds its content away. Pages are built from these, so a long page
 * reads as a short list of headings and opens only what is being changed.
 */
@Composable
fun MpSection(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    startOpen: Boolean = true,
    summary: String? = null,
    tag: String? = null,
    content: @Composable () -> Unit,
) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MpColors.Surface)
            .border(1.dp, MpColors.Outline.copy(alpha = 0.6f), MaterialTheme.shapes.large),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { open = !open }
                .testTag(tag?.let { "$it-header" }.orEmpty())
                .padding(horizontal = MpDimens.SpaceL, vertical = MpDimens.SpaceM),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = MpColors.VioletLight, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (!open && summary != null) {
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MpColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val turn by animateFloatAsState(if (open) 180f else 0f, label = "section-arrow")
            Icon(MpIcons.ChevronDown, contentDescription = null, tint = MpColors.Muted, modifier = Modifier.size(20.dp).rotate(turn))
        }
        AnimatedVisibility(open) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag(tag.orEmpty())
                    .padding(start = MpDimens.SpaceL, end = MpDimens.SpaceL, bottom = MpDimens.SpaceL),
                verticalArrangement = Arrangement.spacedBy(MpDimens.SpaceM),
            ) { content() }
        }
    }
}

/** Two words side by side: what a setting is, and its switch or value at the far end. */
@Composable
fun MpSettingRow(label: String, modifier: Modifier = Modifier, note: String? = null, trailing: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = MpDimens.SpaceM)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MpColors.Muted)
        }
        trailing()
    }
}
