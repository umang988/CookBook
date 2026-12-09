package com.homecookbook.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.ui.components.AmountText
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.PillChip
import com.homecookbook.app.ui.components.ReorderState
import com.homecookbook.app.ui.components.UnderlineField
import com.homecookbook.app.ui.components.rememberReorderState
import com.homecookbook.app.ui.components.reorderHandle
import com.homecookbook.app.ui.components.reorderItem
import com.homecookbook.app.ui.theme.extra

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IngredientsPage(state: EditorUiState, actions: EditorActions) {
    val lines = state.draft.ingredients
    val reorder = rememberReorderState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalPageBottomSpace.current)) {
        PageHeader(EditorPage.INGREDIENTS, modifier = Modifier.padding(horizontal = 20.dp))
        if (lines.isEmpty()) {
            Text(
                "Search below to add an ingredient.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extra.muted,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        lines.forEachIndexed { index, line ->
            LineRow(line, index, lines.size, reorder, onClick = { actions.onEditLine(index) }, onMove = actions.onMoveLine)
        }

        Spacer(Modifier.height(18.dp))
        UnderlineField(
            value = state.search,
            onValueChange = actions.onSearch,
            label = null,
            placeholder = "Search ingredients",
            textStyle = MaterialTheme.typography.bodyMedium,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            leading = { CookIcon(CookIcons.Search, null, size = 18.dp) },
            trailing = {
                if (state.search.isNotEmpty()) {
                    IconButton(onClick = { actions.onSearch("") }, modifier = Modifier.size(32.dp)) {
                        CookIcon(CookIcons.Close, "Clear search", size = 16.dp, tint = MaterialTheme.extra.muted)
                    }
                }
            },
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(10.dp))
        if (state.search.isBlank()) {
            Text(
                "Type a name, e.g. tomato, jeera, paneer",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extra.muted,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            state.chips.forEach { chip ->
                PillChip(chip.option.name, selected = false, onClick = { actions.onPick(chip.option) }, dashed = chip.added)
            }
            state.newIngredientName?.let { name ->
                PillChip("+ Add “$name” as a new ingredient", selected = false, onClick = { actions.onAddNewIngredient(name) })
            }
        }
        if (state.moreChips > 0) {
            Text(
                "${state.moreChips} more — keep typing to narrow down",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extra.muted,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
            )
        }
    }
}

@Composable
private fun LineRow(line: IngredientLine, index: Int, count: Int, reorder: ReorderState, onClick: () -> Unit, onMove: (Int, Int) -> Unit) {
    Column(Modifier.reorderItem(reorder, index).background(MaterialTheme.colorScheme.background)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 8.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        ) {
            CookIcon(
                CookIcons.DragHandle,
                "Drag to reorder",
                tint = MaterialTheme.extra.muted.copy(alpha = 0.6f),
                size = 18.dp,
                modifier = Modifier.reorderHandle(reorder, index, count, onMove).padding(12.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(line.ingredientName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium))
                if (line.states.isNotEmpty()) {
                    Text(line.stateText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.extra.muted)
                }
            }
            Spacer(Modifier.width(12.dp))
            AmountText(line.display)
        }
        HorizontalDivider(color = MaterialTheme.extra.hairlineSoft, modifier = Modifier.padding(horizontal = 20.dp))
    }
}
