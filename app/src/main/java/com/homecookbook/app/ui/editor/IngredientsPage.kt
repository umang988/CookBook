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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.IngredientParts
import com.homecookbook.app.domain.IngredientRow
import com.homecookbook.app.ui.components.AmountText
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.PillChip
import com.homecookbook.app.ui.components.ReorderState
import com.homecookbook.app.ui.components.UnderlineField
import com.homecookbook.app.ui.components.partLine
import com.homecookbook.app.ui.components.rememberReorderState
import com.homecookbook.app.ui.components.reorderHandle
import com.homecookbook.app.ui.components.reorderItem
import com.homecookbook.app.ui.theme.extra

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IngredientsPage(state: EditorUiState, actions: EditorActions) {
    val draft = state.draft
    // Part titles and lines, as one list: drag positions are rows, so a line can be dragged past a title into that part.
    val rows = remember(draft.ingredients, draft.emptyParts) { IngredientParts.rows(draft.ingredients, draft.emptyParts) }
    val keys = remember(rows) { rowKeys(rows) }
    // New ingredients go under the last title, so only an empty part there asks for them.
    val lastTitle = rows.indexOfLast { it is IngredientRow.Title }
    val reorder = rememberReorderState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalPageBottomSpace.current)) {
        PageHeader(EditorPage.INGREDIENTS, modifier = Modifier.padding(horizontal = 20.dp))
        if (rows.isEmpty()) {
            Text(
                "Search below to add an ingredient.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extra.muted,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        rows.forEachIndexed { rowIndex, row ->
            // Keyed, so a dragged line keeps its own row (and the drag in its dots) as it moves past a title;
            // by position alone, the row it leaves would turn into the title and the drag would stop.
            key(keys[rowIndex]) {
                when (row) {
                    is IngredientRow.Title -> PartTitle(row, rowIndex, reorder, hint = row.empty && rowIndex == lastTitle, onEdit = { actions.onEditPart(rowIndex) })
                    is IngredientRow.Line -> LineRow(
                        row.line,
                        rowIndex,
                        rows.size,
                        reorder,
                        // A part's last line has no rule under it: the next title (or the end) closes the part.
                        divider = row.line.part.isBlank() || rows.getOrNull(rowIndex + 1) is IngredientRow.Line,
                        onClick = { actions.onEditLine(row.index) },
                        onMove = actions.onMoveLine,
                    )
                }
            }
        }

        // Shifted by the button's own padding so the + lines up with the page margin.
        TextButton(onClick = actions.onNewPart, modifier = Modifier.padding(start = 8.dp, top = 10.dp)) {
            CookIcon(CookIcons.Plus, null, size = 16.dp)
            Spacer(Modifier.width(8.dp))
            Text("Add part")
        }
        Spacer(Modifier.height(4.dp))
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

/**
 * Who each row is, unchanged by moves: a line is its ingredient, a title its name, each with how many came before it
 * (the same ingredient or part name can appear twice).
 */
private fun rowKeys(rows: List<IngredientRow>): List<Any> {
    val seen = mutableMapOf<Any, Int>()
    return rows.map { row ->
        val who: Any = when (row) {
            is IngredientRow.Title -> "part" to row.part
            is IngredientRow.Line -> row.line.ingredientId
        }
        val nth = seen.getOrDefault(who, 0)
        seen[who] = nth + 1
        who to nth
    }
}

/**
 * A part's name, at the page margin; tap it to rename or remove the part. No drag handle: titles stay put (owner).
 * With [hint], an empty part says how to fill it.
 */
@Composable
private fun PartTitle(title: IngredientRow.Title, rowIndex: Int, reorder: ReorderState, hint: Boolean, onEdit: () -> Unit) {
    // Measured like the lines, so a line dragged past it swaps at the right moment.
    Column(Modifier.reorderItem(reorder, rowIndex)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "Edit part", onClick = onEdit)
                .semantics { heading() }
                // The page heading already leaves room above the first row.
                .padding(start = 20.dp, end = 20.dp, top = if (rowIndex == 0) 4.dp else 18.dp, bottom = 6.dp),
        ) {
            Text(title.part, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            CookIcon(CookIcons.Edit, null, size = 16.dp, tint = MaterialTheme.extra.muted)
        }
        if (hint) {
            Text(
                "Search below to add ingredients to ${title.part}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extra.muted,
                modifier = Modifier.fillMaxWidth().partLine().padding(end = 20.dp, top = 6.dp, bottom = 8.dp),
            )
        }
    }
}

/**
 * An ingredient line; in a part it sits right of the part's green line, its dots starting 14 dp after it. There the
 * dots' touch area also covers that 14 dp gap, so they are as easy to grab as on a line without a part.
 */
@Composable
private fun LineRow(
    line: IngredientLine,
    rowIndex: Int,
    rowCount: Int,
    reorder: ReorderState,
    divider: Boolean,
    onClick: () -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val inPart = line.part.isNotBlank()
    Column(Modifier.reorderItem(reorder, rowIndex).background(MaterialTheme.colorScheme.background).then(if (inPart) Modifier.partLine(gap = 0.dp) else Modifier)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = if (inPart) 0.dp else 8.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        ) {
            CookIcon(
                CookIcons.DragHandle,
                "Drag to reorder",
                tint = MaterialTheme.extra.muted.copy(alpha = 0.6f),
                size = 18.dp,
                modifier = Modifier
                    .reorderHandle(reorder, rowIndex, rowCount, onMove)
                    .padding(start = if (inPart) 14.dp else 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(line.ingredientName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium))
                if (line.detailText.isNotEmpty()) {
                    Text(line.detailText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.extra.muted)
                }
            }
            Spacer(Modifier.width(12.dp))
            AmountText(line.display)
        }
        if (divider) {
            // In a part the rule starts under the name, as the dots sit beside the line.
            HorizontalDivider(color = MaterialTheme.extra.hairlineSoft, modifier = Modifier.padding(start = if (inPart) 44.dp else 20.dp, end = 20.dp))
        }
    }
}
