package com.haven.app.ui.cards

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

// Drag threshold in pixels before snapping to next size
private const val DRAG_THRESHOLD = 80f

@Composable
fun ResizeHandle(
    currentSize: CardSize,
    onResize: (CardSize) -> Unit
) {
    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    val alpha by animateFloatAsState(
        targetValue = 1f,
        label = "handle_alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .pointerInput(currentSize) {
                detectVerticalDragGestures(
                    onDragEnd = { dragAccumulator = 0f },
                    onDragCancel = { dragAccumulator = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumulator += dragAmount

                        when {
                            dragAccumulator > DRAG_THRESHOLD -> {
                                val next = when (currentSize) {
                                    CardSize.SMALL  -> CardSize.MEDIUM
                                    CardSize.MEDIUM -> CardSize.LARGE
                                    CardSize.LARGE  -> CardSize.LARGE
                                }
                                if (next != currentSize) onResize(next)
                                dragAccumulator = 0f
                            }
                            dragAccumulator < -DRAG_THRESHOLD -> {
                                val prev = when (currentSize) {
                                    CardSize.LARGE  -> CardSize.MEDIUM
                                    CardSize.MEDIUM -> CardSize.SMALL
                                    CardSize.SMALL  -> CardSize.SMALL
                                }
                                if (prev != currentSize) onResize(prev)
                                dragAccumulator = 0f
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(4.dp)
                .alpha(alpha)
                .background(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(2.dp)
                )
        )
    }
}
