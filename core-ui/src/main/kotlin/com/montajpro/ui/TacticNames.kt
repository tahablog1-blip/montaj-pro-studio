package com.montajpro.ui

import com.montajpro.core.tactics.TacticKind
import com.montajpro.core.tactics.TacticSpec
import com.montajpro.core.tactics.ZoneForm

/** What a tactical element is, in a word: used on the timeline and in the studio's list. */
val TacticSpec.kindRes: Int
    get() = when (kind) {
        TacticKind.CIRCLE -> R.string.tactics_kind_ring
        TacticKind.ARROW -> R.string.tactics_kind_arrow
        TacticKind.LINE -> R.string.tactics_kind_line
        TacticKind.ZONE -> if (zone == ZoneForm.FRAME) R.string.tactics_kind_frame else R.string.tactics_kind_zone
        TacticKind.TAG -> R.string.tactics_kind_tag
        TacticKind.SPOTLIGHT -> R.string.tactics_kind_spotlight
        TacticKind.LABEL -> R.string.tactics_kind_label
    }
