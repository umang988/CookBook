package com.homecookbook.app.domain

import kotlinx.serialization.Serializable

/** What Gemini returns for a recipe file; every field has a default so a short answer still parses. */
@Serializable
data class ImportAnswer(
    val found: Boolean = false,
    val name: String = "",
    val description: String = "",
    val servings: Int = 0,
    val steps: List<String> = emptyList(),
    val notes: String = "",
    val hasHeadings: Boolean = false,
    val ingredientLines: List<String> = emptyList(),
    val ingredients: List<AnswerIngredient> = emptyList(),
)

@Serializable
data class AnswerIngredient(
    val written: String = "",
    val name: String = "",
    val listName: String = "",
    val quantity: Double = 0.0,
    val unit: String = "",
    val prep: List<String> = emptyList(),
    val extra: String = "",
)
