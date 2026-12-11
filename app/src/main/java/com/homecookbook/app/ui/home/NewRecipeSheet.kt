package com.homecookbook.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons

/** The + button's two choices. Choosing one closes the sheet and then does it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewRecipeSheet(onDismiss: () -> Unit, onTypeItIn: () -> Unit, onImport: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text("New recipe", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            SheetRow(CookIcons.Edit, "Type it in") { onDismiss(); onTypeItIn() }
            SheetRow(CookIcons.Pdf, "Import from a photo or PDF") { onDismiss(); onImport() }
        }
    }
}

@Composable
private fun SheetRow(icon: Int, text: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick),
    ) {
        CookIcon(icon, null, size = 24.dp)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
