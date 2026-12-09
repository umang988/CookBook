package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Checks the real built-in list that ships in the app. */
class SeedAssetTest {
    private val seed: Seed by lazy {
        SeedParser.parse(File("src/main/assets/seed/ingredients.json").readText())
    }

    private val index: IngredientIndex by lazy {
        IngredientIndex(seed.ingredients.mapIndexed { i, it -> SearchItem(i.toLong(), it.name, it.aliases) })
    }

    /** The key of the first ingredient a search for [word] shows. */
    private fun find(word: String): String =
        index.search(word).firstOrNull()?.let { seed.ingredients[it.id.toInt()].key } ?: "nothing for '$word'"

    private fun assertFinds(vararg pairs: Pair<String, String>) {
        val wrong = pairs.filter { (word, key) -> find(word) != key }.map { (word, key) -> "'$word' -> ${find(word)}, wanted $key" }
        assertEquals(emptyList<String>(), wrong)
    }

    private fun ingredient(key: String) = seed.ingredients.single { it.key == key }
    private fun statesOf(key: String) =
        SeedPlanner.plan(seed, emptySet(), emptySet()).newIngredients.single { it.key == key }.stateKeys

    @Test fun `the built-in list has no mistakes`() {
        assertEquals(emptyList<String>(), SeedPlanner.problems(seed))
    }

    @Test fun `the list covers the world`() {
        assertTrue("only ${seed.ingredients.size}", seed.ingredients.size >= 2000)
        val small = CategoryLabels.order.associateWith { key -> seed.ingredients.count { it.category == key } }.filterValues { it < 5 }
        assertEquals(emptyMap<String, Int>(), small)
    }

    @Test fun `staples carry their Hindi names`() {
        assertTrue("aloo" in ingredient("potato").aliases)
        assertTrue("jeera" in ingredient("cumin_seeds").aliases)
        assertTrue("haldi" in ingredient("turmeric_powder").aliases)
        assertTrue("paneer" in ingredient("paneer").name.lowercase())
    }

    @Test fun `prep states fit the ingredient`() {
        assertTrue(statesOf("potato").containsAll(listOf("boiled", "peeled", "mashed")))
        assertTrue("paste" in statesOf("ginger"))
        assertTrue("soaked" in statesOf("toor_dal"))
        assertTrue("dry_roasted" in statesOf("cumin_seeds"))
    }

    @Test fun `every ingredient has a readable name`() {
        seed.ingredients.forEach { assertTrue(it.key, it.name.isNotBlank() && it.name[0].isUpperCase()) }
    }

    @Test fun `western, European and Chinese names find their ingredient`() = assertFinds(
        "courgette" to "zucchini", "aubergine" to "brinjal", "cilantro" to "coriander_leaves",
        "parmigiano" to "parmesan", "creme fraiche" to "creme_fraiche", "pak choi" to "bok_choy",
        "shaoxing" to "shaoxing_wine", "oregano" to "oregano",
    )

    @Test fun `Asian, Middle Eastern, African and Latin names find their ingredient`() = assertFinds(
        "nori" to "nori", "gochujang" to "gochujang", "galangal" to "galangal", "sumac" to "sumac",
        "harissa" to "harissa", "berbere" to "berbere", "tomatillo" to "tomatillo", "jalapeno" to "jalapeno",
    )

    @Test fun `regional Indian, cheese, fish, meat and fruit names find their ingredient`() = assertFinds(
        "gongura" to "gongura", "bamboo shoot" to "bamboo_shoot", "mozzarella" to "mozzarella", "salmon" to "salmon",
        "lamb" to "lamb", "bacon" to "bacon", "pitaya" to "dragon_fruit",
    )

    @Test fun `staple groups find their ingredient`() = assertFinds(
        "spaghetti" to "spaghetti", "udon" to "udon", "tortilla" to "tortilla", "cocoa" to "cocoa_powder",
        "gelatine" to "gelatin", "nam pla" to "fish_sauce", "kimchi" to "kimchi", "zaatar" to "zaatar",
        "chia" to "chia_seeds", "red wine" to "red_wine", "oat milk" to "oat_milk", "bean curd" to "tofu",
    )

    @Test fun `everyday words put the staple first`() = assertFinds(
        "chilli" to "green_chilli", "red chilli" to "dried_red_chilli", "chilli powder" to "red_chilli_powder",
        "coconut" to "coconut", "mango" to "mango", "oil" to "vegetable_oil", "flour" to "maida", "corn" to "sweet_corn",
        "masala" to "garam_masala", "gobi" to "cauliflower", "soda" to "baking_soda", "chena" to "chhena",
        "bun" to "bun_pav", "bitter" to "bitter_gourd", "lemon juice" to "lemon", "pepper" to "black_pepper",
        "peas" to "green_peas", "dal" to "toor_dal", "mint" to "mint_leaves", "cardamom" to "green_cardamom",
        "cinnamon" to "cinnamon", "bread" to "bread", "almond" to "almonds", "cashew" to "cashews",
        "ginger garlic paste" to "ginger_garlic_paste",
    )

    @Test fun `look-alike items are one item`() = assertFinds(
        "hot dogs" to "frankfurters", "kway teow" to "wide_rice_noodles", "bihon" to "rice_vermicelli",
        "lap xuong" to "chinese_sausage", "lumpia" to "spring_roll_wrappers", "japchae noodles" to "sweet_potato_noodles",
        "lappeh" to "split_peas", "iodised salt" to "salt", "sago pearls" to "sabudana",
    )

    @Test fun `gujarati names find their ingredient`() = assertFinds(
        "tametu" to "tomato", "bataka" to "potato", "dungli" to "onion", "lasan" to "garlic", "adu" to "ginger",
        "ringan" to "brinjal", "bhinda" to "okra", "kothmir" to "coriander_leaves", "fudino" to "mint_leaves",
        "limdo" to "curry_leaves", "jiru" to "cumin_seeds", "haldar" to "turmeric_powder", "lal marchu" to "red_chilli_powder",
        "ajmo" to "carom_seeds", "variyali" to "fennel_seeds", "tuver dal" to "toor_dal", "mag" to "green_moong",
        "mogar" to "moong_dal", "adad" to "whole_urad", "chokha" to "rice", "pauva" to "poha", "ghau no lot" to "wheat_flour",
        "bajri" to "pearl_millet", "chhash" to "buttermilk", "gol" to "jaggery", "khand" to "sugar", "sing" to "peanuts",
        "jamfal" to "guava", "safarjan" to "apple", "topru" to "dry_coconut", "ratalu" to "ube", "patra" to "colocasia_leaves",
    )

    @Test fun `gujarati staples are in the list`() = assertFinds(
        "kapasiya tel" to "cottonseed_oil", "dhana jiru" to "coriander_cumin_powder", "rai na kuria" to "split_mustard_seeds",
        "methi na kuria" to "split_fenugreek_seeds", "chhundo" to "chhundo", "gor keri" to "gor_keri", "gathiya" to "gathiya",
        "val" to "field_beans",
    )
}
