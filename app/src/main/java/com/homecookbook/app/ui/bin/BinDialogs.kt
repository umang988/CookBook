package com.homecookbook.app.ui.bin

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The owner's rule: a recipe never leaves the list, or comes back to it, from a single tap. Every move asks first.

/** Asked by Delete on the recipe page. */
@Composable
fun MoveToBinDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    Ask("Move $name to the recycle bin?", "You can bring it back from Settings → Recycle bin.", "Move to bin", onConfirm, onDismiss)

/** Asked by Restore, in the bin and on a binned recipe's page. */
@Composable
fun RestoreDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    Ask("Put $name back in your recipes?", null, "Restore", onConfirm, onDismiss)

/** Asked by Delete forever, in the bin and on a binned recipe's page. */
@Composable
fun DeleteForeverDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) =
    Ask(
        "Delete $name forever?",
        "It and its photos will be removed from this phone. This can't be undone.",
        "Delete forever",
        onConfirm,
        onDismiss,
    )

@Composable
private fun Ask(title: String, text: String?, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = text?.let { { Text(it) } },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "9 Dec 2026": when a recipe went to the bin. */
fun deletedDate(at: Long): String = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(at))
