package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StepTextTest {
    @Test fun `Enter at the end starts a new empty step`() {
        assertEquals(StepEdit(listOf("Boil", ""), focus = 1), StepText.apply(listOf("x"), 0, "Boil\n"))
    }

    @Test fun `Enter in the middle moves the rest into the next step`() {
        assertEquals(StepEdit(listOf("Boil", "potatoes", "b"), focus = 1), StepText.apply(listOf("a", "b"), 0, "Boil\n potatoes"))
    }

    @Test fun `pasted lines become separate steps`() {
        assertEquals(StepEdit(listOf("Boil", "Fry", "Serve"), focus = 2), StepText.apply(listOf(""), 0, "Boil\r\nFry\nServe"))
    }

    @Test fun `ordinary typing just replaces the step`() {
        assertEquals(StepEdit(listOf("ab"), focus = null), StepText.apply(listOf("a"), 0, "ab"))
    }

    @Test fun `typing just past the last step adds one`() {
        assertEquals(StepEdit(listOf("Boil"), focus = null), StepText.apply(emptyList(), 0, "Boil"))
    }

    @Test fun `after Enter the cursor sits at the start of the moved text`() {
        assertEquals(0, StepText.cursorInLast("Boil the water\n add salt", 15))
        assertEquals(0, StepText.cursorInLast("Boil\n", 5))
    }

    @Test fun `after pasted lines the cursor sits after the last pasted one`() {
        assertEquals(5, StepText.cursorInLast("Boil\r\nFry\nServe", 15))
    }

    @Test fun `an index out of range changes nothing`() {
        assertEquals(StepEdit(listOf("a"), focus = null), StepText.apply(listOf("a"), 5, "z"))
    }
}
