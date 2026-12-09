package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultUnitsTest {
    @Test fun `planned amounts start in the unit people usually guess in`() {
        assertEquals(MeasureUnit.PIECE, DefaultUnits.planned("vegetable"))
        assertEquals(MeasureUnit.TEASPOON, DefaultUnits.planned("ground_spice"))
        assertEquals(MeasureUnit.KATORI, DefaultUnits.planned("dal"))
        assertEquals(MeasureUnit.HANDFUL, DefaultUnits.planned("herb"))
        assertEquals(MeasureUnit.GRAM, DefaultUnits.planned("meat"))
    }

    @Test fun `world tabs start in the unit people guess in`() {
        assertEquals(MeasureUnit.GRAM, DefaultUnits.planned("pasta_noodle"))
        assertEquals(MeasureUnit.PIECE, DefaultUnits.planned("bread"))
        assertEquals(MeasureUnit.GRAM, DefaultUnits.planned("cheese"))
        assertEquals(MeasureUnit.GRAM, DefaultUnits.planned("tofu"))
        assertEquals(MeasureUnit.TABLESPOON, DefaultUnits.planned("sauce"))
        assertEquals(MeasureUnit.TABLESPOON, DefaultUnits.planned("pickle"))
        assertEquals(MeasureUnit.TEASPOON, DefaultUnits.planned("baking"))
        assertEquals(MeasureUnit.MILLILITRE, DefaultUnits.planned("drink"))
    }

    @Test fun `unknown or user-made ingredients have no default`() {
        assertNull(DefaultUnits.planned(null))
        assertNull(DefaultUnits.planned("something_new"))
    }

    @Test fun `actual amounts default to grams unless the plan was already measured`() {
        assertEquals(MeasureUnit.GRAM, DefaultUnits.actual(planned = MeasureUnit.PIECE))
        assertEquals(MeasureUnit.GRAM, DefaultUnits.actual(planned = MeasureUnit.KATORI))
        assertEquals(MeasureUnit.GRAM, DefaultUnits.actual(planned = null))
        assertEquals(MeasureUnit.TABLESPOON, DefaultUnits.actual(planned = MeasureUnit.TABLESPOON))
        assertEquals(MeasureUnit.MILLILITRE, DefaultUnits.actual(planned = MeasureUnit.MILLILITRE))
    }
}
