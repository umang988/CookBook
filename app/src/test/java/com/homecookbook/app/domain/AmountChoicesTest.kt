package com.homecookbook.app.domain

import com.homecookbook.app.domain.MeasureUnit.GRAM
import com.homecookbook.app.domain.MeasureUnit.HANDFUL
import com.homecookbook.app.domain.MeasureUnit.KATORI
import com.homecookbook.app.domain.MeasureUnit.KILOGRAM
import com.homecookbook.app.domain.MeasureUnit.LITRE
import com.homecookbook.app.domain.MeasureUnit.MILLILITRE
import com.homecookbook.app.domain.MeasureUnit.PIECE
import com.homecookbook.app.domain.MeasureUnit.TABLESPOON
import com.homecookbook.app.domain.MeasureUnit.TEASPOON
import com.homecookbook.app.domain.MeasureUnit.TO_TASTE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountChoicesTest {
    @Test fun `the likely units are one row of five, starting with the ingredient's own unit`() {
        assertEquals(listOf(PIECE, GRAM, TEASPOON, TABLESPOON, KATORI), AmountChoices.units(PIECE))
        assertEquals(listOf(HANDFUL, GRAM, PIECE, TEASPOON, TABLESPOON), AmountChoices.units(HANDFUL))
        assertEquals(listOf(GRAM, PIECE, TEASPOON, TABLESPOON, KATORI), AmountChoices.units(null))
    }

    @Test fun `more units holds every other unit`() {
        listOf(null, PIECE, HANDFUL, TO_TASTE).forEach { default ->
            val all = AmountChoices.units(default) + AmountChoices.moreUnits(default)
            assertEquals(MeasureUnit.entries.toSet(), all.toSet())
            assertEquals(MeasureUnit.entries.size, all.size)
        }
        assertTrue(TO_TASTE in AmountChoices.moreUnits(PIECE))
    }

    @Test fun `quick numbers suit the unit`() {
        val grams = listOf(50.0, 100.0, 200.0, 250.0, 500.0)
        assertEquals(grams, AmountChoices.quickNumbers(GRAM))
        assertEquals(grams, AmountChoices.quickNumbers(MILLILITRE))
        assertEquals(listOf(0.5, 1.0, 1.5, 2.0), AmountChoices.quickNumbers(KILOGRAM))
        assertEquals(listOf(0.5, 1.0, 1.5, 2.0), AmountChoices.quickNumbers(LITRE))
        assertEquals(emptyList<Double>(), AmountChoices.quickNumbers(TO_TASTE))
        assertEquals(listOf(0.5, 1.0, 2.0, 3.0, 4.0), AmountChoices.quickNumbers(PIECE))
        assertEquals(listOf(0.5, 1.0, 2.0, 3.0, 4.0), AmountChoices.quickNumbers(null))
    }
}
