package com.homecookbook.app.ui.detail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.remember
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homecookbook.app.data.RecipeSharer
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.DefaultUnits
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.IngredientParts
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.QuantityText
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.VideoLink
import com.homecookbook.app.ui.appContainer
import com.homecookbook.app.ui.appViewModel
import com.homecookbook.app.ui.bin.DeleteForeverDialog
import com.homecookbook.app.ui.bin.MoveToBinDialog
import com.homecookbook.app.ui.bin.RestoreDialog
import com.homecookbook.app.ui.bin.deletedDate
import com.homecookbook.app.ui.components.AmountPicker
import com.homecookbook.app.ui.components.AmountText
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.DietMark
import com.homecookbook.app.ui.components.GreenButton
import com.homecookbook.app.ui.components.RecipeImage
import com.homecookbook.app.ui.components.SectionHeader
import com.homecookbook.app.ui.components.isSideways
import com.homecookbook.app.ui.components.partLine
import com.homecookbook.app.ui.theme.extra
import java.io.File

@Composable
fun DetailRoute(recipeId: Long, onBack: () -> Unit, onEdit: (Long) -> Unit, onViewPdf: (Long) -> Unit = {}) {
    val vm = appViewModel(key = "detail-$recipeId") { DetailViewModel(recipeId, it.recipes, it.photos, it.sharer) }
    val state by vm.state.collectAsStateWithLifecycle()
    val photos = appContainer().photos
    val context = LocalContext.current
    // Once only: Delete forever makes both "left" and "recipe gone" true, and a second Back would also close the bin.
    var closed by remember { mutableStateOf(false) }
    LaunchedEffect(state.left, state.loading, state.recipe) {
        if (!closed && (state.left || (!state.loading && state.recipe == null))) {
            closed = true
            onBack()
        }
    }
    LaunchedEffect(state.shareUri) {
        val uri = state.shareUri ?: return@LaunchedEffect
        context.startActivity(RecipeSharer.chooser(uri, state.recipe?.displayName ?: "Recipe"))
        vm.shareHandled()
    }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        vm.messageShown()
    }
    state.recipe?.let { recipe ->
        DetailScreen(
            recipe = recipe,
            photoFile = photos::file,
            onBack = onBack,
            onEdit = { onEdit(recipe.id) },
            onDelete = vm::moveToBin,
            onSetActual = vm::setActual,
            sharing = state.sharing,
            onShare = vm::share,
            onViewPdf = { onViewPdf(recipe.id) },
            onOpenVideo = { url -> openLink(context, url) },
            onToggleFavourite = vm::toggleFavourite,
            onRestore = vm::restore,
            onDeleteForever = vm::deleteForever,
        )
    }
}

@Composable
fun DetailScreen(
    recipe: Recipe,
    photoFile: (String) -> File,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSetActual: (Int, Amount) -> Unit,
    sharing: Boolean = false,
    onShare: () -> Unit = {},
    onViewPdf: () -> Unit = {},
    onOpenVideo: (String) -> Unit = {},
    onToggleFavourite: () -> Unit = {},
    /** A binned recipe's page (read-only): back to the recipe list. */
    onRestore: () -> Unit = {},
    /** A binned recipe's page (read-only): gone for good, photos too. */
    onDeleteForever: () -> Unit = {},
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmRestore by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteForever by rememberSaveable { mutableStateOf(false) }
    var editingLine by rememberSaveable { mutableStateOf<Int?>(null) }
    // In the bin the page is read-only: no amounts to record, only Restore or Delete forever.
    val onIngredient: ((Int) -> Unit)? = if (recipe.inBin) null else { index -> editingLine = index }
    val binActions = BinActions(onRestore = { confirmRestore = true }, onDeleteForever = { confirmDeleteForever = true })

    // Surface (not a bare background) also sets the text colour; without it text falls back to black, unreadable in dark mode.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (isSideways()) {
                // Sideways the photo keeps the left of the screen and the recipe scrolls beside it, so the name and
                // ingredients show at once instead of below a photo that fills the screen. It takes 42 % of the width, but never
                // less than the photo buttons need, or the last one (the heart) is squashed on small phones.
                val photoWidth = maxOf(maxWidth * 0.42f, PhotoButtonsWidth)
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(photoWidth).fillMaxHeight()) {
                        Hero(recipe, photoFile, Modifier.fillMaxSize())
                        PhotoButtons(
                            recipe.inBin, recipe.favourite, sharing, onBack, onViewPdf, onShare, onDelete = { confirmDelete = true },
                            onEdit, onToggleFavourite,
                        )
                    }
                    LazyColumn(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End)),
                    ) {
                        recipeText(recipe, onIngredient, onOpenVideo, binActions)
                    }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    item { Hero(recipe, photoFile, Modifier.fillMaxWidth().height(300.dp)) }
                    recipeText(recipe, onIngredient, onOpenVideo, binActions)
                }
                PhotoButtons(
                    recipe.inBin, recipe.favourite, sharing, onBack, onViewPdf, onShare, onDelete = { confirmDelete = true },
                    onEdit, onToggleFavourite,
                )
            }
        }
    }

    if (confirmDelete) {
        MoveToBinDialog(recipe.displayName, onConfirm = { confirmDelete = false; onDelete() }, onDismiss = { confirmDelete = false })
    }
    if (confirmRestore) {
        RestoreDialog(recipe.displayName, onConfirm = { confirmRestore = false; onRestore() }, onDismiss = { confirmRestore = false })
    }
    if (confirmDeleteForever) {
        DeleteForeverDialog(
            recipe.displayName,
            onConfirm = { confirmDeleteForever = false; onDeleteForever() },
            onDismiss = { confirmDeleteForever = false },
        )
    }
    editingLine?.let { index ->
        recipe.ingredients.getOrNull(index)?.let { line ->
            ActualAmountSheet(
                line = line,
                onDismiss = { editingLine = null },
                onSave = { onSetActual(index, it); editingLine = null },
            )
        }
    }
}

/** What a binned recipe's banner buttons do: each opens its question first. */
private class BinActions(val onRestore: () -> Unit, val onDeleteForever: () -> Unit)

/**
 * Everything below the photo: name and stats, ingredients, method, notes. A binned recipe starts with the bin banner,
 * and [onIngredient] is null there, so its amounts can't be changed.
 */
private fun LazyListScope.recipeText(
    recipe: Recipe,
    onIngredient: ((Int) -> Unit)?,
    onOpenVideo: (String) -> Unit,
    binActions: BinActions,
) {
    recipe.deletedAt?.let { deletedAt -> item { BinBanner(deletedAt, binActions) } }
    item { Summary(recipe, onOpenVideo) }
    if (recipe.ingredients.isNotEmpty()) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                SectionHeader("Ingredients", Modifier.padding(top = 26.dp))
                if (onIngredient != null) {
                    Text(
                        "Tap one to record what actually went in.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.extra.muted,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                    )
                }
            }
        }
        for (run in IngredientParts.runs(recipe.ingredients.map { it.part })) {
            val inPart = run.part.isNotBlank()
            if (inPart) item { PartTitle(run.part) }
            // The tap keeps the line's index in the whole list, not in its part.
            items(run.indices.toList()) { index ->
                IngredientRow(
                    recipe.ingredients[index], last = index == run.indices.last, inPart = inPart,
                    onClick = onIngredient?.let { { it(index) } },
                )
            }
        }
    }
    if (recipe.steps.isNotEmpty()) {
        item { SectionHeader("Method", Modifier.padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 6.dp)) }
        itemsIndexed(recipe.steps) { index, step -> StepRow(index + 1, step) }
    }
    if (recipe.notes.isNotBlank()) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                SectionHeader("Notes", Modifier.padding(top = 30.dp, bottom = 10.dp))
                Text(recipe.notes, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    item { Spacer(Modifier.navigationBarsPadding().height(32.dp)) }
}

/** Six 48 dp buttons and the row's 8 dp padding at each end. */
private val PhotoButtonsWidth = 304.dp

/**
 * Back on the left, View PDF, Share, Delete, Edit and the favourite heart on the right, in white circles over the photo.
 * A binned recipe has only Back: its banner holds Restore and Delete forever.
 */
@Composable
private fun PhotoButtons(
    inBin: Boolean,
    favourite: Boolean,
    sharing: Boolean,
    onBack: () -> Unit,
    onViewPdf: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavourite: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp)) {
        OverlayButton(CookIcons.Back, "Back", onBack)
        if (!inBin) {
            Spacer(Modifier.weight(1f))
            // Waits while Share makes its PDF: both write the same cache file.
            OverlayButton(CookIcons.Pdf, "View PDF", onViewPdf, enabled = !sharing)
            OverlayButton(CookIcons.Share, "Share recipe", onShare, busy = sharing)
            OverlayButton(CookIcons.Delete, "Delete recipe", onDelete)
            OverlayButton(CookIcons.Edit, "Edit recipe", onEdit)
            if (favourite) {
                OverlayButton(CookIcons.HeartFill, "Remove from favourites", onToggleFavourite, tint = MaterialTheme.extra.overlayAccent)
            } else {
                OverlayButton(CookIcons.Heart, "Add to favourites", onToggleFavourite)
            }
        }
    }
}

/** At the top of a binned recipe's page: since when it's been in the bin, and the two ways out (each asks first). */
@Composable
private fun BinBanner(deletedAt: Long, actions: BinActions) {
    Column(
        Modifier
            .padding(start = 20.dp, end = 20.dp, top = 18.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.extra.tint)
            .padding(16.dp),
    ) {
        Text(
            "In the recycle bin since ${deletedDate(deletedAt)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.extra.onTint,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 12.dp)) {
            GreenButton("Restore", onClick = actions.onRestore)
            // Same shape as the green button; M3 1.4 defaults outlined content to a grey that reads as disabled.
            OutlinedButton(
                onClick = actions.onDeleteForever,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                contentPadding = PaddingValues(horizontal = 20.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Text("Delete forever")
            }
        }
    }
}

@Composable
private fun Hero(recipe: Recipe, photoFile: (String) -> File, modifier: Modifier) {
    Box(modifier) {
        if (recipe.photos.isEmpty()) {
            RecipeImage(null, recipe.displayName, Modifier.fillMaxSize(), initialSize = 96)
        } else {
            val pager = rememberPagerState { recipe.photos.size }
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                RecipeImage(photoFile(recipe.photos[page]), recipe.displayName, Modifier.fillMaxSize())
            }
            if (recipe.photos.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
                ) {
                    repeat(recipe.photos.size) { i ->
                        Box(
                            Modifier
                                .size(if (i == pager.currentPage) 8.dp else 6.dp)
                                .background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.6f), CircleShape),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Summary(recipe: Recipe, onOpenVideo: (String) -> Unit) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
        Text(recipe.displayName, style = MaterialTheme.typography.headlineSmall)
        if (recipe.description.isNotBlank()) {
            Text(
                recipe.description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.extra.muted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Labels(recipe)
        val weight = recipe.weight?.takeIf { !it.isEmpty }
        if (recipe.servings != null || weight != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 12.dp),
            ) {
                recipe.servings?.let { Stat(CookIcons.Serves, "Serves $it") }
                weight?.let { Stat(CookIcons.Weight, "Makes ${it.format()}") }
            }
        }
        VideoLink.of(recipe.videoUrl)?.let { url ->
            VideoButton(if (VideoLink.isYouTube(url)) "Watch on YouTube" else "Watch the video", onClick = { onOpenVideo(url) })
        }
    }
}

/** The veg or non-veg mark, then "Breakfast, Lunch · Main course · Paneer"; nothing when there's nothing to show. */
@Composable
private fun Labels(recipe: Recipe) {
    val diet = recipe.shownDiet
    val text = recipe.labels.text()
    if (diet == null && text.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
        diet?.let { DietMark(it, size = 14.dp) }
        if (diet != null && text.isNotEmpty()) Spacer(Modifier.width(8.dp))
        if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A small tinted pill under the stats that opens the recipe's video (in the YouTube app when it's installed). */
@Composable
private fun VideoButton(text: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 14.dp)
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.extra.tint)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 16.dp),
    ) {
        CookIcon(CookIcons.Video, null, tint = MaterialTheme.extra.onTint, size = 20.dp)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.extra.onTint)
    }
}

/** Opens [url] in whatever app handles it: YouTube for YouTube links, otherwise the browser. */
private fun openLink(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app on this phone can open this link.", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun Stat(icon: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CookIcon(icon, null, tint = MaterialTheme.colorScheme.primary, size = 16.dp)
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun OverlayButton(
    icon: Int,
    description: String,
    onClick: () -> Unit,
    busy: Boolean = false,
    tint: Color = Color(0xFF151515),
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, enabled = enabled && !busy) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(36.dp).background(Color.White.copy(alpha = 0.92f), CircleShape),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    color = Color(0xFF151515),
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp).semantics { contentDescription = "$description, making the PDF" },
                )
            } else {
                CookIcon(icon, description, tint = if (enabled) tint else tint.copy(alpha = 0.35f), size = 18.dp)
            }
        }
    }
}

@Composable
private fun PartTitle(name: String) {
    Text(
        name,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp).semantics { heading() },
    )
}

/** In a part ([inPart]) the row has the part's line at the margin, and [partLine] adds the start padding itself. */
@Composable
private fun IngredientRow(line: IngredientLine, last: Boolean, inPart: Boolean, onClick: (() -> Unit)?) {
    val padding = if (inPart) Modifier.partLine().padding(end = 20.dp) else Modifier.padding(horizontal = 20.dp)
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).then(padding)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 11.dp)) {
            Column(Modifier.weight(1f)) {
                Text(line.ingredientName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                if (line.detailText.isNotEmpty()) {
                    Text(line.detailText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.extra.muted)
                }
            }
            Spacer(Modifier.width(12.dp))
            AmountText(line.display)
        }
        if (!last) HorizontalDivider(color = MaterialTheme.extra.hairlineSoft)
    }
}

@Composable
private fun StepRow(number: Int, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            "$number",
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.widthIn(min = 26.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp).weight(1f))
    }
}

/** Fill in (or change) what actually went in for one ingredient, without opening the full editor. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActualAmountSheet(line: IngredientLine, onDismiss: () -> Unit, onSave: (Amount) -> Unit) {
    var qty by rememberSaveable { mutableStateOf(QuantityText.forEditing(line.actual.qty)) }
    var unitChosen by rememberSaveable {
        mutableStateOf<MeasureUnit?>(if (line.actual.isEmpty) DefaultUnits.actual(line.planned.unit) else line.actual.unit)
    }
    val parsed = QuantityText.parse(qty)
    val valid = unitChosen?.takesQuantity == false || parsed != null
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(line.ingredientName, style = MaterialTheme.typography.headlineSmall)
            if (line.detailText.isNotEmpty()) {
                Text(line.detailText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.extra.muted)
            }
            if (!line.planned.isEmpty) {
                Text(
                    "Planned: ${line.planned.format()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extra.muted,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Text(
                "What actually went in?",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extra.muted,
                modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
            )
            AmountPicker(
                qtyText = qty,
                unit = unitChosen,
                defaultUnit = DefaultUnits.actual(line.planned.unit),
                onQty = { qty = it },
                onUnit = { unitChosen = it },
            )
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!line.actual.isEmpty) TextButton(onClick = { onSave(Amount.NONE) }) { Text("Clear") }
                Spacer(Modifier.weight(1f))
                GreenButton(
                    text = "Save",
                    enabled = valid,
                    onClick = { onSave(Amount(if (unitChosen?.takesQuantity == false) null else parsed, unitChosen)) },
                )
            }
        }
    }
}
