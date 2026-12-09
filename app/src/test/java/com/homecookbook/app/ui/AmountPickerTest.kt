package com.homecookbook.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.ui.components.AmountPicker
import com.homecookbook.app.ui.theme.CookbookTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h860dp-xhdpi")
class AmountPickerTest {
    @get:Rule val compose = createComposeRule()

    private var lastQty: String? = null
    private var lastUnit: MeasureUnit? = null

    private fun show(qty: String = "", unit: MeasureUnit? = MeasureUnit.PIECE, default: MeasureUnit? = MeasureUnit.PIECE) {
        compose.setContent {
            CookbookTheme(darkTheme = false) {
                var q by remember { mutableStateOf(qty) }
                var u by remember { mutableStateOf(unit) }
                AmountPicker(
                    qtyText = q,
                    unit = u,
                    defaultUnit = default,
                    onQty = { q = it; lastQty = it },
                    onUnit = { u = it; lastUnit = it },
                )
            }
        }
    }

    @Test fun `tapping a quick number sets it`() {
        show()
        compose.onNodeWithText("2").performClick()
        assertEquals("2", lastQty)
    }

    @Test fun `grams offer gram-sized numbers`() {
        show(unit = MeasureUnit.GRAM)
        compose.onNodeWithText("250").assertExists()
        compose.onNodeWithText("½").assertDoesNotExist()
    }

    @Test fun `choosing a unit switches the numbers`() {
        show()
        compose.onNodeWithText("g").performClick()
        assertEquals(MeasureUnit.GRAM, lastUnit)
        compose.onNodeWithText("250").assertExists()
    }

    @Test fun `more shows the rest of the units`() {
        show()
        compose.onNodeWithText("to taste").assertDoesNotExist()
        compose.onNodeWithText("more…").performClick()
        compose.onNodeWithText("to taste").assertExists()
    }

    @Test fun `to taste hides the numbers`() {
        show(unit = MeasureUnit.TO_TASTE)
        compose.onNodeWithText("2").assertDoesNotExist()
    }

    @Test fun `typing an amount uses the keyboard field`() {
        show()
        compose.onNodeWithContentDescription("Type an amount").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("340")
        assertEquals("340", lastQty)
        compose.onNodeWithContentDescription("Type an amount").assertTextEquals("340") // the chip shows the typed amount
    }
}
