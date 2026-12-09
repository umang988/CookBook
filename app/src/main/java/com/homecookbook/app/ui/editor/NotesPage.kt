package com.homecookbook.app.ui.editor

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.homecookbook.app.ui.theme.extra

@Composable
internal fun NotesPage(state: EditorUiState, actions: EditorActions) {
    val notes = state.draft.notes
    val style = MaterialTheme.typography.bodyLarge
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = LocalPageBottomSpace.current),
    ) {
        PageHeader(EditorPage.NOTES)
        BasicTextField(
            value = notes,
            onValueChange = actions.onNotes,
            textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                .padding(14.dp)
                .semantics { contentDescription = "Notes" },
            decorationBox = { inner ->
                Box {
                    if (notes.isEmpty()) {
                        Text("Tips, swaps, what to change next time…", style = style, color = MaterialTheme.extra.muted.copy(alpha = 0.7f))
                    }
                    inner()
                }
            },
        )
    }
}
