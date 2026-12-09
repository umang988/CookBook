package com.homecookbook.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.VideoLink
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.RecipeImage
import com.homecookbook.app.ui.components.Stepper
import com.homecookbook.app.ui.components.UnderlineField
import com.homecookbook.app.ui.theme.AmountStyle
import com.homecookbook.app.ui.theme.extra
import java.io.File

private val TileSize = 86.dp

@Composable
internal fun DetailsPage(state: EditorUiState, photoFile: (String) -> File, actions: EditorActions) {
    val draft = state.draft
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = LocalPageBottomSpace.current),
    ) {
        PageHeader(EditorPage.DETAILS, title = if (state.isNew) "New recipe" else "Details")
        PhotoRow(draft.photos, photoFile, state.busy, actions)
        Spacer(Modifier.height(22.dp))
        UnderlineField(
            value = draft.name,
            onValueChange = actions.onName,
            label = "Recipe name",
            placeholder = "e.g. Paneer butter masala",
            textStyle = MaterialTheme.typography.titleLarge,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Spacer(Modifier.height(20.dp))
        UnderlineField(
            value = draft.description,
            onValueChange = actions.onDescription,
            label = "Short description",
            placeholder = "Optional",
            singleLine = false,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Spacer(Modifier.height(24.dp))
        // Two boxes of the same height side by side, labels on one line (as in the mockup).
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Serves", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extra.muted)
                Spacer(Modifier.height(6.dp))
                Stepper(
                    value = draft.servings?.toString() ?: "–",
                    onMinus = { actions.onServings(-1) },
                    onPlus = { actions.onServings(1) },
                    minusDescription = "Fewer servings",
                    plusDescription = "More servings",
                )
            }
            Column(Modifier.weight(1f)) {
                Text("Makes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extra.muted)
                Spacer(Modifier.height(6.dp))
                WeightBox(draft.weight, draft.weightUnit, actions.onWeight, actions.onWeightUnit)
            }
        }
        Spacer(Modifier.height(4.dp))
        LabelsSection(draft, state.mainIngredientChoices, actions)
        Spacer(Modifier.height(24.dp))
        UnderlineField(
            value = draft.videoUrl,
            onValueChange = actions.onVideoUrl,
            label = "YouTube link",
            placeholder = "Optional — paste the video's link",
            leading = { CookIcon(CookIcons.Video, null, tint = MaterialTheme.extra.muted, size = 20.dp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
        )
        if (draft.videoUrl.isNotBlank() && VideoLink.of(draft.videoUrl) == null) {
            Text(
                "This doesn't look like a web link",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** "Optional" number field with a g | kg switch inside the same 44dp box as the servings stepper. */
@Composable
private fun WeightBox(weight: String, unit: MeasureUnit, onWeight: (String) -> Unit, onUnit: (MeasureUnit) -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val style = AmountStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Normal)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(44.dp).clip(shape).border(1.dp, MaterialTheme.colorScheme.outline, shape),
    ) {
        BasicTextField(
            value = weight,
            onValueChange = onWeight,
            singleLine = true,
            textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f).padding(start = 12.dp, end = 4.dp).semantics { contentDescription = "Makes" },
            decorationBox = { inner ->
                Box {
                    if (weight.isEmpty()) Text("Optional", style = style, color = MaterialTheme.extra.muted.copy(alpha = 0.7f))
                    inner()
                }
            },
        )
        Row(Modifier.fillMaxHeight().selectableGroup()) {
            listOf(MeasureUnit.GRAM, MeasureUnit.KILOGRAM).forEach { option ->
                val selected = option == unit
                Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.extra.hairline))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(min = 40.dp)
                        .then(if (selected) Modifier.background(MaterialTheme.extra.tint) else Modifier)
                        .selectable(selected = selected, role = Role.RadioButton) { onUnit(option) },
                ) {
                    Text(
                        option.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                        color = if (selected) MaterialTheme.extra.onTint else MaterialTheme.extra.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoRow(photos: List<String>, photoFile: (String) -> File, busy: Boolean, actions: EditorActions) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        Box {
            var menu by remember { mutableStateOf(false) }
            val outline = MaterialTheme.colorScheme.outline
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .size(TileSize)
                    .clip(RoundedCornerShape(6.dp))
                    .drawBehind {
                        drawRoundRect(
                            color = outline,
                            cornerRadius = CornerRadius(6.dp.toPx()),
                            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                        )
                    }
                    .clickable(role = Role.Button) { menu = true },
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    CookIcon(CookIcons.AddPhoto, null, tint = MaterialTheme.colorScheme.primary, size = 24.dp)
                    Spacer(Modifier.height(4.dp))
                    Text("Add photos", style = MaterialTheme.typography.labelSmall)
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Choose from gallery") },
                    leadingIcon = { CookIcon(CookIcons.Gallery, null, size = 20.dp) },
                    onClick = { menu = false; actions.onPickPhotos() },
                )
                DropdownMenuItem(
                    text = { Text("Take a photo") },
                    leadingIcon = { CookIcon(CookIcons.Camera, null, size = 20.dp) },
                    onClick = { menu = false; actions.onTakePhoto() },
                )
            }
        }
        photos.forEach { name ->
            Box {
                var menu by remember { mutableStateOf(false) }
                val isCover = photos.firstOrNull() == name
                Box(
                    Modifier
                        .size(TileSize)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { menu = true }
                        .semantics { contentDescription = if (isCover) "Cover photo" else "Photo" },
                ) {
                    RecipeImage(photoFile(name), "", Modifier.fillMaxSize())
                    if (isCover) {
                        Text(
                            "Cover",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(5.dp)
                                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (!isCover) DropdownMenuItem(text = { Text("Make cover") }, onClick = { menu = false; actions.onMakeCover(name) })
                    DropdownMenuItem(text = { Text("Remove") }, onClick = { menu = false; actions.onRemovePhoto(name) })
                }
            }
        }
        Spacer(Modifier.width(4.dp))
    }
}
