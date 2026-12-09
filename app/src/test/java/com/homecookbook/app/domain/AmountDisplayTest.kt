package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountDisplayTest {
    private val twoPcs = Amount(2.0, MeasureUnit.PIECE)
    private val grams = Amount(340.0, MeasureUnit.GRAM)
    private val none = Amount(null, null)

    @Test fun `actual amount is shown first with the planned amount underneath`() {
        val shown = AmountDisplay.of(planned = twoPcs, actual = grams)
        assertEquals("340 g", shown.primary)
        assertEquals("planned 2 pcs", shown.secondary)
    }

    @Test fun `without an actual amount the first amount shows plainly`() {
        val shown = AmountDisplay.of(planned = twoPcs, actual = none)
        assertEquals("2 pcs", shown.primary)
        assertNull(shown.secondary)
    }

    @Test fun `planned note is dropped when it matches the actual amount`() {
        val shown = AmountDisplay.of(planned = grams, actual = grams)
        assertNull(shown.secondary)
    }

    @Test fun `actual only has no planned note`() {
        val shown = AmountDisplay.of(planned = none, actual = grams)
        assertEquals("340 g", shown.primary)
        assertNull(shown.secondary)
    }

    @Test fun `no amounts at all shows nothing`() {
        val shown = AmountDisplay.of(planned = none, actual = none)
        assertEquals("", shown.primary)
        assertNull(shown.secondary)
    }

    @Test fun `a to-taste actual wins over a planned quantity`() {
        val toTaste = Amount(null, MeasureUnit.TO_TASTE)
        val shown = AmountDisplay.of(planned = Amount(1.0, MeasureUnit.TEASPOON), actual = toTaste)
        assertEquals(toTaste.format(), shown.primary)
        assertEquals("planned 1 tsp", shown.secondary)
    }
}
