package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountTest {

    @Test fun `unit code lookup returns the unit and its type`() {
        assertEquals(MeasureUnit.KATORI, MeasureUnit.fromCode("katori"))
        assertEquals(UnitType.WEIGHT, MeasureUnit.fromCode("g")!!.type)
        assertEquals(UnitType.HOME, MeasureUnit.fromCode("pinch")!!.type)
        assertNull(MeasureUnit.fromCode("furlong"))
    }

    @Test fun `whole numbers format without decimals`() {
        assertEquals("340 g", Amount(340.0, MeasureUnit.GRAM).format())
        assertEquals("2 pcs", Amount(2.0, MeasureUnit.PIECE).format())
    }

    @Test fun `common kitchen fractions format as fraction glyphs`() {
        assertEquals("1½ tbsp", Amount(1.5, MeasureUnit.TABLESPOON).format())
        assertEquals("¼ tsp", Amount(0.25, MeasureUnit.TEASPOON).format())
        assertEquals("⅓ cup", Amount(1.0 / 3, MeasureUnit.CUP).format())
    }

    @Test fun `other decimals keep up to two places`() {
        assertEquals("1.35 kg", Amount(1.35, MeasureUnit.KILOGRAM).format())
        assertEquals("0.6 l", Amount(0.6, MeasureUnit.LITRE).format())
    }

    @Test fun `to taste has no number`() {
        assertEquals("to taste", Amount(null, MeasureUnit.TO_TASTE).format())
    }

    @Test fun `amount without unit is just the number`() {
        assertEquals("3", Amount(3.0, null).format())
    }

    @Test fun `an amount is empty when it has neither number nor unit`() {
        assertTrue(Amount(null, null).isEmpty)
        assertFalse(Amount(null, MeasureUnit.TO_TASTE).isEmpty)
    }
}
