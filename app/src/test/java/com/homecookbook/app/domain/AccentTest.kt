package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** The colours a person can pick for buttons, tabs and highlights must all stay readable, light and dark. */
class AccentTest {

    /** WCAG relative luminance of an ARGB colour. */
    private fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val c = ((argb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun contrast(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun assertReadable(what: String, a: Long, b: Long) {
        val ratio = contrast(a, b)
        assertTrue("$what: contrast ${"%.2f".format(ratio)} is below 4.5", ratio >= 4.5)
    }

    @Test fun `green keeps the look the app had before colours could change`() {
        val g = Accent.GREEN
        assertEquals(
            listOf(0xFF1E5B3A, 0xFFEAF2EC, 0xFF4C7A5E, 0xFF8FC9A3, 0xFF0D2618, 0xFF1F3327),
            listOf(g.light, g.lightTint, g.lightSaved, g.dark, g.onDark, g.darkTint),
        )
    }

    @Test fun `there are a few colours to pick from, each with its own name`() {
        assertTrue(Accent.entries.size in 4..8)
        assertEquals(Accent.entries.size, Accent.entries.map { it.label }.toSet().size)
    }

    @Test fun `every colour is readable in light mode`() {
        for (a in Accent.entries) {
            assertReadable("${a.label}: white text on a button", 0xFFFFFFFF, a.light)
            assertReadable("${a.label}: coloured text on the white page", a.light, 0xFFFFFFFF)
            assertReadable("${a.label}: coloured text on its tinted chip", a.light, a.lightTint)
            assertReadable("${a.label}: the Saved note on the white page", a.lightSaved, 0xFFFFFFFF)
        }
    }

    @Test fun `every colour is readable in dark mode`() {
        for (a in Accent.entries) {
            assertReadable("${a.label}: dark text on a button", a.onDark, a.dark)
            assertReadable("${a.label}: coloured text on the dark page", a.dark, DARK_PAGE)
            assertReadable("${a.label}: coloured text on its tinted chip", a.dark, a.darkTint)
        }
    }

    private companion object {
        const val DARK_PAGE = 0xFF121412
    }
}
