package com.lastpaycheck.presentation.ui.components

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowWidthSizeClass
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme

enum class GameWindow { Compact, Medium, Expanded }

@Composable
fun gameNavigationUsesRail(): Boolean {
    val configuration = LocalConfiguration.current
    return gameWindow() != GameWindow.Compact ||
        (
            configuration.screenHeightDp < 360 &&
                configuration.screenWidthDp > configuration.screenHeightDp
            )
}

val LocalContentHeight = staticCompositionLocalOf { 420.dp }

@Composable
fun gameWindow(): GameWindow {
    val windowContext = LocalActivity.current ?: LocalContext.current
    var widthClass: WindowWidthSizeClass = WindowWidthSizeClass.COMPACT
    CompositionLocalProvider(LocalContext provides windowContext) {
        widthClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    }
    return when (widthClass) {
        WindowWidthSizeClass.EXPANDED -> GameWindow.Expanded
        WindowWidthSizeClass.MEDIUM -> GameWindow.Medium
        else -> GameWindow.Compact
    }
}

fun contentColumns(window: GameWindow, availableDp: Float, fontScale: Float): Int =
    if (window == GameWindow.Expanded && availableDp >= 680 * fontScale.coerceIn(1f, 1.4f)) 2 else 1

/**
 * Places the same composed children in one or two measured columns for the current window.
 * [twoPane] disables splitting for forms; [maxContentWidth] bounds long text on wide displays.
 * Large text may select one column, but the system font scale itself is never reduced.
 */
@Composable
fun AdaptiveColumn(
    modifier: Modifier = Modifier,
    twoPane: Boolean = true,
    maxContentWidth: Dp = 1360.dp,
    spacing: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val window = gameWindow()
    val fontScale = LocalDensity.current.fontScale
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = maxContentWidth).fillMaxWidth()) {
            Layout(content = { content() }, modifier = Modifier.testTag("layout.$window")) {
                    children, constraints ->
                val gap = spacing.roundToPx()
                val columns = if (twoPane) {
                    contentColumns(
                        window,
                        constraints.maxWidth / density,
                        fontScale
                    )
                } else {
                    1
                }
                val width = (constraints.maxWidth - gap * (columns - 1)) / columns
                val items = children.map { it.measure(Constraints(maxWidth = width)) }
                val split = if (columns == 1) {
                    items.size
                } else {
                    val total = items.sumOf { it.height + gap }
                    (1 until items.size).minByOrNull { index ->
                        val sum = items.take(index).sumOf { it.height + gap }
                        kotlin.math.abs(total - 2 * sum)
                    } ?: items.size
                }
                val left = items.take(
                    split
                ).sumOf { it.height + gap }.let { (it - gap).coerceAtLeast(0) }
                val right = items.drop(
                    split
                ).sumOf { it.height + gap }.let { (it - gap).coerceAtLeast(0) }
                layout(constraints.maxWidth, maxOf(left, right)) {
                    var y = 0
                    items.forEachIndexed { index, item ->
                        if (index == split) y = 0
                        item.placeRelative(if (index < split) 0 else width + gap, y)
                        y += item.height + gap
                    }
                }
            }
        }
    }
}

/**
 * Measures one stable navigation host followed by its navigation controls.
 * Compact uses bottom controls; wider windows reserve a side rail without duplicating ViewModels.
 */
@Composable
fun AdaptiveNavigation(content: @Composable ColumnScope.() -> Unit) {
    val rail = gameNavigationUsesRail()
    Column(
        Modifier.fillMaxSize().background(LastPaycheckTheme.colors.background)
            .safeDrawingPadding().consumeWindowInsets(WindowInsets.safeDrawing)
    ) {
        Layout(content = { content() }, modifier = Modifier.testTag("navigation.$rail")) {
                children, constraints ->
            val navWidth = 80.dp.roundToPx().coerceAtMost(constraints.maxWidth)
            val navigation = children.getOrNull(1)?.measure(
                if (rail) {
                    Constraints.fixed(navWidth, constraints.maxHeight)
                } else {
                    constraints.copy(minHeight = 0)
                }
            )
            val bodyWidth = constraints.maxWidth - if (rail) navigation?.width ?: 0 else 0
            val bodyHeight = constraints.maxHeight - if (rail) 0 else navigation?.height ?: 0
            val body = children.firstOrNull()?.measure(
                Constraints.fixed(bodyWidth, bodyHeight.coerceAtLeast(0))
            )
            layout(constraints.maxWidth, constraints.maxHeight) {
                body?.placeRelative(if (rail) navigation?.width ?: 0 else 0, 0)
                navigation?.placeRelative(0, if (rail) 0 else body?.height ?: 0)
            }
        }
    }
}
