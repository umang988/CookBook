package com.homecookbook.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecookbook.app.domain.AmountChoices
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.QuantityText
import com.homecookbook.app.domain.formatQuantity
import com.homecookbook.app.ui.theme.AmountStyle

/**
 * Amount without a dropdown: one row of likely numbers (plus a keyboard chip for anything else),
 * then one row of likely units with "more…" to show the rest in place.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AmountPicker(
    qtyText: String,
    unit: MeasureUnit?,
    defaultUnit: MeasureUnit?,
    onQty: (String) -> Unit,
    onUnit: (MeasureUnit?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var typing by rememberSaveable { mutableStateOf(false) }
    var showAllUnits by rememberSaveable { mutableStateOf(false) }
    val numbers = AmountChoices.quickNumbers(unit)
    val parsed = QuantityText.parse(qtyText)
    val custom = parsed != null && numbers.none { it == parsed }

    Column(modifier) {
        if (numbers.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                numbers.forEach { n ->
                    NumberBox(
                        label = formatQuantity(n),
                        selected = parsed == n,
                        onClick = { typing = false; onQty(QuantityText.forEditing(n)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                NumberBox(
                    label = if (custom) formatQuantity(parsed!!) else null,
                    selected = custom || typing,
                    onClick = { typing = !typing },
                    description = "Type an amount",
                    modifier = Modifier.weight(if (custom) 1.4f else 1f),
                )
            }
            if (typing) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                Spacer(Modifier.height(8.dp))
                UnderlineField(
                    value = qtyText,
                    onValueChange = onQty,
                    label = null,
                    placeholder = "Amount, e.g. 1½ or 340",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.focusRequester(focus),
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        val anchor = defaultUnit ?: unit
        val likely = AmountChoices.units(anchor)
        val shown = when {
            showAllUnits -> likely + AmountChoices.moreUnits(anchor)
            unit != null && unit !in likely -> likely + unit
            else -> likely
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            shown.forEach { u ->
                PillChip(
                    text = if (showAllUnits) u.pickerLabel else u.label,
                    selected = u == unit,
                    onClick = { onUnit(if (u == unit) null else u) },
                )
            }
            if (!showAllUnits) PillChip(text = "more…", selected = false, onClick = { showAllUnits = true })
        }
    }
}

/** A square-ish number choice; with no [label] it shows the keyboard icon. */
@Composable
private fun NumberBox(label: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, description: String? = null) {
    val shape = RoundedCornerShape(8.dp)
    val primary = MaterialTheme.colorScheme.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .then(if (selected) Modifier.background(primary) else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                this.selected = selected
                if (description != null) contentDescription = description
            },
    ) {
        val color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        if (label != null) {
            Text(label, style = AmountStyle.copy(fontSize = 15.sp), color = color)
        } else {
            CookIcon(CookIcons.Keyboard, contentDescription = null, tint = color, size = 20.dp)
        }
    }
}
