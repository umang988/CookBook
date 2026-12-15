package com.homecookbook.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.homecookbook.app.ui.theme.extra

private val Margin = 20.dp
private val Width = 2.dp
private val Gap = 14.dp

/**
 * Marks a row as one of a part's ingredients: a thin line in the accent's colour at the page margin, down the
 * row's full height (neighbouring rows join into one line), with the row's content starting [gap] after it: 14 dp,
 * or 0 for a row that fills the gap itself (the editor's drag dots, so they are wider to grab).
 */
fun Modifier.partLine(gap: Dp = Gap): Modifier = composed {
    val color = MaterialTheme.extra.partLine
    drawBehind {
        val width = Width.toPx()
        val x = if (layoutDirection == LayoutDirection.Ltr) Margin.toPx() else size.width - Margin.toPx() - width
        drawRect(color, topLeft = Offset(x, 0f), size = Size(width, size.height))
    }.padding(start = Margin + Width + gap)
}
