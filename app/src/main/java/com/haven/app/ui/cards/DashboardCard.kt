package com.haven.app.ui.cards

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haven.app.ui.theme.Motion

/**
 * The shell every dashboard card sits in: surface, corner radius, elevation, resize animation, and
 * the resize handle.
 *
 * Four of the five cards repeated this block verbatim and the fifth (Stocks) had drifted — it used
 * a bare `animateContentSize()` with Compose's default spec, so it visibly resized differently from
 * its neighbours. Centralising it fixes that by construction rather than by remembering to keep
 * five copies in sync.
 *
 * @param showResizeHandle cards in a not-connected state hide it, since there's nothing to resize.
 */
@Composable
fun DashboardCard(
    size: CardSize,
    onResize: (CardSize) -> Unit,
    modifier: Modifier = Modifier,
    showResizeHandle: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = Motion.cardResize),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column {
            content()
            if (showResizeHandle) {
                ResizeHandle(currentSize = size, onResize = onResize)
            }
        }
    }
}
