package com.homecookbook.app.ui.bin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homecookbook.app.domain.BinnedRecipe
import com.homecookbook.app.ui.appContainer
import com.homecookbook.app.ui.appViewModel
import com.homecookbook.app.ui.components.BackTitleRow
import com.homecookbook.app.ui.components.ReadableWidth
import com.homecookbook.app.ui.components.RecipeImage
import com.homecookbook.app.ui.theme.extra
import java.io.File

@Composable
fun RecycleBinRoute(onBack: () -> Unit, onOpenRecipe: (Long) -> Unit) {
    val vm = appViewModel { RecycleBinViewModel(it.recipes, it.photos) }
    val state by vm.state.collectAsStateWithLifecycle()
    val photos = appContainer().photos
    RecycleBinScreen(
        state = state,
        photoFile = photos::file,
        onBack = onBack,
        onOpenRecipe = onOpenRecipe,
        onRestore = vm::restore,
        onDeleteForever = vm::deleteForever,
    )
}

/** Deleted recipes, most recent first. Restore and Delete forever each ask first; tapping a recipe opens it read-only. */
@Composable
fun RecycleBinScreen(
    state: RecycleBinUiState,
    photoFile: (String) -> File,
    onBack: () -> Unit,
    onOpenRecipe: (Long) -> Unit,
    onRestore: (Long) -> Unit,
    onDeleteForever: (Long) -> Unit,
) {
    var restoring by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    fun nameOf(id: Long?) = state.recipes.firstOrNull { it.id == id }?.displayName

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                // Sideways the screen is wide: keep the list a readable width, centred, like Settings.
                .wrapContentWidth()
                .widthIn(max = ReadableWidth)
                .padding(horizontal = 20.dp),
        ) {
            item {
                BackTitleRow("Recycle bin", onBack)
                Text(
                    "Recipes stay here until you delete them forever.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extra.muted,
                    modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
                )
            }
            if (!state.loading && state.recipes.isEmpty()) {
                item {
                    Text(
                        "Nothing in the bin.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.extra.muted,
                        modifier = Modifier.padding(vertical = 32.dp),
                    )
                }
            }
            items(state.recipes, key = { it.id }) { recipe ->
                BinRow(
                    recipe = recipe,
                    photo = recipe.coverPhoto?.let(photoFile),
                    onOpen = { onOpenRecipe(recipe.id) },
                    onRestore = { restoring = recipe.id },
                    onDeleteForever = { deleting = recipe.id },
                )
                HorizontalDivider(color = MaterialTheme.extra.hairlineSoft)
            }
            item { Spacer(Modifier.navigationBarsPadding().height(24.dp)) }
        }
    }

    nameOf(restoring)?.let { name ->
        val id = restoring!!
        RestoreDialog(name, onConfirm = { restoring = null; onRestore(id) }, onDismiss = { restoring = null })
    }
    nameOf(deleting)?.let { name ->
        val id = deleting!!
        DeleteForeverDialog(name, onConfirm = { deleting = null; onDeleteForever(id) }, onDismiss = { deleting = null })
    }
}

/**
 * Photo, name and date open the recipe; Restore and Delete forever sit on their own line underneath, outside that
 * tap area, so reaching for the recipe never lands on a button.
 */
@Composable
private fun BinRow(recipe: BinnedRecipe, photo: File?, onOpen: () -> Unit, onRestore: () -> Unit, onDeleteForever: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpen),
        ) {
            RecipeImage(photo, recipe.displayName, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)), initialSize = 22)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(recipe.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Deleted ${deletedDate(recipe.deletedAt)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.extra.muted,
                )
            }
        }
        // Lined up under the name; the buttons' own 12 dp padding is taken off so the words align with it.
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(start = 58.dp)) {
            TextButton(onClick = onRestore) { Text("Restore") }
            TextButton(onClick = onDeleteForever) { Text("Delete forever") }
        }
    }
}
