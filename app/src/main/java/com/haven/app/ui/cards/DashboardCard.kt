package com.haven.app.ui.cards

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haven.app.ui.theme.ButtonShape
import com.haven.app.ui.theme.Motion

private val CardShape = RoundedCornerShape(12.dp)

/**
 * The shell every dashboard card sits in: surface, corner radius, elevation, resize animation, and
 * — only while editing — a size selector and a highlight border.
 *
 * Four of the five cards repeated this block verbatim and the fifth (Stocks) had drifted to a Card
 * at a different elevation with no resize control at all. Centralising it fixes that by
 * construction rather than by keeping five copies in sync.
 *
 * @param editMode drives both the visible highlight and whether the size selector exists at all.
 * @param resizable cards in a not-connected state have nothing to resize.
 */
@Composable
fun DashboardCard(
    size: CardSize,
    onResize: (CardSize) -> Unit,
    modifier: Modifier = Modifier,
    editMode: Boolean = false,
    resizable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    // A 1px hairline at rest (the theme's wireframe look, no shadow), orange 2px while editing.
    // Animated so entering edit mode reads as a state change rather than a hard cut.
    val borderColor by animateColorAsState(
        targetValue = if (editMode) MaterialTheme.colorScheme.primaryContainer
                      else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = Motion.colorChange,
        label = "editBorder"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (editMode) 2.dp else 1.dp,
        animationSpec = Motion.dpChange,
        label = "editBorderWidth"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = Motion.cardResize)
            .border(width = borderWidth, color = borderColor, shape = CardShape),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column {
            content()
            // Discrete buttons rather than a drag strip. A drag needed a distance threshold that
            // was either twitchy or sluggish, and it competed with the list for vertical gestures;
            // in a dedicated edit mode there's no reason not to just name the three sizes.
            AnimatedVisibility(visible = editMode && resizable) {
                CardSizeSelector(current = size, onSelect = onResize)
            }
        }
    }
}

@Composable
private fun CardSizeSelector(current: CardSize, onSelect: (CardSize) -> Unit) {
    val sizes = CardSize.entries
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        space = 0.dp
    ) {
        sizes.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == current,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = sizes.size, baseShape = ButtonShape),
                label = {
                    Text(
                        text = when (option) {
                            CardSize.SMALL -> "Small"
                            CardSize.MEDIUM -> "Medium"
                            CardSize.LARGE -> "Large"
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            )
        }
    }
}
