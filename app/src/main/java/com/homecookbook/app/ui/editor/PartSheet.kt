package com.homecookbook.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.homecookbook.app.domain.IngredientParts
import com.homecookbook.app.ui.components.GreenButton
import com.homecookbook.app.ui.components.PillChip
import com.homecookbook.app.ui.components.UnderlineField
import com.homecookbook.app.ui.theme.extra

/** Name a new part (or tap a common name), or rename or remove one. A sheet, not a dialog: text fields in dialogs hang the tests. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PartNameSheet(sheet: PartSheet, actions: PartSheetActions) {
    var name by rememberSaveable(sheet.row) { mutableStateOf(sheet.name) }
    val isNew = sheet.row == null
    val canSave = IngredientParts.cleanName(name) != null
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            // The body scrolls; the button row stays put, so sideways the button is still on screen.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(if (isNew) "New part" else sheet.name, style = MaterialTheme.typography.headlineSmall)
                if (isNew) {
                    Spacer(Modifier.height(4.dp))
                    Text("Ingredients you add next go under it.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.extra.muted)
                }
                Spacer(Modifier.height(20.dp))
                UnderlineField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Part name",
                    placeholder = "",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canSave) actions.onSave(name) }),
                )
                if (isNew) {
                    Text(
                        "Or tap one",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.extra.muted,
                        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        IngredientParts.suggestions.forEach { suggestion ->
                            PillChip(suggestion, selected = name.trim().equals(suggestion, ignoreCase = true), onClick = { name = suggestion })
                        }
                    }
                } else {
                    Text(
                        removeNote(sheet),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                        modifier = Modifier
                            .padding(top = 18.dp)
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isNew) {
                    TextButton(onClick = actions.onRemove) { Text("Remove part", color = MaterialTheme.colorScheme.error) }
                }
                Spacer(Modifier.weight(1f))
                GreenButton(text = if (isNew) "Add part" else "Save", onClick = { actions.onSave(name) }, enabled = canSave)
            }
        }
    }
}

/** What Remove part does to this part's ingredients (nothing is lost, so nothing asks first). */
private fun removeNote(sheet: PartSheet): String {
    val n = sheet.lineCount
    if (n == 0) return "Remove part takes it away."
    val them = if (n == 1) "Its 1 ingredient" else "Its $n ingredients"
    val where = when {
        sheet.partAbove != null && n == 1 -> "stays and joins ${sheet.partAbove}, the part above."
        sheet.partAbove != null -> "stay and join ${sheet.partAbove}, the part above."
        n == 1 -> "stays, without a part."
        else -> "stay, without a part."
    }
    return "Remove part takes away only the name. $them $where"
}
