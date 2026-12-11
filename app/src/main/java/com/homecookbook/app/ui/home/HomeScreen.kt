package com.homecookbook.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homecookbook.app.data.RecipeLayout
import com.homecookbook.app.domain.Diet
import com.homecookbook.app.domain.LabelGroup
import com.homecookbook.app.domain.RecipeSummary
import com.homecookbook.app.ui.appContainer
import com.homecookbook.app.ui.appViewModel
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.DietMark
import com.homecookbook.app.ui.components.GreenButton
import com.homecookbook.app.ui.components.RecipeImage
import com.homecookbook.app.ui.components.UnderlineField
import com.homecookbook.app.ui.components.UnderlineTabs
import com.homecookbook.app.ui.components.isSideways
import com.homecookbook.app.ui.theme.OverlineStyle
import com.homecookbook.app.ui.theme.extra
import java.io.File
import java.util.concurrent.TimeUnit

private val TABS = listOf(HomeFilter.ALL to "All", HomeFilter.FAVOURITES to "Favourites")

@Composable
fun HomeRoute(onOpenRecipe: (Long) -> Unit, onNewRecipe: () -> Unit, onOpenSettings: () -> Unit, onImport: () -> Unit) {
    val vm = appViewModel { HomeViewModel(it.recipes, it.settings) }
    val state by vm.state.collectAsStateWithLifecycle()
    val photos = appContainer().photos
    HomeScreen(
        state = state,
        photoFile = photos::file,
        onQueryChange = vm::onQueryChange,
        onFilterChange = vm::onFilterChange,
        onOpenRecipe = onOpenRecipe,
        onNewRecipe = onNewRecipe,
        onImport = onImport,
        onOpenSettings = onOpenSettings,
        onLabelChange = vm::onLabelChange,
        onClearLabels = vm::clearLabels,
    )
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    photoFile: (String) -> File,
    onQueryChange: (String) -> Unit,
    onFilterChange: (HomeFilter) -> Unit,
    onOpenRecipe: (Long) -> Unit,
    onNewRecipe: () -> Unit,
    onOpenSettings: () -> Unit,
    onLabelChange: (LabelGroup, String?) -> Unit = { _, _ -> },
    onClearLabels: () -> Unit = {},
    onImport: () -> Unit = {},
) {
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    if (sheetOpen) {
        NewRecipeSheet(onDismiss = { sheetOpen = false }, onTypeItIn = onNewRecipe, onImport = onImport)
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { sheetOpen = true },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier.size(56.dp),
            ) { CookIcon(CookIcons.PlusBold, "New recipe", size = 24.dp) }
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Sideways a full-width card is taller than the screen, so recipes always show as small tiles there.
            val sideways = isSideways()
            val grid = sideways || state.layout == RecipeLayout.GRID
            val direction = LocalLayoutDirection.current
            // One lazy grid for both layouts (1 column = list) so the header, search and tabs are written once.
            LazyVerticalGrid(
                columns = when {
                    sideways -> GridCells.Adaptive(minSize = 150.dp)
                    grid -> GridCells.Fixed(2)
                    else -> GridCells.Fixed(1)
                },
                // Side padding includes the camera cut-out, which sits at one side when the phone is sideways.
                contentPadding = PaddingValues(
                    start = 20.dp + padding.calculateStartPadding(direction),
                    end = 20.dp + padding.calculateEndPadding(direction),
                    top = padding.calculateTopPadding(),
                    bottom = 112.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(if (grid) 18.dp else 22.dp),
                // Shrinks above the keyboard so the search box scrolls into sight; sideways the keyboard covers most of the screen.
                modifier = Modifier.fillMaxSize().imePadding(),
            ) {
                fullWidth { Header(state, onOpenSettings) }
                if (state.totalCount > 0) {
                    fullWidth {
                        Column {
                            UnderlineField(
                                value = state.query,
                                onValueChange = onQueryChange,
                                label = null,
                                placeholder = "Search recipes or ingredients",
                                textStyle = MaterialTheme.typography.bodyMedium,
                                leading = { CookIcon(CookIcons.Search, null, size = 18.dp) },
                                trailing = {
                                    if (state.query.isNotEmpty()) {
                                        IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                                            CookIcon(CookIcons.Close, "Clear search", size = 16.dp, tint = MaterialTheme.extra.muted)
                                        }
                                    }
                                },
                            )
                            UnderlineTabs(
                                tabs = TABS,
                                selected = state.filter,
                                onSelect = onFilterChange,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                            LabelFilterRow(
                                chips = state.labelChips,
                                filter = state.labels,
                                onChange = onLabelChange,
                                onClear = onClearLabels,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
                if (state.backupDue) fullWidth { BackupRow(state.lastBackupAt, onOpenSettings) }

                when {
                    state.loading -> Unit
                    state.totalCount == 0 -> fullWidth { EmptyCookbook { sheetOpen = true } }
                    state.recipes.isEmpty() && !state.labels.isEmpty -> fullWidth {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp)) {
                            Text(
                                "No recipes match these filters.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.extra.muted,
                                textAlign = TextAlign.Center,
                            )
                            TextButton(onClick = onClearLabels) { Text("Clear filters") }
                        }
                    }
                    state.recipes.isEmpty() -> fullWidth {
                        Text(
                            text = when {
                                state.query.isNotBlank() -> "No recipes match “${state.query}”."
                                state.filter == HomeFilter.FAVOURITES -> "No favourites yet. Tap the heart on a recipe to keep it here."
                                else -> "No recipes match “${state.query}”."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.extra.muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        )
                    }
                    else -> items(state.recipes, key = { it.id }) { recipe ->
                        val cover = recipe.coverPhoto?.let(photoFile)
                        if (grid) GridRecipe(recipe, cover) { onOpenRecipe(recipe.id) }
                        else ListRecipe(recipe, cover) { onOpenRecipe(recipe.id) }
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.fullWidth(content: @Composable () -> Unit) =
    item(span = { GridItemSpan(maxLineSpan) }) { content() }

@Composable
private fun Header(state: HomeUiState, onOpenSettings: () -> Unit) {
    // Logo and app name on one line, Settings at the far end; the recipe count sits under the name.
    val logoSize = 28.dp
    val nameGap = 12.dp
    Column {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            CookIcon(CookIcons.Book, null, size = logoSize)
            Text(
                "Cookbook",
                style = MaterialTheme.typography.displaySmall,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(start = nameGap).semantics { heading() },
            )
            IconButton(onClick = onOpenSettings, modifier = Modifier.offset(x = 12.dp)) { // icon edge lines up with the 20dp margin
                CookIcon(CookIcons.Settings, "Settings and backup", size = 24.dp)
            }
        }
        if (state.totalCount > 0) {
            Text(
                "${state.totalCount} recipe${if (state.totalCount == 1) "" else "s"}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extra.muted,
                modifier = Modifier.padding(start = logoSize + nameGap, bottom = 6.dp),
            )
        }
    }
}

@Composable
private fun ListRecipe(recipe: RecipeSummary, cover: File?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Box {
            RecipeImage(cover, recipe.displayName, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(4.dp)), initialSize = 56)
            if (recipe.favourite) FavouriteBadge(Modifier.align(Alignment.TopEnd))
        }
        Spacer(Modifier.height(10.dp))
        Text(recipe.displayName, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Meta(
            recipe.labels.diet,
            listOfNotNull(
                recipe.servings?.let { "Serves $it" },
                ingredientCount(recipe),
            ),
        )
    }
}

private fun ingredientCount(recipe: RecipeSummary): String =
    "${recipe.ingredientCount} ingredient${if (recipe.ingredientCount == 1) "" else "s"}"

@Composable
private fun GridRecipe(recipe: RecipeSummary, cover: File?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Box {
            RecipeImage(cover, recipe.displayName, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(4.dp)))
            if (recipe.favourite) FavouriteBadge(Modifier.align(Alignment.TopEnd))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            recipe.displayName,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 16.sp, lineHeight = 20.sp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // Short meta: how many it serves, or how many ingredients when that isn't set.
        Meta(recipe.labels.diet, listOf(recipe.servings?.let { "Serves $it" } ?: ingredientCount(recipe)))
    }
}

/** Display only (no tap), so scrolling the list can't change a favourite; the heart on the recipe page does that. */
@Composable
private fun FavouriteBadge(modifier: Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.padding(6.dp).size(22.dp).background(Color.White.copy(alpha = 0.92f), CircleShape),
    ) {
        CookIcon(CookIcons.HeartFill, "Favourite", size = 13.dp, tint = MaterialTheme.extra.overlayAccent)
    }
}

/** The small line under a card's name, after the veg or non-veg mark when the recipe has one. */
@Composable
private fun Meta(diet: Diet?, parts: List<String>) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
        if (diet != null) {
            DietMark(diet, size = 11.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(parts.joinToString(" · ").uppercase(), style = OverlineStyle, color = MaterialTheme.extra.muted)
    }
}

@Composable
private fun BackupRow(lastBackupAt: Long?, onOpenSettings: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.extra.hairline, RoundedCornerShape(6.dp))
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
    ) {
        CookIcon(CookIcons.BackUp, null, size = 20.dp, tint = MaterialTheme.extra.muted)
        Spacer(Modifier.width(10.dp))
        Text(
            text = if (lastBackupAt == null) "Your recipes aren't backed up yet."
            else "Last backup was ${TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - lastBackupAt)} days ago.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onOpenSettings) { Text("Back up") }
    }
}

@Composable
private fun EmptyCookbook(onNewRecipe: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(top = 64.dp, start = 12.dp, end = 12.dp),
    ) {
        CookIcon(CookIcons.Pot, null, size = 56.dp, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(18.dp))
        Text("Your cookbook is empty", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Add your first recipe — ingredients, amounts, method and a photo.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.extra.muted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        GreenButton("Add your first recipe", onClick = onNewRecipe)
    }
}
