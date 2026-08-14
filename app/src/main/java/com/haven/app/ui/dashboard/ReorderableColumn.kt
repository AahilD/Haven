package com.haven.app.ui.dashboard

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Minimal long-press drag-to-reorder for a [androidx.compose.foundation.lazy.LazyColumn], written
 * here rather than pulled in as a dependency — the dashboard has a handful of items and only needs
 * vertical moves, which is a fraction of what a general reorder library carries.
 *
 * Works on item *keys* rather than indices so it stays correct as the LazyColumn recomposes: the
 * dragged item is identified once on long-press, and each move is reported as a from/to index pair
 * that the caller persists.
 */
private const val SWAP_MARGIN_FRACTION = 0.25f

class ReorderState(
    val listState: LazyListState,
    private val onMove: (from: Int, to: Int) -> Unit,
    private val onCommit: () -> Unit
) {
    var draggingKey by mutableStateOf<Any?>(null)
        private set
    var dragOffset by mutableFloatStateOf(0f)
        private set

    private var draggingIndex by mutableIntStateOf(-1)

    fun onDragStart(key: Any) {
        val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        draggingKey = key
        draggingIndex = info.index
        dragOffset = 0f
    }

    fun onDrag(deltaY: Float) {
        if (draggingKey == null) return
        dragOffset += deltaY

        val visible = listState.layoutInfo.visibleItemsInfo
        val current = visible.firstOrNull { it.index == draggingIndex } ?: return
        val currentCenter = current.offset + current.size / 2f + dragOffset

        // Only swap once the dragged card's centre passes a neighbour's *centre*, not merely
        // overlaps its bounds. The bounds test fired the moment a tall card's centre touched the
        // edge of a short one, so cards flip-flopped constantly during a slow drag.
        val target = visible
            .filter { it.index != draggingIndex && it.index != 0 } // index 0 is the header
            .minByOrNull { kotlin.math.abs((it.offset + it.size / 2f) - currentCenter) }
            ?: return

        // Hysteresis: the dragged centre must clear the neighbour's centre by a margin, not merely
        // touch it. Without the margin, a card resting near a boundary swapped back and forth on
        // tiny finger movements. Scaled to the neighbour so tall and short cards behave the same.
        val targetCenter = target.offset + target.size / 2f
        val margin = (target.size * SWAP_MARGIN_FRACTION)
        val movingDown = target.index > draggingIndex
        val crossed = if (movingDown) {
            currentCenter > targetCenter + margin
        } else {
            currentCenter < targetCenter - margin
        }
        if (!crossed) return

        onMove(draggingIndex, target.index)
        // Keep the finger visually anchored to the card after the list shifts underneath it.
        dragOffset -= (target.offset - current.offset)
        draggingIndex = target.index
    }

    fun onDragEnd() {
        val wasDragging = draggingKey != null
        draggingKey = null
        draggingIndex = -1
        dragOffset = 0f
        if (wasDragging) onCommit()
    }
}

@Composable
fun rememberReorderState(
    listState: LazyListState,
    onMove: (from: Int, to: Int) -> Unit,
    onCommit: () -> Unit
): ReorderState = remember(listState) { ReorderState(listState, onMove, onCommit) }

/** Attach to an item to make it a long-press drag handle for reordering. */
fun Modifier.reorderable(state: ReorderState, key: Any): Modifier =
    this.pointerInput(key) {
        detectDragGesturesAfterLongPress(
            onDragStart = { state.onDragStart(key) },
            onDrag = { change, dragAmount ->
                change.consume()
                state.onDrag(dragAmount.y)
            },
            onDragEnd = { state.onDragEnd() },
            onDragCancel = { state.onDragEnd() }
        )
    }
