package com.homecookbook.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import com.homecookbook.app.BuildConfig
import com.homecookbook.app.data.RecipeLayout
import com.homecookbook.app.data.ThemeChoice
import com.homecookbook.app.domain.Accent
import com.homecookbook.app.ui.appContainer
import com.homecookbook.app.ui.appViewModel
import com.homecookbook.app.ui.components.BackTitleRow
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.ReadableWidth
import com.homecookbook.app.ui.components.GreenButton
import com.homecookbook.app.ui.components.SectionHeader
import com.homecookbook.app.ui.theme.extra
import com.homecookbook.app.update.UpdateState
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsRoute(onBack: () -> Unit, onOpenBin: () -> Unit = {}, onOpenAiImport: () -> Unit = {}) {
    val vm = appViewModel {
        SettingsViewModel(
            it.backup, it.settings, it.contentResolver, afterRestore = it::applyBuiltInIngredients,
            binCount = it.recipes.observeBin().map { bin -> bin.size },
            aiKeySaved = it.importKey.key.map { key -> key != null },
            clearAiKey = it.importKey::clear,
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    // App updates: look for a new version each time Settings opens (the owner's choice).
    val updates = appContainer().updates
    LaunchedEffect(Unit) { updates.refresh() }
    val update by updates.state.collectAsStateWithLifecycle()
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(vm::backUpTo)
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::restoreFrom)
    }
    SettingsScreen(
        state = state,
        onBack = onBack,
        onLayout = vm::setRecipeLayout,
        onTheme = vm::setTheme,
        onAccent = vm::setAccent,
        onBackUp = {
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            createBackup.launch("cookbook-backup-$day.zip")
        },
        onRestore = { openBackup.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) },
        onMessageShown = vm::messageShown,
        onOpenBin = onOpenBin,
        onOpenAiImport = onOpenAiImport,
        onRemoveAiKey = vm::removeAiKey,
        update = update,
        onUpdateTap = updates::onTap,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onLayout: (RecipeLayout) -> Unit,
    onTheme: (ThemeChoice) -> Unit,
    onAccent: (Accent) -> Unit,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
    onMessageShown: () -> Unit,
    onOpenBin: () -> Unit = {},
    onOpenAiImport: () -> Unit = {},
    onRemoveAiKey: () -> Unit = {},
    /** Settings › App updates; null hides the section. */
    update: UpdateState? = null,
    onUpdateTap: () -> Unit = {},
) {
    val snackbar = remember { SnackbarHostState() }
    var confirmRestore by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it); onMessageShown() }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                // Sideways the screen is wide: keep the options a readable width, centred.
                .wrapContentWidth()
                .widthIn(max = ReadableWidth)
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            BackTitleRow("Settings", onBack)
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))

            Section("Recipe list") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.selectableGroup()) {
                    ChoiceOption("List", CookIcons.List, state.recipeLayout == RecipeLayout.LIST, { onLayout(RecipeLayout.LIST) }, Modifier.weight(1f))
                    ChoiceOption("Grid", CookIcons.Grid, state.recipeLayout == RecipeLayout.GRID, { onLayout(RecipeLayout.GRID) }, Modifier.weight(1f))
                }
                Text(
                    "Sideways, recipes always show as a grid.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extra.muted,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            Section("Theme") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.selectableGroup()) {
                    ChoiceOption("Auto", CookIcons.ThemeAuto, state.theme == ThemeChoice.AUTO, { onTheme(ThemeChoice.AUTO) }, Modifier.weight(1f))
                    ChoiceOption("Light", CookIcons.ThemeLight, state.theme == ThemeChoice.LIGHT, { onTheme(ThemeChoice.LIGHT) }, Modifier.weight(1f))
                    ChoiceOption("Dark", CookIcons.ThemeDark, state.theme == ThemeChoice.DARK, { onTheme(ThemeChoice.DARK) }, Modifier.weight(1f))
                }
                Text(
                    "Auto follows your phone's dark mode.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extra.muted,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            Section("Colour") {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().selectableGroup()) {
                    Accent.entries.forEach { accent ->
                        Swatch(accent, selected = state.accent == accent, onClick = { onAccent(accent) })
                    }
                }
                Text(
                    "Buttons, tabs and highlights use this colour, and so do step numbers in shared recipes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extra.muted,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            Section("AI import") {
                Body("Reads recipes from photos and PDFs with Google Gemini.")
                if (state.aiKeySaved) {
                    Text(
                        "Key saved",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingsOutlinedButton("Change", onOpenAiImport)
                        SettingsOutlinedButton("Remove", onRemoveAiKey)
                    }
                } else {
                    Text(
                        "No key yet",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.extra.muted,
                        modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
                    )
                    SettingsOutlinedButton("Set up", onOpenAiImport)
                }
            }

            Section("Back up") {
                Body(
                    "Saves every recipe, photo and your ingredient list into one .zip file. Keep it somewhere safe, " +
                        "like Google Drive or your computer, or send it to yourself.",
                )
                Text(
                    text = "Last backup: " + (state.lastBackupAt?.let {
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
                    } ?: "never"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
                )
                GreenButton("Back up now", onClick = onBackUp, enabled = !state.busy)
            }

            Section("Restore") {
                Body(
                    "Moving to a new phone? Pick a backup file and everything in it comes back. " +
                        "This replaces all recipes currently on this phone.",
                )
                Spacer(Modifier.height(14.dp))
                // Same shape as the green button; M3 1.4 defaults outlined content to a grey that reads as disabled.
                OutlinedButton(
                    onClick = { confirmRestore = true },
                    enabled = !state.busy,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    CookIcon(CookIcons.Restore, null, size = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Restore from file")
                }
            }

            Section("Recycle bin") {
                Body("Deleted recipes wait here until you restore them or delete them forever.")
                Spacer(Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onOpenBin,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    CookIcon(CookIcons.Delete, null, size = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.binCount > 0) "Open recycle bin (${state.binCount})" else "Open recycle bin")
                }
            }

            if (update != null) {
                Section("App updates") { UpdateSection(update, BuildConfig.VERSION_NAME, onUpdateTap) }
            }

            Section("About") {
                Body(
                    "Cookbook ${BuildConfig.VERSION_NAME}. Your recipes stay on this phone: no account, no server. " +
                        "The app goes online only to look for and fetch updates, and for AI import.",
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Fonts: Fraunces and Inter (SIL Open Font License). Icons: Phosphor (MIT).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extra.muted,
                )
            }
        }
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Replace everything?") },
            text = { Text("Restoring replaces all recipes, photos and ingredients on this phone with the ones in the backup file.") },
            confirmButton = { TextButton(onClick = { confirmRestore = false; onRestore() }) { Text("Choose file") } },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Spacer(Modifier.height(30.dp))
    SectionHeader(title)
    Spacer(Modifier.height(12.dp))
    content()
}

@Composable
private fun SettingsOutlinedButton(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = Modifier.height(48.dp),
    ) { Text(text) }
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

/** A round sample of [accent] in the shade the current light or dark look would use, named underneath. */
@Composable
private fun Swatch(accent: Accent, selected: Boolean, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val fill = Color(if (dark) accent.dark else accent.light)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(46.dp)
                .border(2.dp, if (selected) fill else Color.Transparent, CircleShape)
                .padding(5.dp)
                .background(fill, CircleShape),
        ) {
            if (selected) CookIcon(CookIcons.CheckBold, null, tint = if (dark) Color(accent.onDark) else Color.White, size = 18.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            accent.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.extra.muted,
        )
    }
}

@Composable
private fun ChoiceOption(label: String, icon: Int, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(shape)
            .then(if (selected) Modifier.background(MaterialTheme.extra.tint) else Modifier)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 14.dp),
    ) {
        CookIcon(icon, null, tint = color, size = 20.dp)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = color)
    }
}
