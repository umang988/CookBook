package com.homecookbook.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecookbook.app.domain.Hint
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.theme.extra

/** Room the strip takes under the steps while one is being typed (the line on top included). */
internal val HintStripHeight = 53.dp

/**
 * Tappable hints just above the keyboard while a step is typed: ingredients tinted, phrases outlined, best first.
 * Always the same height, so the steps don't jump as hints come and go. Ends with a button that closes the keyboard.
 */
@Composable
internal fun HintStrip(hints: List<Hint>, onPick: (Hint) -> Unit, onHideKeyboard: () -> Unit, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    // New letters bring new hints: show the best ones, not wherever the row was last scrolled to.
    LaunchedEffect(hints) { scroll.scrollTo(0) }
    Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        HorizontalDivider(color = MaterialTheme.extra.hairlineSoft)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(HintStripHeight - 1.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).horizontalScroll(scroll).padding(horizontal = 12.dp),
            ) {
                hints.forEach { hint -> HintChip(hint, onClick = { onPick(hint) }) }
            }
            IconButton(onClick = onHideKeyboard, modifier = Modifier.size(48.dp)) {
                CookIcon(CookIcons.Keyboard, "Hide keyboard", size = 20.dp, tint = MaterialTheme.extra.muted)
            }
        }
    }
}

@Composable
private fun HintChip(hint: Hint, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(36.dp)
            .then(
                if (hint.ingredient) Modifier.background(MaterialTheme.extra.tint, shape)
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape),
            )
            .clip(shape)
            // Clickable only takes focus in keyboard (non-touch) mode, so a tap leaves the cursor in the step.
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
    ) {
        Text(
            hint.text,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
            color = if (hint.ingredient) MaterialTheme.extra.onTint else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}
