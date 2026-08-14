package com.haven.app.ui.cards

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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

// Distance before the card snaps to the next size. Expressed in dp and converted at gesture time:
// the old value was 80 raw *pixels*, which on a ~2.6x-density screen is barely 30dp of finger
// travel, so cards changed size almost as soon as you touched the handle.
private val DRAG_THRESHOLD_DP = 96.dp

@Composable
fun ResizeHandle(
    currentSize: CardSize,
    onResize: (CardSize) -> Unit
) {
    var dragAccumulator by remember { mutableFloatStateOf(0f) }
    val size = rememberUpdatedState(currentSize)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            // Keyed on Unit, not currentSize: re-keying tears down and rebuilds the gesture
            // detector the instant a resize fires — mid-drag — which made the handle feel jumpy.
            // The current size is read through rememberUpdatedState instead so it stays fresh.
            .pointerInput(Unit) {
                val threshold = DRAG_THRESHOLD_DP.toPx()
                detectVerticalDragGestures(
                    onDragEnd = { dragAccumulator = 0f },
                    onDragCancel = { dragAccumulator = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumulator += dragAmount

                        when {
                            dragAccumulator > threshold -> {
                                val next = when (size.value) {
                                    CardSize.SMALL  -> CardSize.MEDIUM
                                    CardSize.MEDIUM -> CardSize.LARGE
                                    CardSize.LARGE  -> CardSize.LARGE
                                }
                                if (next != size.value) onResize(next)
                                dragAccumulator = 0f
                            }
                            dragAccumulator < -threshold -> {
                                val prev = when (size.value) {
                                    CardSize.LARGE  -> CardSize.MEDIUM
                                    CardSize.MEDIUM -> CardSize.SMALL
                                    CardSize.SMALL  -> CardSize.SMALL
                                }
                                if (prev != size.value) onResize(prev)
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
                .background(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(2.dp)
                )
        )
    }
}
