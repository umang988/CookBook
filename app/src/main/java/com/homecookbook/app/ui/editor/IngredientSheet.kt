package com.homecookbook.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.DefaultUnits
import com.homecookbook.app.domain.PrepStateRef
import com.homecookbook.app.domain.QuantityText
import com.homecookbook.app.ui.components.AmountPicker
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.GreenButton
import com.homecookbook.app.ui.components.PillChip
import com.homecookbook.app.ui.components.UnderlineField
import com.homecookbook.app.ui.theme.extra

/** Tap an ingredient → this short sheet: how it's prepared, how much, done. No dropdowns. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun IngredientSheet(picker: PickerState, offeredStates: List<PrepStateRef>, actions: SheetActions) {
    var newState by rememberSaveable { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            // The choices scroll; the button row below stays put, so sideways (when the sheet is taller than the
            // screen) Add is still on screen.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                // The other names go under the name, not beside it: many lists are long (up to ~100 letters) and in
                // one row they took the whole width, squeezing the name into a column one letter wide.
                Text(picker.ingredientName, style = MaterialTheme.typography.headlineSmall)
                if (picker.aliases.isNotEmpty()) {
                    Text(picker.aliases.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extra.muted)
                }
                Spacer(Modifier.height(4.dp))
                val planned = QuantityText.parse(picker.plannedQty)
                val amount = when {
                    picker.plannedUnit?.takesQuantity == false -> Amount(null, picker.plannedUnit)
                    planned != null -> Amount(planned, picker.plannedUnit)
                    else -> Amount.NONE
                }
                val preview = listOfNotNull(
                    amount.takeIf { !it.isEmpty }?.format(),
                    picker.selectedStates.joinToString(", ") { it.name }.ifEmpty { null },
                    "optional".takeIf { picker.optional },
                )
                val unreadable = listOfNotNull(
                    picker.plannedQty.takeIf { picker.plannedUnreadable },
                    picker.actualQty.takeIf { picker.actualUnreadable },
                ).firstOrNull()
                if (unreadable != null) {
                    Text(
                        "“$unreadable” isn't a number. Pick one, like 2.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(
                        preview.joinToString(" · ").ifEmpty { "Tap how it's prepared and how much" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (preview.isEmpty()) MaterialTheme.extra.muted else MaterialTheme.colorScheme.primary,
                    )
                }

                SheetLabel("How is it prepared?")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // A chosen state this ingredient doesn't list (from an older edit) still shows, so it can be removed.
                    val extras = picker.selectedStates.filter { chosen -> offeredStates.none { it.id == chosen.id } }
                    (offeredStates + extras).forEach { state ->
                        val order = picker.selectedStates.indexOfFirst { it.id == state.id }
                        PillChip(
                            text = state.name,
                            selected = order >= 0,
                            onClick = { actions.onToggleState(state) },
                            badge = if (order >= 0) order + 1 else null,
                        )
                    }
                    PillChip("+ new", selected = false, onClick = { newState = "" })
                }
                newState?.let { text ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        UnderlineField(
                            value = text,
                            onValueChange = { newState = it },
                            label = null,
                            placeholder = "New way to prepare, e.g. charred",
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(enabled = text.isNotBlank(), onClick = { actions.onAddNewState(text); newState = null }) { Text("Add") }
                    }
                }

                SheetLabel("How much?")
                AmountPicker(
                    qtyText = picker.plannedQty,
                    unit = picker.plannedUnit,
                    defaultUnit = picker.defaultUnit,
                    onQty = actions.onPlannedQty,
                    onUnit = actions.onPlannedUnit,
                )

                if (picker.showActual) {
                    SheetLabel("Actual amount")
                    AmountPicker(
                        qtyText = picker.actualQty,
                        unit = picker.actualUnit,
                        defaultUnit = DefaultUnits.actual(picker.plannedUnit),
                        onQty = actions.onActualQty,
                        onUnit = actions.onActualUnit,
                    )
                } else {
                    // Shifted left by the button's own padding so the + lines up with the chips above.
                    TextButton(onClick = actions.onShowActual, modifier = Modifier.padding(top = 8.dp).offset(x = (-12).dp)) {
                        CookIcon(CookIcons.Plus, null, size = 16.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("I know the actual amount")
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .fillMaxWidth()
                        .toggleable(value = picker.optional, role = Role.Checkbox, onValueChange = { actions.onToggleOptional() })
                        .heightIn(min = 48.dp),
                ) {
                    // Shifted left by the checkbox's own padding so the box lines up with the chips above.
                    Checkbox(checked = picker.optional, onCheckedChange = null, modifier = Modifier.offset(x = (-2).dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Optional", style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (picker.editingIndex != null) {
                    TextButton(onClick = actions.onRemove) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.weight(1f))
                GreenButton(
                    text = if (picker.editingIndex != null) "Update" else "Add ${picker.ingredientName.lowercase()}",
                    onClick = actions.onConfirm,
                    enabled = !picker.plannedUnreadable && !picker.actualUnreadable,
                )
            }
        }
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.extra.muted,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}
