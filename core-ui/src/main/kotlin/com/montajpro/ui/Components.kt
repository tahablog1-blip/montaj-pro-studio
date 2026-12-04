@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.montajpro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun MpIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MpColors.OnSurface,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(MpDimens.Touch)) {
        Icon(icon, contentDescription = description, tint = if (enabled) tint else tint.copy(alpha = 0.35f))
    }
}

/** The single dominant action of a screen. */
@Composable
fun MpPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(MaterialTheme.shapes.medium)
            .background(MpColors.Identity)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = MpDimens.Touch)
            .padding(horizontal = MpDimens.SpaceL, vertical = MpDimens.SpaceS),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(MpDimens.SpaceS))
        }
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

/** Icon above label, used by every editor toolbar. */
@Composable
fun MpToolButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    val color = when {
        !enabled -> MpColors.Muted.copy(alpha = 0.4f)
        selected -> MpColors.VioletLight
        else -> MpColors.OnSurface
    }
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) MpColors.SurfaceHigh else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .widthIn(min = 68.dp)
            .heightIn(min = 56.dp)
            .padding(horizontal = MpDimens.SpaceS, vertical = MpDimens.SpaceXs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Text(label, color = color, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
fun MpEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(MpDimens.SpaceXl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = MpColors.VioletLight, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(MpDimens.SpaceM))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MpColors.Muted, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(MpDimens.SpaceL))
            action()
        }
    }
}

/** A horizontally scrolling single-choice row. */
@Composable
fun <T> MpChoiceRow(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: (T) -> Boolean = { true },
    tag: ((T) -> String)? = null,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                enabled = enabled(option),
                onClick = { onSelect(option) },
                label = { Text(label(option), maxLines = 1) },
                modifier = Modifier.heightIn(min = 40.dp).testTag(tag?.invoke(option).orEmpty()),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MpColors.Violet,
                    selectedLabelColor = Color.White,
                ),
            )
        }
    }
}

@Composable
fun MpLabeledSlider(
    label: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    valueText: String = value.toString(),
    onChangeFinished: () -> Unit = {},
    resetTo: Int? = null,
    enabled: Boolean = true,
) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            if (enabled && resetTo != null && value != resetTo) {
                TextButton(onClick = {
                    onChange(resetTo)
                    onChangeFinished()
                }) { Text(stringResource(R.string.common_reset)) }
            }
            // Isolated, so a bare number reads left to right and "0.5 ث" keeps its Arabic order.
            Text("\u2068$valueText\u2069", style = MaterialTheme.typography.labelMedium, color = MpColors.Muted)
        }
        Slider(
            value = value.toFloat().coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { onChange(Math.round(it)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            onValueChangeFinished = onChangeFinished,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
fun MpConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel, color = MpColors.Danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
fun MpTextDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = value, onValueChange = { value = it.take(80) }, singleLine = true, label = { Text(title) })
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value.trim()) }, enabled = value.isNotBlank()) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

/** Inline, dismissible message that says what happened. */
@Composable
fun MpBanner(message: String, onDismiss: () -> Unit, modifier: Modifier = Modifier, isError: Boolean = false) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MpColors.SurfaceHigh)
            .padding(start = MpDimens.SpaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (isError) MpIcons.Warning else MpIcons.Check,
            contentDescription = null,
            tint = if (isError) MpColors.Danger else MpColors.Success,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(MpDimens.SpaceS))
        Box(Modifier.weight(1f).padding(vertical = MpDimens.SpaceS)) {
            Text(message, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        MpIconButton(MpIcons.Close, stringResource(R.string.common_close), onDismiss)
    }
}
