package com.homecookbook.app.domain

/**
 * Something drawn on a page as one piece. [keepWithNext] keeps it with the block after it: a section label with the
 * row under it, or a label, a part title and the part's first row all together.
 */
data class Block(val height: Float, val keepWithNext: Boolean = false)

/** Decides which page each block goes on; blocks are never split (the caller splits long text first). */
object Paginator {
    /** Page index (0-based) for each block, in order. */
    fun place(blocks: List<Block>, pageHeight: Float): List<Int> {
        var page = 0
        var used = 0f
        return blocks.mapIndexed { i, block ->
            // The block and the blocks it is kept with (a label, a part title, the first row), as many as fit on one
            // page together: a run that would never fit on any page keeps what it can and the rest follows.
            var needed = block.height
            var last = i
            while (blocks[last].keepWithNext && last + 1 < blocks.size && needed + blocks[last + 1].height <= pageHeight) {
                needed += blocks[++last].height
            }
            if (used > 0f && used + needed > pageHeight) {
                page++
                used = 0f
            }
            used += block.height
            page
        }
    }
}
