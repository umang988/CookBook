package com.homecookbook.app.domain

/** The steps after an edit, and which step should get the cursor (null: leave focus alone). */
data class StepEdit(val steps: List<String>, val focus: Int?)

/** Method steps are typed one after another: Enter (or pasted lines) starts the next step. */
object StepText {
    fun apply(steps: List<String>, index: Int, text: String): StepEdit {
        if (index !in 0..steps.size) return StepEdit(steps, null)
        val parts = text.replace("\r", "").split('\n')
        val first = parts.first()
        val rest = parts.drop(1).map { it.trimStart() }
        val updated = steps.toMutableList()
        if (index == steps.size) updated += first else updated[index] = first
        updated.addAll(index + 1, rest)
        return StepEdit(updated, if (rest.isEmpty()) null else index + rest.size)
    }

    /**
     * Where the cursor lands in the last step [apply] makes from [text], typed with the cursor at [cursor]: after
     * Enter, at the start of the moved text; after pasted lines, just after the last one.
     */
    fun cursorInLast(text: String, cursor: Int): Int {
        val typed = text.substring(0, cursor.coerceIn(0, text.length)).replace("\r", "")
        val lastBreak = typed.lastIndexOf('\n')
        if (lastBreak < 0) return typed.length
        val last = text.replace("\r", "").substringAfterLast('\n')
        val trimmed = last.length - last.trimStart().length // apply() trims the new step's leading spaces
        return (typed.length - lastBreak - 1 - trimmed).coerceAtLeast(0)
    }
}
