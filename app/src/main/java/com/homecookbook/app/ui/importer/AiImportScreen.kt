package com.homecookbook.app.ui.importer

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homecookbook.app.ui.appViewModel
import com.homecookbook.app.ui.components.BackTitleRow
import com.homecookbook.app.ui.components.GreenButton
import com.homecookbook.app.ui.components.ReadableWidth
import com.homecookbook.app.ui.components.SectionHeader
import com.homecookbook.app.ui.components.UnderlineField
import com.homecookbook.app.ui.theme.extra

@Composable
fun AiImportRoute(
    thenImport: Boolean,
    /** Opened from Settings' Change: start on the empty field. */
    change: Boolean,
    onBack: () -> Unit,
    /** The file the owner picked after saving the key; null when the picker was closed. */
    onPicked: (Uri?) -> Unit,
) {
    val vm = appViewModel { c -> AiImportViewModel(c.importKey, startEditing = change) { c.recipeReader } }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { onPicked(it) }
    LaunchedEffect(state.done) {
        if (state.done) {
            vm.doneHandled()
            if (thenImport) pick.launch(ImportMimeTypes)
        }
    }
    AiImportScreen(
        state = state,
        onBack = onBack,
        onDraft = vm::onDraft,
        onSave = vm::save,
        onChange = vm::change,
        onRemove = vm::remove,
        onOpenStudio = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com")))
            } catch (_: ActivityNotFoundException) {
            }
        },
    )
}

@Composable
fun AiImportScreen(
    state: AiImportUiState,
    onBack: () -> Unit,
    onDraft: (String) -> Unit,
    onSave: () -> Unit,
    onChange: () -> Unit,
    onRemove: () -> Unit,
    onOpenStudio: () -> Unit,
) {
    val focus = LocalFocusManager.current
    var show by rememberSaveable { mutableStateOf(false) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .wrapContentWidth()
                .widthIn(max = ReadableWidth)
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            BackTitleRow("AI import", onBack)
            Spacer(Modifier.height(12.dp))
            Text(
                "The app sends the photo or PDF you pick to Google's Gemini, which reads the recipe. " +
                    "Nothing is sent until you pick a file.",
                style = MaterialTheme.typography.bodyMedium,
            )

            if (state.savedKey && !state.editing) {
                Spacer(Modifier.height(30.dp))
                Text("Key saved", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                    SmallOutlined("Change", onChange)
                    SmallOutlined("Remove", onRemove)
                }
            } else {
                Spacer(Modifier.height(30.dp))
                SectionHeader("Get a free key")
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("1. Open aistudio.google.com and sign in with your Google account", style = MaterialTheme.typography.bodyMedium)
                    Text("2. Tap \"Get API key\", then \"Create API key\"", style = MaterialTheme.typography.bodyMedium)
                    Text("3. Copy the key and paste it here", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    "Don't add a card or billing: without it the key stays free.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extra.muted,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Spacer(Modifier.height(14.dp))
                SmallOutlined("Open Google AI Studio", onOpenStudio)
                Spacer(Modifier.height(24.dp))
                UnderlineField(
                    value = state.draft,
                    onValueChange = onDraft,
                    label = "Your key",
                    placeholder = "Paste it here",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                    trailing = {
                        TextButton(onClick = { show = !show }) { Text(if (show) "Hide" else "Show") }
                    },
                )
                if (state.checking) {
                    Text("Checking the key…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.extra.muted, modifier = Modifier.padding(top = 10.dp))
                }
                state.error?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 10.dp))
                }
                Spacer(Modifier.height(16.dp))
                GreenButton(
                    "Save",
                    onClick = { focus.clearFocus(); onSave() },
                    enabled = !state.checking && state.draft.isNotBlank(),
                )
            }
        }
    }
}

@Composable
internal fun SmallOutlined(text: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        modifier = Modifier.height(48.dp),
    ) { Text(text) }
}
