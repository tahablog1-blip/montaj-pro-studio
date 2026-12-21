package com.montajpro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Tabs that are words only, with no box around them: the chosen one is bright and has a bar under
 * it. They sit on one line that scrolls sideways when there are more than fit.
 */
@Composable
fun <T> MpTextTabs(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    tag: ((T) -> String)? = null,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceXs),
        verticalAlignment = Alignment.Bottom,
    ) {
        options.forEach { option ->
            MpTextTab(
                text = label(option),
                selected = option == selected,
                onClick = { onSelect(option) },
                modifier = Modifier.testTag(tag?.invoke(option).orEmpty()),
            )
        }
    }
}

/** One word tab; [selected] draws it bright with a bar under the word. */
@Composable
fun MpTextTab(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var wordWidth by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    Column(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Text(
            text,
            maxLines = 1,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MpColors.OnSurface else MpColors.Muted,
            modifier = Modifier.onSizeChanged { wordWidth = it.width },
        )
        Box(
            Modifier
                .padding(top = 6.dp)
                .width(with(density) { wordWidth.toDp() })
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) MpColors.Violet else Color.Transparent),
        )
    }
}

/** A thin line under a row of word tabs, so the row reads as one bar. */
@Composable
fun MpTabsDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MpColors.Muted.copy(alpha = 0.25f)))
}
