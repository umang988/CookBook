package com.homecookbook.app.data.importer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The instructions and answer shape sent to Gemini. The schema mirrors `ImportAnswer` / `AnswerIngredient`. */
object ImportPrompt {
    fun text(ingredientNames: List<String>, stateNames: List<String>, reworded: Boolean): String = buildString {
        appendLine("Read the one recipe in this file (the first one if there are several). If there is no recipe, answer found=false.")
        appendLine("Copy text exactly as written, in its own language. Never invent, translate or correct anything.")
        appendLine("For each ingredient line: set listName to a name copied exactly from the Ingredient list below, or \"\" if none fits. Only pick the same ingredient, allowing dropped describing words (size, salted/unsalted, fresh), never a different product.")
        appendLine("unit is one of: g kg ml l tsp tbsp cup pcs clove slice katori glass handful pinch to_taste, or \"\". Counted things without a unit use pcs.")
        appendLine("prep holds words from the Prep words list below where they fit the line.")
        appendLine("extra is anything on the line that the other fields did not capture.")
        appendLine("optional is true only when the line marks the ingredient as optional, such as \"(optional)\" or \"optional:\"; then leave that word out of name and extra.")
        appendLine("If an amount is a range or not a single number, set quantity to 0 and put the amount as written in extra.")
        appendLine("written is the ingredient line exactly as in the file.")
        appendLine("description is the introduction text, if any.")
        appendLine("steps has one entry per numbered step or paragraph, in order.")
        appendLine("notes holds everything else worth keeping: yield, pan or tin size, tips, storage.")
        appendLine("servings is a whole number, or 0 when unclear.")
        appendLine("part is the heading this ingredient line sits under, as its short name (\"For the dough:\" gives \"Dough\"), or \"\" when the line is under no heading. The list's own title (such as \"Ingredients\") is not a heading.")
        if (reworded) {
            appendLine("Write the description and the steps in your own words, but keep every amount, temperature, time and ingredient. Keep the file's language; do not translate.")
        }
        appendLine()
        appendLine("Ingredient list:")
        ingredientNames.forEach { appendLine(it) }
        appendLine()
        appendLine("Prep words:")
        stateNames.forEach { appendLine(it) }
    }

    private fun type(name: String) = buildJsonObject { put("type", name) }
    private fun strings() = buildJsonObject {
        put("type", "array")
        put("items", type("string"))
    }

    private fun obj(fields: Map<String, JsonObject>) = buildJsonObject {
        put("type", "object")
        put("properties", JsonObject(fields))
        put("required", JsonArray(fields.keys.map { JsonPrimitive(it) }))
    }

    val schema: JsonObject = obj(
        linkedMapOf(
            "found" to type("boolean"),
            "name" to type("string"),
            "description" to type("string"),
            "servings" to type("integer"),
            "steps" to strings(),
            "notes" to type("string"),
            "ingredients" to buildJsonObject {
                put("type", "array")
                put(
                    "items",
                    obj(
                        linkedMapOf(
                            "written" to type("string"),
                            "name" to type("string"),
                            "listName" to type("string"),
                            "quantity" to type("number"),
                            "unit" to type("string"),
                            "prep" to strings(),
                            "extra" to type("string"),
                            "part" to type("string"),
                            "optional" to type("boolean"),
                        ),
                    ),
                )
            },
        ),
    )
}
