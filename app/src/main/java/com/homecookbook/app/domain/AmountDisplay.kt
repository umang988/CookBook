package com.homecookbook.app.domain

/**
 * How one ingredient line's amounts are shown: the actual amount when it has been entered, with the planned
 * one under it ("planned 2 pcs"); until then the planned amount, plainly.
 */
data class AmountDisplay(val primary: String, val secondary: String?) {
    companion object {
        fun of(planned: Amount, actual: Amount): AmountDisplay =
            if (!actual.isEmpty) {
                val note = if (!planned.isEmpty && planned != actual) "planned ${planned.format()}" else null
                AmountDisplay(actual.format(), note)
            } else {
                AmountDisplay(if (planned.isEmpty) "" else planned.format(), null)
            }
    }
}
