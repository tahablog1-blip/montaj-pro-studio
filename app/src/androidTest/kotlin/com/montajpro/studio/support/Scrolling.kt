package com.montajpro.studio.support

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performScrollTo

/**
 * Scrolls a node into view when it sits in a scrolling list. Chips that wrap onto a new line and
 * menus at the top of a page have nothing to scroll, and are already on screen.
 */
fun SemanticsNodeInteraction.scrollToIfCan(): SemanticsNodeInteraction = try {
    performScrollTo()
} catch (e: AssertionError) {
    this
} catch (e: IllegalStateException) {
    this
}
