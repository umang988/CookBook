package com.homecookbook.app.domain

/** Starting units in the ingredient picker, so most lines need no unit change at all. */
object DefaultUnits {
    private val byCategory = mapOf(
        "vegetable" to MeasureUnit.PIECE,
        "aromatic" to MeasureUnit.PIECE,
        "fruit" to MeasureUnit.PIECE,
        "egg" to MeasureUnit.PIECE,
        "leafy_green" to MeasureUnit.HANDFUL,
        "herb" to MeasureUnit.HANDFUL,
        "whole_spice" to MeasureUnit.TEASPOON,
        "ground_spice" to MeasureUnit.TEASPOON,
        "sweetener" to MeasureUnit.TEASPOON,
        "souring" to MeasureUnit.TEASPOON,
        "pantry" to MeasureUnit.TEASPOON,
        "dal" to MeasureUnit.KATORI,
        "grain" to MeasureUnit.KATORI,
        "flour" to MeasureUnit.CUP,
        "nut_seed" to MeasureUnit.TABLESPOON,
        "dried_fruit" to MeasureUnit.TABLESPOON,
        "oil_fat" to MeasureUnit.TABLESPOON,
        "meat" to MeasureUnit.GRAM,
        "seafood" to MeasureUnit.GRAM,
        "pasta_noodle" to MeasureUnit.GRAM,
        "bread" to MeasureUnit.PIECE,
        "cheese" to MeasureUnit.GRAM,
        "tofu" to MeasureUnit.GRAM,
        "sauce" to MeasureUnit.TABLESPOON,
        "pickle" to MeasureUnit.TABLESPOON,
        "baking" to MeasureUnit.TEASPOON,
        "drink" to MeasureUnit.MILLILITRE,
    )

    fun planned(category: String?): MeasureUnit? = category?.let(byCategory::get)

    /** Once perfected, people weigh things; keep the planned unit only if it was already a real measure. */
    fun actual(planned: MeasureUnit?): MeasureUnit =
        planned?.takeIf { it.type == UnitType.WEIGHT || it.type == UnitType.VOLUME } ?: MeasureUnit.GRAM
}
