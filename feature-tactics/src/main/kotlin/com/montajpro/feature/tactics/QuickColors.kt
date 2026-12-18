package com.montajpro.feature.tactics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.montajpro.ui.MpColors
import com.montajpro.ui.MpDimens
import com.montajpro.ui.MpIcons
import com.montajpro.ui.R

/** The colours a team's shirts and the marks on a pitch are most often drawn in. */
internal val QUICK_COLORS = listOf(
    0xFFFFD60A.toInt(),
    0xFFE5383B.toInt(),
    0xFF3A86FF.toInt(),
    0xFFFFFFFF.toInt(),
    0xFF2DC653.toInt(),
    0xFFFF8C00.toInt(),
    0xFFB15CFF.toInt(),
    0xFF111111.toInt(),
)

/**
 * A row of colours chosen with one tap. With [allowNone] the first circle means "the tool's own
 * colour", for new elements.
 */
@Composable
internal fun QuickColors(
    current: Int?,
    tag: String,
    allowNone: Boolean,
    onChoose: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = MpDimens.SpaceM, vertical = MpDimens.SpaceXs).testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(MpDimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (allowNone) {
            val own = stringResource(R.string.tactics_color_own)
            Dot(Color.Transparent, current == null, "$tag-none", own) { onChoose(null) }
        }
        val name = stringResource(R.string.tactics_color_pick)
        QUICK_COLORS.forEachIndexed { index, color ->
            Dot(Color(color), current == color, "$tag-$index", "$name ${index + 1}") { onChoose(color) }
        }
    }
}

@Composable
private fun Dot(color: Color, chosen: Boolean, tag: String, name: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .border(if (chosen) 3.dp else 1.dp, if (chosen) MpColors.VioletLight else MpColors.Muted, CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(if (color == Color.Transparent) MpColors.SurfaceHigh else color)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = name
                selected = chosen
            }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        if (color == Color.Transparent) {
            Icon(MpIcons.Reset, contentDescription = null, tint = MpColors.OnSurface, modifier = Modifier.size(16.dp))
        }
    }
}
