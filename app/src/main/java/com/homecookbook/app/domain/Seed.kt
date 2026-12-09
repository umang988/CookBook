package com.homecookbook.app.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Seed(
    val version: Int,
    val states: List<SeedState>,
    val categories: List<SeedCategory>,
    val ingredients: List<SeedIngredient>,
)

@Serializable
data class SeedState(val key: String, val name: String)

@Serializable
data class SeedCategory(val key: String, val name: String, val states: List<String>)

@Serializable
data class SeedIngredient(
    val key: String,
    val name: String,
    val aliases: List<String> = emptyList(),
    val category: String,
    /** Replaces the category's states when given. */
    val states: List<String>? = null,
    /** Added after the category's states. */
    val extraStates: List<String> = emptyList(),
)

data class PlannedIngredient(
    val key: String,
    val name: String,
    val aliases: List<String>,
    val category: String,
    val stateKeys: List<String>,
)

data class SeedPlan(val newStates: List<SeedState>, val newIngredients: List<PlannedIngredient>)

/**
 * Works out what to add from the built-in list. It only ever adds items whose key is missing, so
 * anything the user renamed, edited or hid stays exactly as they left it.
 */
object SeedPlanner {
    fun plan(seed: Seed, existingIngredientKeys: Set<String>, existingStateKeys: Set<String>): SeedPlan {
        val categories = seed.categories.associateBy { it.key }
        val newStates = seed.states.filter { it.key !in existingStateKeys }
        val newIngredients = seed.ingredients
            .filter { it.key !in existingIngredientKeys }
            .map { ingredient ->
                val base = ingredient.states ?: categories[ingredient.category]?.states.orEmpty()
                PlannedIngredient(
                    key = ingredient.key,
                    name = ingredient.name,
                    aliases = ingredient.aliases,
                    category = ingredient.category,
                    stateKeys = (base + ingredient.extraStates).distinct(),
                )
            }
        return SeedPlan(newStates, newIngredients)
    }

    /** Mistakes in the seed file itself: duplicate keys, unknown categories or states. */
    fun problems(seed: Seed): List<String> {
        val problems = mutableListOf<String>()
        val stateKeys = seed.states.map { it.key }.toSet()
        val categoryKeys = seed.categories.map { it.key }.toSet()
        fun duplicates(kind: String, keys: List<String>) =
            keys.groupBy { it }.filterValues { it.size > 1 }.keys.forEach { problems += "duplicate $kind key '$it'" }
        duplicates("state", seed.states.map { it.key })
        duplicates("category", seed.categories.map { it.key })
        duplicates("ingredient", seed.ingredients.map { it.key })
        seed.categories.forEach { category ->
            category.states.filter { it !in stateKeys }
                .forEach { problems += "category '${category.key}' uses unknown state '$it'" }
        }
        seed.ingredients.forEach { ingredient ->
            if (ingredient.category !in categoryKeys) {
                problems += "ingredient '${ingredient.key}' has unknown category '${ingredient.category}'"
            }
            (ingredient.states.orEmpty() + ingredient.extraStates).filter { it !in stateKeys }
                .forEach { problems += "ingredient '${ingredient.key}' uses unknown state '$it'" }
        }
        problems += nameClashes(seed.ingredients)
        return problems
    }

    /**
     * An item whose name is already another item's name or other name would show up twice in the
     * picker under one word ("Eggplant" beside "Brinjal"). Two items sharing an other name is fine.
     */
    private fun nameClashes(ingredients: List<SeedIngredient>): List<String> {
        val owners = mutableMapOf<String, MutableSet<String>>()
        ingredients.forEach { item ->
            (listOf(item.name) + item.aliases).forEach { owners.getOrPut(IngredientSearch.normalize(it)) { linkedSetOf() } += item.key }
        }
        return ingredients.flatMap { item ->
            owners[IngredientSearch.normalize(item.name)].orEmpty().filter { it != item.key }
                .map { other -> "'${item.name}' (${item.key}) is also the name or other name of $other" }
        }
    }
}

object SeedParser {
    private val json = Json { ignoreUnknownKeys = true }
    fun parse(text: String): Seed = json.decodeFromString(Seed.serializer(), text)
}
