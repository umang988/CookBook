package com.homecookbook.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.GreenButton
import com.homecookbook.app.ui.theme.extra
import com.homecookbook.app.update.UpdateState
import com.homecookbook.app.update.megabytes
import com.homecookbook.app.update.readableNotes
import kotlin.math.roundToInt

/**
 * Settings › App updates: one line saying where things are, and one button that does the next step
 * (check again, update now, install, try again). [current] is this app's version.
 */
@Composable
fun UpdateSection(state: UpdateState, current: String, onTap: () -> Unit) {
    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.Downloaded -> state.release
        is UpdateState.Failed -> state.release
        UpdateState.Checking, UpdateState.UpToDate -> null
    }
    val size = release?.let { megabytes(it.apkSize) }
    Column(Modifier.fillMaxWidth()) {
        when (state) {
            UpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Line("Looking for a new version…")
            }
            UpdateState.UpToDate -> Line("You have the latest version, $current.")
            is UpdateState.Available -> {
                Text(
                    "Update available: ${state.release.version}" + size?.let { " ($it)" }.orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Line("You have $current. Recipes, photos and settings stay as they are.", muted = true)
            }
            is UpdateState.Downloading -> {
                val done = state.progress?.let { "${(it * 100).roundToInt()}%" + size?.let { s -> " of $s" }.orEmpty() } ?: "starting"
                Line("Downloading ${state.release.version} · $done")
                Spacer(Modifier.height(10.dp))
                val progress = state.progress
                if (progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            is UpdateState.Downloaded ->
                Line("Ready to install ${state.release.version}. Tap Update on the screen Android shows.")
            is UpdateState.Failed -> Text(
                state.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }

        when (state) {
            UpdateState.UpToDate -> OutlineButton("Check again", onTap)
            is UpdateState.Available -> Button("Update now", onTap)
            is UpdateState.Downloaded -> Button("Install", onTap)
            is UpdateState.Failed -> OutlineButton("Try again", onTap)
            UpdateState.Checking, is UpdateState.Downloading -> Unit
        }

        if (release != null && release.notes.isNotBlank()) WhatsNew(readableNotes(release.notes))

        Text(
            "Updates come from the app's GitHub page. Nothing about you or your recipes is sent.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.extra.muted,
            modifier = Modifier.padding(top = 14.dp),
        )
    }
}

@Composable
private fun Line(text: String, muted: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (muted) MaterialTheme.extra.muted else MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
private fun Button(text: String, onClick: () -> Unit) {
    Spacer(Modifier.height(14.dp))
    GreenButton(text, onClick = onClick)
}

/** Same look as Settings' other outlined buttons (Restore from file, Open recycle bin). */
@Composable
private fun OutlineButton(text: String, onClick: () -> Unit) {
    Spacer(Modifier.height(14.dp))
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = PaddingValues(horizontal = 20.dp),
        modifier = Modifier.height(48.dp),
    ) {
        Text(text)
    }
}

/** "What's new", closed until tapped: the release's notes as plain text. */
@Composable
private fun WhatsNew(notes: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = if (open) "Hide what's new" else "Show what's new") { open = !open },
    ) {
        Text(
            "What's new",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        CookIcon(
            CookIcons.CaretDown, null, size = 18.dp,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.rotate(if (open) 180f else 0f),
        )
    }
    // In full: Settings scrolls, and one version's notes are short.
    if (open) Text(notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.extra.muted)
}
