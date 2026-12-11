package com.homecookbook.app.ui.importer

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import coil3.compose.AsyncImage
import com.homecookbook.app.data.importer.ImportFailure
import com.homecookbook.app.ui.appViewModel
import com.homecookbook.app.ui.components.BackTitleRow
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.GreenButton
import com.homecookbook.app.ui.components.ReadableWidth
import com.homecookbook.app.ui.theme.extra

/** The mime types the file picker offers for an import. */
val ImportMimeTypes = arrayOf("image/*", "application/pdf")

@Composable
fun ImportRoute(
    uri: String,
    onBack: () -> Unit,
    onDone: (recipeId: Long, message: String) -> Unit,
    onOpenAiImport: () -> Unit,
    onTypeItIn: () -> Unit,
) {
    val vm = appViewModel(key = "import-$uri") { c -> ImportViewModel(createSavedStateHandle(), Uri.parse(uri), c.importer, c.importResults) }
    val state by vm.state.collectAsStateWithLifecycle()
    val current by vm.uri.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) vm.retryWith(picked)
    }
    val leave = { vm.cancel(); onBack() }
    BackHandler(onBack = leave)
    LaunchedEffect(state) {
        (state as? ImportUiState.Done)?.takeIf { !it.handled }?.let {
            vm.doneHandled()
            onDone(it.recipeId, it.message)
        }
    }
    val type = remember(current) { runCatching { context.contentResolver.getType(current) }.getOrNull() }
    val isPdf = type == "application/pdf" || (type == null && current.toString().endsWith(".pdf", ignoreCase = true))
    ImportScreen(
        state = state,
        preview = current,
        isPdf = isPdf,
        onCancel = leave,
        onRetry = vm::retry,
        onChooseAnother = { pick.launch(ImportMimeTypes) },
        onOpenAiImport = onOpenAiImport,
        onTypeItIn = onTypeItIn,
    )
}

@Composable
fun ImportScreen(
    state: ImportUiState,
    preview: Uri,
    isPdf: Boolean,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onChooseAnother: () -> Unit,
    onOpenAiImport: () -> Unit,
    onTypeItIn: () -> Unit,
) {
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
            BackTitleRow("Import", onCancel)
            Spacer(Modifier.height(20.dp))
            Preview(preview, isPdf)
            Spacer(Modifier.height(28.dp))
            when (state) {
                ImportUiState.Reading, is ImportUiState.Done -> Reading(onCancel)
                is ImportUiState.Failed -> Failed(state.failure, onRetry, onChooseAnother, onOpenAiImport, onTypeItIn)
            }
        }
    }
}

@Composable
private fun Preview(uri: Uri, isPdf: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (isPdf) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CookIcon(CookIcons.Pdf, null, size = 56.dp, tint = MaterialTheme.extra.muted)
                Spacer(Modifier.height(8.dp))
                Text("PDF", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.extra.muted)
            }
        } else {
            AsyncImage(model = uri, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Reading(onCancel: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
        Spacer(Modifier.height(18.dp))
        Text("Reading your recipe…", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text("This can take up to half a minute.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.extra.muted)
        Spacer(Modifier.height(24.dp))
        SmallOutlined("Cancel", onCancel)
    }
}

@Composable
private fun Failed(
    failure: ImportFailure,
    onRetry: () -> Unit,
    onChooseAnother: () -> Unit,
    onOpenAiImport: () -> Unit,
    onTypeItIn: () -> Unit,
) {
    // The key messages are one text: Google's refusal, whichever way it was found.
    val keyProblem = failure == ImportFailure.KEY_REFUSED || failure == ImportFailure.NO_KEY
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(failure.message, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        GreenButton("Try again", onRetry)
        SmallOutlined("Choose another file", onChooseAnother)
        if (keyProblem) SmallOutlined("Open AI import", onOpenAiImport)
        if (failure == ImportFailure.REFUSED) SmallOutlined("Type it in", onTypeItIn)
    }
}
