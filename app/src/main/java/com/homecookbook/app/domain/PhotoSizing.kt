package com.homecookbook.app.domain

import kotlin.math.max
import kotlin.math.roundToInt

data class Size(val width: Int, val height: Int)

/** Photos are stored with their long side at most a set size, which keeps backups small. */
object PhotoSizing {
    fun fit(width: Int, height: Int, maxSide: Int): Size {
        val longSide = max(width, height)
        if (longSide <= maxSide) return Size(width, height)
        val scale = maxSide.toDouble() / longSide
        return Size((width * scale).roundToInt(), (height * scale).roundToInt())
    }

    /** For BitmapFactory: decode at 1/n size while keeping the long side at or above [maxSide]. */
    fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
        var sample = 1
        while (max(width, height) / (sample * 2) >= maxSide) sample *= 2
        return sample
    }
}
