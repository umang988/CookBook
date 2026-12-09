package com.homecookbook.app.ui.components

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.ui.unit.dp

/** The widest a column of text and fields gets; past it lines are too long to read. Upright phones never reach it. */
val ReadableWidth = 640.dp

/**
 * Held sideways: wider than tall, and wide enough for two columns. Screens use the width there (tiles, photo
 * beside the text) instead of stretching the upright layout, which would be taller than the screen.
 */
fun BoxWithConstraintsScope.isSideways(): Boolean = maxWidth > maxHeight && maxWidth >= 600.dp
