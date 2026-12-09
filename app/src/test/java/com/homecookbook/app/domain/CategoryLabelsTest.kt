package com.homecookbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CategoryLabelsTest {
    @Test fun `categories have short tab labels`() {
        assertEquals("Onion & garlic", CategoryLabels.label("aromatic"))
        assertEquals("Masalas", CategoryLabels.label("ground_spice"))
        assertEquals("My own", CategoryLabels.label(null))
        assertEquals("Dals & beans", CategoryLabels.label("dal"))
        assertEquals("Pasta & noodles", CategoryLabels.label("pasta_noodle"))
        assertEquals("Tofu & soy", CategoryLabels.label("tofu"))
    }

    @Test fun `new tabs sit after their neighbours`() {
        val order = CategoryLabels.order
        assertEquals(order.indexOf("flour") + 1, order.indexOf("pasta_noodle"))
        assertEquals(order.indexOf("pasta_noodle") + 1, order.indexOf("bread"))
        assertEquals(order.indexOf("dairy") + 1, order.indexOf("cheese"))
        assertEquals(order.indexOf("cheese") + 1, order.indexOf("tofu"))
        assertEquals(order.indexOf("souring") + 1, order.indexOf("sauce"))
        assertEquals(listOf("sauce", "pickle", "baking", "drink", "pantry"), order.takeLast(5))
    }

    @Test fun `every seed category has a short label`() {
        val seed = SeedParser.parse(File("src/main/assets/seed/ingredients.json").readText())
        seed.categories.forEach { assertTrue("${it.key} has no label", it.key in CategoryLabels.order) }
    }
}
