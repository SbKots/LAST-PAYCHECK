package com.lastpaycheck.presentation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

@Composable
internal fun AdaptiveActionRow(
    labels: List<String>,
    leadingIcon: Boolean = false,
    content: @Composable (Modifier) -> Unit
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelLarge
    val textWidth = labels.maxOf {
        measurer.measure(AnnotatedString(it), style, softWrap = false).size.width
    }
    val minimum = with(density) { textWidth.toDp() } + if (leadingIcon) 96.dp else 40.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < minimum * labels.size + 8.dp * (labels.size - 1)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                content(Modifier.weight(1f))
            }
        }
    }
}
