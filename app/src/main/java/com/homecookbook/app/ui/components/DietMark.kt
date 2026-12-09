package com.homecookbook.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.homecookbook.app.domain.Diet

private val VegGreen = Color(0xFF0B8A3C)
private val NonVegBrown = Color(0xFF8A3A12)

/**
 * The Indian food mark: a green square with a dot for veg, a brown square with a triangle for non-veg. Always on
 * white, like on a packet, so it reads the same on photos and in dark mode. [description] null when text beside it
 * already says Veg or Non-veg.
 */
@Composable
fun DietMark(diet: Diet, modifier: Modifier = Modifier, size: Dp = 14.dp, description: String? = diet.label) {
    val color = if (diet == Diet.VEG) VegGreen else NonVegBrown
    Canvas(modifier.size(size).semantics { if (description != null) contentDescription = description }) {
        val side = this.size.minDimension
        val corner = CornerRadius(side * 0.14f)
        val stroke = (side * 0.1f).coerceAtLeast(1.dp.toPx())
        drawRoundRect(Color.White, cornerRadius = corner)
        drawRoundRect(
            color,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(side - stroke, side - stroke),
            cornerRadius = corner,
            style = Stroke(stroke),
        )
        if (diet == Diet.VEG) {
            drawCircle(color, radius = side * 0.22f, center = Offset(side / 2, side / 2))
        } else {
            val path = Path().apply {
                moveTo(side * 0.5f, side * 0.27f)
                lineTo(side * 0.75f, side * 0.71f)
                lineTo(side * 0.25f, side * 0.71f)
                close()
            }
            drawPath(path, color)
        }
    }
}
