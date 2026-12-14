package com.lastpaycheck.presentation.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.lastpaycheck.presentation.ui.components.GameWindow
import com.lastpaycheck.presentation.ui.components.LpHeading
import com.lastpaycheck.presentation.ui.components.LpHeadingLevel
import com.lastpaycheck.presentation.ui.components.gameWindow
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme

@Composable
internal fun EditorLayout(
    title: String,
    tag: String,
    preview: @Composable () -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val wide = gameWindow() != GameWindow.Compact
    val shortWindow = LocalConfiguration.current.screenHeightDp < 360
    Surface(Modifier.fillMaxSize(), color = LastPaycheckTheme.colors.background) {
        Column(Modifier.safeDrawingPadding().imePadding().padding(12.dp).testTag(tag)) {
            if (!shortWindow) LpHeading(title, LpHeadingLevel.Card)
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().clipToBounds().testTag("editor.viewport")
            ) {
                val previewLimit = maxHeight * 0.38f
                if (shortWindow) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .testTag("editor.controls"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LpHeading(title, LpHeadingLevel.Card)
                        preview()
                        content()
                    }
                } else if (wide && maxWidth >= 580.dp) {
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            Modifier.weight(
                                0.9f
                            ).fillMaxHeight().verticalScroll(rememberScrollState())
                        ) { preview() }
                        Column(
                            Modifier.weight(
                                1.1f
                            ).fillMaxHeight().verticalScroll(rememberScrollState())
                                .padding(bottom = 16.dp).testTag("editor.controls"),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = content
                        )
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(Modifier.fillMaxWidth().heightIn(max = previewLimit)) { preview() }
                        Column(
                            Modifier.weight(1f).verticalScroll(rememberScrollState())
                                .padding(bottom = 16.dp).testTag("editor.controls"),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = content
                        )
                    }
                }
            }
            Column(
                Modifier.fillMaxWidth().heightIn(
                    max = if (shortWindow) 64.dp else 160.dp
                ).clipToBounds()
                    .verticalScroll(rememberScrollState()).testTag("editor.footer"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = footer
            )
        }
    }
}
