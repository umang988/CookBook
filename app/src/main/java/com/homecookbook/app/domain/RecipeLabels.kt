package com.homecookbook.app.domain

/** A fixed choice stored by [code] (never changes) and shown as [label]. */
interface LabelOption {
    val code: String
    val label: String
}

/** Veg or non-veg. Egg counts as non-veg, as on Indian food labels. */
enum class Diet(override val code: String, override val label: String) : LabelOption {
    VEG("veg", "Veg"),
    NON_VEG("non_veg", "Non-veg");

    companion object {
        fun fromCode(code: String?): Diet? = entries.firstOrNull { it.code == code }

        /** Non-veg when any ingredient is, veg when there are ingredients and none is, nothing without ingredients. */
        fun fromIngredients(nonVeg: List<Boolean>): Diet? = when {
            nonVeg.isEmpty() -> null
            nonVeg.any { it } -> NON_VEG
            else -> VEG
        }
    }
}

/** When it's eaten; a recipe can have several. */
enum class Meal(override val code: String, override val label: String) : LabelOption {
    BREAKFAST("breakfast", "Breakfast"),
    LUNCH("lunch", "Lunch"),
    DINNER("dinner", "Dinner"),
    SNACK("snack", "Snack"),
}

/** Which course it is; a recipe can have several. */
enum class Course(override val code: String, override val label: String) : LabelOption {
    STARTER("starter", "Starter"),
    SOUP("soup", "Soup"),
    MAIN_COURSE("main_course", "Main course"),
    SIDE_DISH("side_dish", "Side dish"),
    DESSERT("dessert", "Dessert"),
    DRINK("drink", "Drink"),
}

/** Built-in ingredients that make a recipe non-veg: the meat, fish and egg groups, and a few filed elsewhere. */
object NonVegIngredients {
    private val categories = setOf("meat", "seafood", "egg")

    /** From the built-in list's other groups (sauces, stocks, baking…): made from meat, fish or egg. */
    val builtInKeys = setOf(
        "lard", "suet", "dripping", "schmaltz", "bacon_fat",
        "mayonnaise", "kewpie_mayo", "aioli", "caesar_dressing",
        "fish_sauce", "oyster_sauce", "xo_sauce", "korean_anchovy_sauce", "anchovy_paste", "shrimp_paste",
        "sambal_belacan", "nuoc_cham", "crab_paste_in_oil", "squid_ink", "worcestershire_sauce", "prawn_balchao",
        "chicken_stock", "beef_stock", "fish_stock", "mutton_stock", "bone_broth", "fish_stock_cubes",
        "dashi", "dashi_granules", "gravy_granules", "krupuk",
        "gelatin", "marshmallows", "meringue", "jelly_crystals", "collagen",
        "fresh_egg_pasta", "egg_noodles", "lo_mein", "spaetzle", "pelmeni", "manti",
        // fat, egg sauces and dressings, fish roe
        "duck_fat", "hollandaise", "bearnaise", "tartare_sauce", "thousand_island", "ranch_dressing", "remoulade",
        "salad_cream", "taramasalata",
        // pastes and seasonings usually made with shrimp paste, fish sauce or dried fish
        "thai_red_curry_paste", "thai_green_curry_paste", "thai_yellow_curry_paste", "massaman_paste", "panang_paste",
        "tom_yum_paste", "laksa_paste", "sacha_sauce", "kimchi", "radish_kimchi", "furikake",
        // baked with egg
        "ladyfingers", "sponge_cake", "amaretti", "biscotti", "choux_pastry", "brioche", "challah", "waffles", "cornbread",
    )

    /**
     * People's own ingredients have no group and count as veg; they can pick Non-veg on the recipe. Cheese counts as
     * veg (as usual in India), and so do things with a common veg version (stock cubes, instant soup).
     */
    fun isNonVeg(category: String?, builtInKey: String?): Boolean = category in categories || builtInKey in builtInKeys
}

/** The "paneer dish, egg dish, rice dish" list. People can add their own; those are kept as typed. */
object MainIngredients {
    val builtIn = listOf(
        "Paneer", "Egg", "Chicken", "Mutton", "Fish & seafood", "Rice", "Dal & beans", "Vegetables",
        "Roti & paratha", "Noodles & pasta",
    )

    /** Trimmed, without the storage separator, in the spelling already in [known] or the built-in list; null if blank. */
    fun clean(name: String, known: List<String>): String? {
        val text = name.replace(LabelCodec.SEPARATOR, " ").replace(Regex("\\s+"), " ").trim()
        if (text.isEmpty()) return null
        return (builtIn + known).firstOrNull { it.equals(text, ignoreCase = true) } ?: text
    }

    /** What the editor offers: the built-in list, then people's own ([used]) A to Z, each name once. */
    fun offered(used: Collection<String>): List<String> {
        val own = used
            .filter { name -> builtIn.none { it.equals(name, ignoreCase = true) } }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
        return builtIn + own
    }
}

/**
 * A recipe's labels. [diet] null means not known; in lists it already holds the one worked out from the
 * ingredients when nobody picked one.
 */
data class RecipeLabels(
    val diet: Diet? = null,
    val meals: List<Meal> = emptyList(),
    val courses: List<Course> = emptyList(),
    val mainIngredients: List<String> = emptyList(),
) {
    /** "Breakfast, Lunch · Main course · Paneer"; veg or non-veg is shown by its mark, not in words. */
    fun text(): String =
        listOf(meals.map { it.label }, courses.map { it.label }, mainIngredients)
            .filter { it.isNotEmpty() }
            .joinToString(" · ") { it.joinToString(", ") }

    /** Words the recipe search also looks at. */
    val searchWords: List<String> get() = meals.map { it.label } + courses.map { it.label } + mainIngredients

    /** The choices this recipe has in [group], as (filter key, label). Main ingredients match whatever the letter case. */
    fun choicesIn(group: LabelGroup): List<Pair<String, String>> = when (group) {
        LabelGroup.DIET -> listOfNotNull(diet).map { it.code to it.label }
        LabelGroup.MEAL -> meals.map { it.code to it.label }
        LabelGroup.COURSE -> courses.map { it.code to it.label }
        LabelGroup.MAIN -> mainIngredients.map { it.lowercase() to it }
    }
}

/** How labels sit in the database: '|'-separated codes (or names, for main ingredients). */
object LabelCodec {
    const val SEPARATOR = "|"

    /** In the list's own order, each once. */
    fun <T> encode(options: Collection<T>): String where T : Enum<T>, T : LabelOption =
        options.distinct().sortedBy { it.ordinal }.joinToString(SEPARATOR) { it.code }

    fun encodeNames(names: List<String>): String =
        names.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(SEPARATOR)

    fun meals(stored: String): List<Meal> = decode(stored, Meal.entries)
    fun courses(stored: String): List<Course> = decode(stored, Course.entries)
    fun names(stored: String): List<String> = stored.split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }

    private fun <T : LabelOption> decode(stored: String, all: List<T>): List<T> {
        val codes = stored.split(SEPARATOR).toSet()
        return all.filter { it.code in codes }
    }
}

/** Home's filter chips, in the order the user asked for. */
enum class LabelGroup(val title: String, val anyLabel: String) {
    DIET("Veg / Non-veg", "Veg and non-veg"),
    MEAL("Meal", "Any meal"),
    COURSE("Course", "Any course"),
    MAIN("Main ingredient", "Any main ingredient"),
}

/** One line of a filter chip's menu: [count] recipes would show if it were picked. */
data class LabelChoice(val key: String, val label: String, val count: Int)

/** At most one choice per group; a recipe shows when it has every chosen one. */
data class LabelFilter(val chosen: Map<LabelGroup, String> = emptyMap()) {
    val isEmpty: Boolean get() = chosen.isEmpty()

    /** [key] null clears the group. */
    fun with(group: LabelGroup, key: String?): LabelFilter =
        LabelFilter(if (key == null) chosen - group else chosen + (group to key))

    fun matches(labels: RecipeLabels): Boolean =
        chosen.all { (group, key) -> labels.choicesIn(group).any { it.first == key } }

    /**
     * For each group, the choices that would still show recipes, given the other groups' choices; the group's own
     * choice is always offered, so it can be seen and cleared. Main ingredients: built-in list order, then A to Z.
     * [known] (every recipe, not just those shown) names a chosen choice none of [recipes] has.
     */
    fun choices(recipes: List<RecipeLabels>, known: List<RecipeLabels> = recipes): Map<LabelGroup, List<LabelChoice>> =
        LabelGroup.entries.associateWith { group ->
            val others = LabelFilter(chosen - group)
            val counts = linkedMapOf<String, Int>()
            val labels = mutableMapOf<String, String>()
            recipes.filter(others::matches).forEach { recipe ->
                recipe.choicesIn(group).distinctBy { it.first }.forEach { (key, label) ->
                    counts[key] = (counts[key] ?: 0) + 1
                    labels.putIfAbsent(key, label)
                }
            }
            chosen[group]?.let { key ->
                if (key !in counts) {
                    counts[key] = 0
                    labels[key] = labelFor(group, key, known)
                }
            }
            counts.keys.sortedWith(order(group)).map { LabelChoice(it, labels.getValue(it), counts.getValue(it)) }
        }

    /** The chosen choice's label in [group], for its chip; null when nothing is chosen there. */
    fun chosenLabel(group: LabelGroup, recipes: List<RecipeLabels>): String? =
        chosen[group]?.let { labelFor(group, it, recipes) }

    private fun labelFor(group: LabelGroup, key: String, recipes: List<RecipeLabels>): String =
        when (group) {
            LabelGroup.DIET -> Diet.fromCode(key)?.label
            LabelGroup.MEAL -> Meal.entries.firstOrNull { it.code == key }?.label
            LabelGroup.COURSE -> Course.entries.firstOrNull { it.code == key }?.label
            LabelGroup.MAIN -> MainIngredients.builtIn.firstOrNull { it.lowercase() == key }
                ?: recipes.firstNotNullOfOrNull { r -> r.mainIngredients.firstOrNull { it.lowercase() == key } }
        } ?: key.replaceFirstChar { it.uppercase() } // only the lower-case key is left: still read it as a name

    private fun order(group: LabelGroup): Comparator<String> = when (group) {
        LabelGroup.DIET -> compareBy { key -> Diet.entries.indexOfFirst { it.code == key } }
        LabelGroup.MEAL -> compareBy { key -> Meal.entries.indexOfFirst { it.code == key } }
        LabelGroup.COURSE -> compareBy { key -> Course.entries.indexOfFirst { it.code == key } }
        LabelGroup.MAIN -> compareBy<String> { key ->
            MainIngredients.builtIn.indexOfFirst { it.lowercase() == key }.let { if (it < 0) Int.MAX_VALUE else it }
        }.thenBy { it }
    }
}
