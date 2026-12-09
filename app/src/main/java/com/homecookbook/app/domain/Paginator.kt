package com.homecookbook.app.domain

/** Something drawn on a page as one piece. [keepWithNext] keeps a section label with the row under it. */
data class Block(val height: Float, val keepWithNext: Boolean = false)

/** Decides which page each block goes on; blocks are never split (the caller splits long text first). */
object Paginator {
    /** Page index (0-based) for each block, in order. */
    fun place(blocks: List<Block>, pageHeight: Float): List<Int> {
        var page = 0
        var used = 0f
        return blocks.mapIndexed { i, block ->
            val next = blocks.getOrNull(i + 1)
            val withNext = if (block.keepWithNext && next != null) block.height + next.height else block.height
            // A label whose next block would never fit on any page just goes where it fits itself.
            val needed = if (withNext <= pageHeight) withNext else block.height
            if (used > 0f && used + needed > pageHeight) {
                page++
                used = 0f
            }
            used += block.height
            page
        }
    }
}
