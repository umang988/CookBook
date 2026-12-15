package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class PaginatorTest {
    private fun blocks(vararg heights: Float) = heights.map { Block(it) }

    @Test fun `blocks that fit share the first page`() {
        assertEquals(listOf(0, 0, 0), Paginator.place(blocks(100f, 100f, 100f), 842f - 96f))
    }

    @Test fun `a block that doesn't fit moves whole to the next page`() {
        assertEquals(listOf(0, 1), Paginator.place(blocks(500f, 300f), 700f))
    }

    @Test fun `a section label moves with the block after it`() {
        assertEquals(listOf(0, 1, 1), Paginator.place(listOf(Block(600f), Block(30f, keepWithNext = true), Block(100f)), 700f))
    }

    @Test fun `a label, a part title and the first row move together`() {
        // The label and the title would fit at the bottom of the first page, the row would not: all three move.
        val blocks = listOf(Block(600f), Block(30f, keepWithNext = true), Block(30f, keepWithNext = true), Block(50f))
        assertEquals(listOf(0, 1, 1, 1), Paginator.place(blocks, 700f))
    }

    @Test fun `a kept-together run taller than a page is still placed, nothing dropped`() {
        val blocks = listOf(Block(100f), Block(30f, keepWithNext = true), Block(30f, keepWithNext = true), Block(900f), Block(50f))
        assertEquals(listOf(0, 0, 0, 1, 2), Paginator.place(blocks, 700f))
        // Only kept-with-next blocks, the last with nothing after it.
        assertEquals(listOf(0, 1, 1), Paginator.place(List(3) { Block(300f, keepWithNext = true) }, 700f))
    }

    @Test fun `a block taller than a page starts its own page`() {
        assertEquals(listOf(0, 1, 2), Paginator.place(blocks(100f, 900f, 50f), 700f))
    }
}
