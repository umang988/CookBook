package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuantityTextTest {
    @Test fun `plain and comma decimals are read`() {
        assertEquals(2.0, QuantityText.parse("2")!!, 1e-9)
        assertEquals(1.5, QuantityText.parse(" 1.5 ")!!, 1e-9)
        assertEquals(1.5, QuantityText.parse("1,5")!!, 1e-9)
    }

    @Test fun `kitchen fractions are read`() {
        assertEquals(0.5, QuantityText.parse("1/2")!!, 1e-9)
        assertEquals(1.25, QuantityText.parse("1 1/4")!!, 1e-9)
        assertEquals(1.5, QuantityText.parse("1½")!!, 1e-9)
        assertEquals(0.75, QuantityText.parse("¾")!!, 1e-9)
    }

    @Test fun `blank or nonsense gives nothing`() {
        assertNull(QuantityText.parse(""))
        assertNull(QuantityText.parse("lots"))
        assertNull(QuantityText.parse("1/0"))
        assertNull(QuantityText.parse("-2"))
    }

    @Test fun `numbers are written back plainly for editing`() {
        assertEquals("2", QuantityText.forEditing(2.0))
        assertEquals("1.5", QuantityText.forEditing(1.5))
        assertEquals("0.33", QuantityText.forEditing(1.0 / 3))
        assertEquals("", QuantityText.forEditing(null))
    }
}

class ListEditingTest {
    @Test fun `moving an item shifts the others`() {
        assertEquals(listOf("b", "a", "c"), listOf("a", "b", "c").moved(0, 1))
        assertEquals(listOf("c", "a", "b"), listOf("a", "b", "c").moved(2, 0))
    }

    @Test fun `moving out of range leaves the list alone`() {
        assertEquals(listOf("a", "b"), listOf("a", "b").moved(1, 2))
        assertEquals(listOf("a", "b"), listOf("a", "b").moved(0, -1))
    }
}

class PhotoCleanupTest {
    @Test fun `photos still in the draft are never deleted`() {
        // "c" was picked while the save of ["a"] was running: it isn't saved yet, but it must survive.
        assertEquals(setOf("b"), PhotoCleanup.afterAutosave(known = setOf("a", "b", "c"), saved = listOf("a"), current = listOf("a", "c")))
    }
}
