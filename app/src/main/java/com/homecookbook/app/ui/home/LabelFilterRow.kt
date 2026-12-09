package com.homecookbook.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecookbook.app.domain.Diet
import com.homecookbook.app.domain.LabelFilter
import com.homecookbook.app.domain.LabelGroup
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.DietMark
import com.homecookbook.app.ui.theme.extra

/**
 * One sideways-scrolling row of drop-down chips: Veg / Non-veg, Meal, Course, Main ingredient. Each menu offers one
 * choice with its number of recipes. Once anything is chosen a round ✕ at the start clears it all: the row is wider
 * than a phone, so a button at its end would be out of sight.
 */
@Composable
internal fun LabelFilterRow(
    chips: List<LabelChip>,
    filter: LabelFilter,
    onChange: (LabelGroup, String?) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.horizontalScroll(rememberScrollState()),
    ) {
        if (!filter.isEmpty) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable(role = Role.Button, onClick = onClear),
            ) { CookIcon(CookIcons.Close, "Clear filters", size = 16.dp) }
        }
        chips.forEach { chip -> LabelChipMenu(chip, filter.chosen[chip.group], onChange) }
    }
}

@Composable
private fun LabelChipMenu(chip: LabelChip, chosenKey: String?, onChange: (LabelGroup, String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val chosen = chip.chosenLabel != null
    val shape = RoundedCornerShape(50)
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(36.dp)
                .clip(shape)
                .then(
                    if (chosen) Modifier.background(MaterialTheme.extra.tint, shape).border(1.dp, MaterialTheme.colorScheme.primary, shape)
                    else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape),
                )
                .clickable(role = Role.DropdownList) { open = true }
                .padding(start = 12.dp, end = 9.dp),
        ) {
            if (chip.group == LabelGroup.DIET) Diet.fromCode(chosenKey)?.let {
                DietMark(it, size = 13.dp, description = null)
                Spacer(Modifier.width(6.dp))
            }
            Text(
                chip.chosenLabel ?: chip.group.title,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium),
                color = if (chosen) MaterialTheme.extra.onTint else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
            CookIcon(CookIcons.CaretDown, null, size = 14.dp, tint = if (chosen) MaterialTheme.extra.onTint else MaterialTheme.extra.muted)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.widthIn(min = 200.dp)) {
            if (chosen) {
                DropdownMenuItem(text = { Text(chip.group.anyLabel) }, onClick = { open = false; onChange(chip.group, null) })
            }
            if (chip.choices.isEmpty()) {
                DropdownMenuItem(
                    text = { Text(emptyText(chip.group), style = MaterialTheme.typography.bodySmall) },
                    onClick = {},
                    enabled = false,
                )
            }
            chip.choices.forEach { choice ->
                val picked = choice.key == chosenKey
                DropdownMenuItem(
                    text = {
                        Text(
                            choice.label,
                            fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    leadingIcon = if (chip.group == LabelGroup.DIET) {
                        { Diet.fromCode(choice.key)?.let { DietMark(it, size = 16.dp, description = null) } }
                    } else {
                        null
                    },
                    trailingIcon = { Text("${choice.count}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extra.muted) },
                    onClick = { open = false; onChange(chip.group, choice.key) },
                )
            }
        }
    }
}

private fun emptyText(group: LabelGroup): String = when (group) {
    LabelGroup.DIET -> "No recipes here are veg or non-veg yet — add ingredients, or pick one on a recipe's Details page."
    LabelGroup.MEAL -> "No recipes here have a meal yet — pick one on a recipe's Details page."
    LabelGroup.COURSE -> "No recipes here have a course yet — pick one on a recipe's Details page."
    LabelGroup.MAIN -> "No recipes here have a main ingredient yet — pick one on a recipe's Details page."
}
