package com.homecookbook.app.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex

/**
 * Drag-to-reorder for a short list laid out in a Column (rows are positions, not keyed items).
 * The row being dragged follows the finger; each time it passes half of a neighbour, the two swap.
 */
class ReorderState {
    var dragging by mutableStateOf<Int?>(null)
        internal set
    internal var offset by mutableFloatStateOf(0f)
    internal val heights = mutableStateMapOf<Int, Int>()
}

@Composable
fun rememberReorderState(): ReorderState = remember { ReorderState() }

/** Put on each row: measures it, and lifts and moves the one being dragged. */
fun Modifier.reorderItem(state: ReorderState, index: Int): Modifier = this
    .onSizeChanged { state.heights[index] = it.height }
    .zIndex(if (state.dragging == index) 1f else 0f)
    .graphicsLayer {
        val active = state.dragging == index
        translationY = if (active) state.offset else 0f
        shadowElevation = if (active) 12f else 0f
    }

/** Put on the row's drag handle. Screen readers get "Move up" / "Move down" actions instead. */
fun Modifier.reorderHandle(state: ReorderState, index: Int, count: Int, onMove: (from: Int, to: Int) -> Unit): Modifier = composed {
    val currentIndex by rememberUpdatedState(index)
    val move by rememberUpdatedState(onMove)
    this
        .semantics {
            customActions = buildList {
                if (index > 0) add(CustomAccessibilityAction("Move up") { onMove(index, index - 1); true })
                if (index < count - 1) add(CustomAccessibilityAction("Move down") { onMove(index, index + 1); true })
            }
        }
        .pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { state.dragging = currentIndex; state.offset = 0f },
                onDragEnd = { state.dragging = null; state.offset = 0f },
                onDragCancel = { state.dragging = null; state.offset = 0f },
                onDrag = { change, amount ->
                    change.consume()
                    state.offset += amount.y
                    val i = state.dragging ?: return@detectDragGestures
                    val below = state.heights[i + 1]
                    val above = state.heights[i - 1]
                    if (below != null && state.offset > below / 2f) {
                        move(i, i + 1); state.dragging = i + 1; state.offset -= below
                    } else if (above != null && state.offset < -above / 2f) {
                        move(i, i - 1); state.dragging = i - 1; state.offset += above
                    }
                },
            )
        }
}
