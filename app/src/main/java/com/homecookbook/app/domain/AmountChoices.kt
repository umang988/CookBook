package com.homecookbook.app.domain

/** What the amount picker offers as one-tap choices, so most amounts need no keyboard. */
object AmountChoices {
    private val common = listOf(
        MeasureUnit.GRAM, MeasureUnit.PIECE, MeasureUnit.TEASPOON,
        MeasureUnit.TABLESPOON, MeasureUnit.KATORI,
    )

    /** Five units plus "more…" fit one row on a phone (as in the mockup); six wrapped "more…" onto its own line. */
    private const val ROW = 5

    /** One row of likely units: the ingredient's usual unit first, then the everyday ones. */
    fun units(default: MeasureUnit?): List<MeasureUnit> = (listOfNotNull(default) + common).distinct().take(ROW)

    /** Everything else, shown only after "more…", in the usual unit order. */
    fun moreUnits(default: MeasureUnit?): List<MeasureUnit> = MeasureUnit.entries - units(default).toSet()

    /** Numbers that make sense for the unit: grams come in fifties, spoons and pieces in ones. */
    fun quickNumbers(unit: MeasureUnit?): List<Double> = when {
        unit != null && !unit.takesQuantity -> emptyList()
        unit == MeasureUnit.GRAM || unit == MeasureUnit.MILLILITRE -> listOf(50.0, 100.0, 200.0, 250.0, 500.0)
        unit == MeasureUnit.KILOGRAM || unit == MeasureUnit.LITRE -> listOf(0.5, 1.0, 1.5, 2.0)
        else -> listOf(0.5, 1.0, 2.0, 3.0, 4.0)
    }
}
