package com.lastpaycheck.presentation

import com.lastpaycheck.presentation.ui.components.GameWindow
import com.lastpaycheck.presentation.ui.components.contentColumns
import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveLayoutTest {
    @Test fun compactAlwaysUsesOneColumn() {
        assertEquals(1, contentColumns(GameWindow.Compact, 411f, 1f))
    }

    @Test fun mediumKeepsReadableSingleColumn() {
        assertEquals(1, contentColumns(GameWindow.Medium, 700f, 1f))
    }

    @Test fun expandedUsesSeparatePanesWhenSpaceAllows() {
        assertEquals(2, contentColumns(GameWindow.Expanded, 1000f, 1f))
    }

    @Test fun enlargedTextCollapsesNarrowPanesWithoutChangingFontScale() {
        assertEquals(1, contentColumns(GameWindow.Expanded, 800f, 2f))
        assertEquals(2, contentColumns(GameWindow.Expanded, 1200f, 2f))
    }
}
