package com.homecookbook.app.domain

/** Short names for the ingredient tabs (the seed's full names are too long for a tab), in tab order. */
object CategoryLabels {
    private val labels = linkedMapOf(
        "vegetable" to "Vegetables",
        "aromatic" to "Onion & garlic",
        "leafy_green" to "Greens",
        "herb" to "Herbs",
        "fruit" to "Fruits",
        "whole_spice" to "Whole spices",
        "ground_spice" to "Masalas",
        "dal" to "Dals & beans",
        "grain" to "Rice & grains",
        "flour" to "Flours",
        "pasta_noodle" to "Pasta & noodles",
        "bread" to "Breads",
        "dairy" to "Dairy",
        "cheese" to "Cheese",
        "tofu" to "Tofu & soy",
        "meat" to "Meat",
        "seafood" to "Fish",
        "egg" to "Eggs",
        "nut_seed" to "Nuts & seeds",
        "dried_fruit" to "Dry fruits",
        "oil_fat" to "Oils",
        "sweetener" to "Sweeteners",
        "souring" to "Sour",
        "sauce" to "Sauces",
        "pickle" to "Pickles",
        "baking" to "Baking",
        "drink" to "Drinks",
        "pantry" to "Pantry",
    )

    val order: List<String> = labels.keys.toList()

    /** Ingredients the user added themselves have no category. */
    fun label(key: String?): String = key?.let { labels[it] ?: it.replace('_', ' ').replaceFirstChar(Char::uppercase) } ?: "My own"
}
