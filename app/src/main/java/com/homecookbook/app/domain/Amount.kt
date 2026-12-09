package com.homecookbook.app.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

enum class UnitType(val label: String) {
    WEIGHT("Weight"),
    VOLUME("Volume"),
    COUNT("Count"),
    HOME("Home & loose"),
}

/** Every unit belongs to exactly one [UnitType]; the unit's [code] is what gets stored. */
enum class MeasureUnit(
    val code: String,
    val label: String,
    val type: UnitType,
    val pickerLabel: String = label,
) {
    GRAM("g", "g", UnitType.WEIGHT),
    KILOGRAM("kg", "kg", UnitType.WEIGHT),
    MILLILITRE("ml", "ml", UnitType.VOLUME),
    LITRE("l", "l", UnitType.VOLUME),
    TEASPOON("tsp", "tsp", UnitType.VOLUME),
    TABLESPOON("tbsp", "tbsp", UnitType.VOLUME),
    CUP("cup", "cup", UnitType.VOLUME),
    PIECE("pcs", "pcs", UnitType.COUNT),
    CLOVE("clove", "clove", UnitType.COUNT),
    SLICE("slice", "slice", UnitType.COUNT),
    KATORI("katori", "katori", UnitType.HOME),
    GLASS("glass", "glass", UnitType.HOME),
    HANDFUL("handful", "handful", UnitType.HOME, pickerLabel = "handful (mutthi)"),
    PINCH("pinch", "pinch", UnitType.HOME),
    TO_TASTE("to_taste", "to taste", UnitType.HOME);

    /** Units like "to taste" never carry a number. */
    val takesQuantity: Boolean get() = this != TO_TASTE

    companion object {
        private val byCode = entries.associateBy { it.code }
        fun fromCode(code: String?): MeasureUnit? = code?.let(byCode::get)
    }
}

data class Amount(val qty: Double?, val unit: MeasureUnit?) {
    val isEmpty: Boolean get() = qty == null && unit == null

    fun format(): String {
        if (unit != null && !unit.takesQuantity) return unit.label
        val number = qty?.let(::formatQuantity)
        return listOfNotNull(number, unit?.label).joinToString(" ")
    }

    companion object {
        val NONE = Amount(null, null)
    }
}

private val fractionGlyphs = listOf(
    0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½", 2.0 / 3 to "⅔", 0.75 to "¾",
)

/** 2 → "2", 1.5 → "1½", 0.25 → "¼", 1.35 → "1.35". */
fun formatQuantity(value: Double): String {
    val whole = floor(value)
    val fraction = value - whole
    if (fraction < 0.005) return whole.roundToLong().toString()
    if (fraction > 0.995) return (whole + 1).roundToLong().toString()
    fractionGlyphs.firstOrNull { abs(it.first - fraction) < 0.01 }?.let { (_, glyph) ->
        return if (whole == 0.0) glyph else "${whole.roundToLong()}$glyph"
    }
    return String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}
