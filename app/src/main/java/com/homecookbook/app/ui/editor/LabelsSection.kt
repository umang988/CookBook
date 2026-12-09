package com.homecookbook.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.homecookbook.app.domain.Course
import com.homecookbook.app.domain.Diet
import com.homecookbook.app.domain.Meal
import com.homecookbook.app.ui.components.DietMark
import com.homecookbook.app.ui.components.PillChip
import com.homecookbook.app.ui.components.UnderlineField
import com.homecookbook.app.ui.theme.extra

/** Veg or non-veg, meal, course and main ingredient, in the order the user asked for; all optional. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LabelsSection(draft: EditorDraft, mainIngredientChoices: List<String>, actions: EditorActions) {
    val labels = draft.labels
    val shownDiet = labels.diet ?: draft.autoDiet
    Column {
        LabelHeading("Veg or non-veg")
        ChipRow {
            Diet.entries.forEach { diet ->
                PillChip(
                    text = diet.label,
                    selected = diet == shownDiet,
                    onClick = { actions.onPickDiet(diet) },
                    leading = { DietMark(diet, size = 14.dp, description = null) },
                )
            }
        }
        if (labels.diet == null && shownDiet != null) {
            Text(
                "Picked from the ingredients — tap to change",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extra.muted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        LabelHeading("Meal")
        ChipRow {
            Meal.entries.forEach { meal ->
                PillChip(meal.label, selected = meal in labels.meals, onClick = { actions.onToggleMeal(meal) })
            }
        }

        LabelHeading("Course")
        ChipRow {
            Course.entries.forEach { course ->
                PillChip(course.label, selected = course in labels.courses, onClick = { actions.onToggleCourse(course) })
            }
        }

        LabelHeading("Main ingredient")
        var newName by rememberSaveable { mutableStateOf<String?>(null) }
        ChipRow {
            // One chip per name whatever its letter case (another recipe may have typed "mushroom" for "Mushroom").
            (mainIngredientChoices + labels.mainIngredients).distinctBy { it.lowercase() }.forEach { name ->
                val picked = labels.mainIngredients.any { it.equals(name, ignoreCase = true) }
                PillChip(name, selected = picked, onClick = { actions.onToggleMainIngredient(name) })
            }
            PillChip("+ new", selected = false, onClick = { newName = "" })
        }
        newName?.let { text ->
            val add = { if (text.isNotBlank()) actions.onAddMainIngredient(text); newName = null }
            // The keyboard opens straight away, and its Done key adds the name: at the bottom of the page the Add
            // button can sit under the floating Next button.
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                UnderlineField(
                    value = text,
                    onValueChange = { newName = it },
                    label = null,
                    placeholder = "New main ingredient, e.g. mushroom",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                TextButton(enabled = text.isNotBlank(), onClick = add) { Text("Add") }
            }
        }
    }
}

@Composable
private fun LabelHeading(text: String) {
    Spacer(Modifier.height(20.dp))
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extra.muted)
    Spacer(Modifier.height(8.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
}
