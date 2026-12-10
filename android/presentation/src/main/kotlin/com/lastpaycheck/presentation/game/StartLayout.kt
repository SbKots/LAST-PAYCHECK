package com.lastpaycheck.presentation.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lastpaycheck.presentation.ui.components.GameWindow
import com.lastpaycheck.presentation.ui.components.gameWindow
import com.lastpaycheck.presentation.ui.theme.LastPaycheckTheme

@Composable
internal fun StartLayout(
    poster: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val wide = gameWindow() != GameWindow.Compact
    Surface(Modifier.fillMaxSize(), color = LastPaycheckTheme.colors.background) {
        BoxWithConstraints(Modifier.safeDrawingPadding().padding(16.dp)) {
            if (wide && maxWidth >= 580.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = poster
                    )
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content
                    )
                }
            } else {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    poster()
                    content()
                }
            }
        }
    }
}
