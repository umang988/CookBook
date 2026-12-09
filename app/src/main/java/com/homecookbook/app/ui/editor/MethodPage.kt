package com.homecookbook.app.ui.editor

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.homecookbook.app.domain.Hint
import com.homecookbook.app.domain.MethodHints
import com.homecookbook.app.domain.StepText
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.rememberReorderState
import com.homecookbook.app.ui.components.reorderHandle
import com.homecookbook.app.ui.components.reorderItem
import com.homecookbook.app.ui.theme.extra

/**
 * One field per step. Enter starts the next step; the view model moves the cursor there through [EditorUiState.focusStep].
 * While a step is typed in, [HintStrip] sits under the steps (just above the keyboard) and [onTyping] is true, so the
 * editor can hide Back/Next. Closing the keyboard ends typing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MethodPage(state: EditorUiState, actions: EditorActions, onTyping: (Boolean) -> Unit = {}) {
    val steps = state.draft.steps
    val reorder = rememberReorderState()
    val requesters = remember { mutableMapOf<Int, FocusRequester>() }
    fun requester(index: Int) = requesters.getOrPut(index) { FocusRequester() }
    var focused by remember { mutableStateOf<Int?>(null) }
    // Each step's text with its cursor (and the keyboard's word being composed), as BasicTextField's String version
    // keeps it: the step's text always comes from the draft, so Enter, removing and reordering stay as they were.
    val fields = remember { mutableStateMapOf<Int, TextFieldValue>() }
    fun field(index: Int, text: String) = (fields[index] ?: TextFieldValue(text, TextRange(text.length))).copy(text = text)
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.focusStep, steps.size) {
        val target = state.focusStep ?: return@LaunchedEffect
        if (target in steps.indices) runCatching { requester(target).requestFocus() }
        actions.onStepFocusHandled()
    }

    val typing = focused?.takeIf { it in steps.indices }
    val reportTyping by rememberUpdatedState(onTyping)
    LaunchedEffect(typing != null) { reportTyping(typing != null) }
    DisposableEffect(Unit) { onDispose { reportTyping(false) } }

    // The keyboard closing any way (the Back gesture too) ends typing: the strip goes and Back/Next come back.
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(imeVisible) }
    LaunchedEffect(imeVisible) {
        if (imeWasVisible && !imeVisible) focusManager.clearFocus()
        imeWasVisible = imeVisible
    }

    val current = typing?.let { field(it, steps[it]) }
    val others = remember(steps, typing) { steps.filterIndexed { i, _ -> i != typing } }
    val book = remember(state.phraseBook, others) { state.phraseBook.plus(others) }
    val hints = remember(current, book, state.hintIngredients, steps) {
        if (current == null || !current.selection.collapsed) emptyList()
        else MethodHints.hints(current.text.take(current.selection.end), book, state.hintIngredients, steps)
    }
    fun pick(hint: Hint) {
        val index = typing ?: return
        val value = field(index, steps[index])
        val edit = MethodHints.apply(value.text, value.selection.end, hint)
        fields[index] = TextFieldValue(edit.text, TextRange(edit.cursor))
        actions.onStep(index, edit.text)
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = if (typing != null) 24.dp else LocalPageBottomSpace.current),
        ) {
            PageHeader(EditorPage.METHOD, modifier = Modifier.padding(horizontal = 20.dp))
            steps.forEachIndexed { index, text ->
                Column(Modifier.reorderItem(reorder, index).background(MaterialTheme.colorScheme.background)) {
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.widthIn(min = 26.dp).padding(top = 2.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        StepField(
                            value = field(index, text),
                            index = index,
                            onValueChange = { value ->
                                fields[index] = value
                                if (value.text != text) {
                                    val newLines = value.text.count { it == '\n' }
                                    if (newLines > 0) {
                                        // Enter mid-step: the moved text gets the cursor at its start, as in any editor.
                                        val moved = value.text.replace("\r", "").substringAfterLast('\n').trimStart()
                                        fields[index + newLines] = TextFieldValue(moved, TextRange(StepText.cursorInLast(value.text, value.selection.end)))
                                    }
                                    actions.onStep(index, value.text)
                                }
                            },
                            onBackspaceWhenEmpty = { if (index > 0) actions.onRemoveStep(index) },
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 4.dp)
                                .focusRequester(requester(index))
                                .onFocusChanged { if (it.isFocused) focused = index else if (focused == index) focused = null },
                        )
                        if (focused == index && steps.size > 1) {
                            IconButton(onClick = { actions.onRemoveStep(index) }, modifier = Modifier.size(36.dp)) {
                                CookIcon(CookIcons.Close, "Remove step", size = 16.dp, tint = MaterialTheme.extra.muted)
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(40.dp).reorderHandle(reorder, index, steps.size, actions.onMoveStep),
                        ) {
                            CookIcon(CookIcons.DragHandle, "Drag to reorder", size = 18.dp, tint = MaterialTheme.extra.muted.copy(alpha = 0.6f))
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.extra.hairlineSoft, modifier = Modifier.padding(horizontal = 20.dp))
                }
            }
            // Tapping the hint is a second way to start a step, for people who never close a line with Enter.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val last = steps.lastIndex
                        if (last >= 0 && steps[last].isNotBlank()) actions.onStep(last, steps[last] + "\n")
                        else if (last >= 0) runCatching { requester(last).requestFocus() }
                        else actions.onStep(0, "")
                    }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                CookIcon(CookIcons.Enter, null, size = 16.dp, tint = MaterialTheme.extra.muted)
                Spacer(Modifier.width(8.dp))
                Text("Press Enter to start the next step", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.extra.muted)
            }
        }
        if (typing != null) {
            HintStrip(
                hints = hints,
                onPick = ::pick,
                onHideKeyboard = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                },
            )
        }
    }
}

@Composable
private fun StepField(
    value: TextFieldValue,
    index: Int,
    onValueChange: (TextFieldValue) -> Unit,
    onBackspaceWhenEmpty: () -> Unit,
    modifier: Modifier,
) {
    val style = MaterialTheme.typography.bodyLarge
    val text = value.text
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Backspace && text.isEmpty()) {
                    onBackspaceWhenEmpty(); true
                } else false
            }
            .semantics { contentDescription = "Step ${index + 1}" },
        decorationBox = { inner ->
            Box {
                if (text.isEmpty()) {
                    Text(
                        if (index == 0) "Describe the first step" else "Next step",
                        style = style,
                        color = MaterialTheme.extra.muted.copy(alpha = 0.7f),
                    )
                }
                inner()
            }
        },
    )
}
