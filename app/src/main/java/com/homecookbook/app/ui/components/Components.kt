package com.homecookbook.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.homecookbook.app.domain.AmountDisplay
import com.homecookbook.app.ui.theme.AmountStyle
import com.homecookbook.app.ui.theme.Fraunces
import com.homecookbook.app.ui.theme.OverlineStyle
import com.homecookbook.app.ui.theme.extra
import java.io.File
import kotlin.math.abs

/** Muted paper tints for recipes without a photo; the same name always gets the same one. */
private val placeholderTints = listOf(
    Color(0xFFE5ECE3) to Color(0xFF3F5A45), // sage
    Color(0xFFF1EADC) to Color(0xFF6E5A39), // sand
    Color(0xFFF2E4DC) to Color(0xFF7E4A38), // clay
    Color(0xFFE9E9E5) to Color(0xFF50534C), // stone
)

@Composable
fun RecipeImage(photo: File?, name: String, modifier: Modifier = Modifier, initialSize: Int = 40) {
    if (photo != null) {
        AsyncImage(model = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        val (paper, ink) = placeholderTints[abs(name.hashCode()) % placeholderTints.size]
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        Box(modifier.background(if (dark) ink.copy(alpha = 0.35f) else paper), contentAlignment = Alignment.Center) {
            Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "",
                style = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight.Medium, fontSize = initialSize.sp),
                color = if (dark) paper else ink,
            )
        }
    }
}

/** The amount side of an ingredient line: actual first (with "planned X" under it), or the planned amount. */
@Composable
fun AmountText(display: AmountDisplay, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.End) {
        if (display.primary.isNotEmpty()) {
            Text(display.primary, style = AmountStyle, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End)
        }
        display.secondary?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.extra.muted)
        }
    }
}

/**
 * A page's Back button with the page title beside it, on one line ("← Settings"). Pulled 12 dp left so the
 * arrow lines up with the content's left edge, as Back did when it sat on its own line above the title.
 */
@Composable
fun BackTitleRow(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.offset(x = (-12).dp)) {
        IconButton(onClick = onBack) { CookIcon(CookIcons.Back, "Back", size = 24.dp) }
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp).semantics { heading() },
        )
    }
}

/** Overline title with a hairline under it ("INGREDIENTS"). */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(title.uppercase(), style = OverlineStyle, color = MaterialTheme.extra.muted)
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.extra.hairline)
    }
}

/** A text field drawn as a label, the text, and one line under it (green while typing). */
@Composable
fun UnderlineField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String?,
    placeholder: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val lineColor = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label ?: placeholder },
        decorationBox = { inner ->
            Column {
                if (label != null) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extra.muted)
                    Spacer(Modifier.height(4.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.defaultMinSize(minHeight = 32.dp)) {
                    if (leading != null) {
                        leading()
                        Spacer(Modifier.width(8.dp))
                    }
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text(placeholder, style = textStyle, color = MaterialTheme.extra.muted.copy(alpha = 0.7f))
                        inner()
                    }
                    trailing?.invoke()
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(if (focused) 1.5.dp else 1.dp).background(lineColor))
            }
        },
    )
}

/** A rounded choice chip. [dashed] marks "already used"; [badge] shows the tap order (1, 2…); [leading] goes before the text. */
@Composable
fun PillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dashed: Boolean = false,
    badge: Int? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    val shape = RoundedCornerShape(50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(36.dp)
            .then(
                when {
                    selected -> Modifier.background(MaterialTheme.extra.tint, shape).border(1.dp, primary, shape)
                    dashed -> Modifier.drawBehind {
                        drawRoundRect(
                            color = outline,
                            cornerRadius = CornerRadius(size.height / 2),
                            style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                        )
                    }
                    else -> Modifier.border(1.dp, outline, shape)
                },
            )
            .clip(shape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics {
                this.selected = selected
                // The badge is drawn, not read as text: a screen reader says "peeled, order 2", not "2, peeled".
                if (badge != null) stateDescription = "order $badge"
            }
            .padding(horizontal = 12.dp),
    ) {
        if (badge != null) {
            Box(Modifier.size(16.dp).background(primary, CircleShape).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                Text("$badge", style = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onPrimary)
            }
            Spacer(Modifier.width(5.dp))
        }
        if (leading != null) {
            leading()
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = when {
                selected -> MaterialTheme.extra.onTint
                dashed -> MaterialTheme.extra.muted
                else -> MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
        )
    }
}

/** Text tabs with a green underline under the chosen one; scrolls sideways when there are many. */
@Composable
fun <T> UnderlineTabs(tabs: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        modifier = modifier.horizontalScroll(rememberScrollState()),
    ) {
        tabs.forEach { (key, label) ->
            val isSelected = key == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable(role = Role.Tab) { onSelect(key) }
                    .semantics { this.selected = isSelected }
                    .padding(vertical = 8.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.extra.muted,
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .height(2.dp)
                        .width(if (isSelected) 24.dp else 0.dp)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }
}

/** Round Back (outlined, 44dp) and Next/Finish (filled green, 52dp) buttons. */
@Composable
fun RoundNavButton(icon: Int, contentDescription: String, onClick: () -> Unit, filled: Boolean, modifier: Modifier = Modifier) {
    if (filled) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = modifier
                .size(52.dp)
                .shadow(6.dp, CircleShape, ambientColor = MaterialTheme.colorScheme.primary, spotColor = MaterialTheme.colorScheme.primary),
        ) {
            Box(contentAlignment = Alignment.Center) { CookIcon(icon, contentDescription, size = 22.dp) }
        }
    } else {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { CookIcon(icon, contentDescription, size = 20.dp) }
        }
    }
}

/** [−] 4 [+] without a keyboard. */
@Composable
fun Stepper(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusDescription: String,
    plusDescription: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.height(44.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
    ) {
        IconButton(onClick = onMinus) { CookIcon(CookIcons.MinusBold, minusDescription, tint = MaterialTheme.colorScheme.primary, size = 18.dp) }
        Text(
            value,
            style = AmountStyle.copy(fontSize = 16.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onPlus) { CookIcon(CookIcons.PlusBold, plusDescription, tint = MaterialTheme.colorScheme.primary, size = 18.dp) }
    }
}

@Composable
fun GreenButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        modifier = modifier.height(48.dp),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}
