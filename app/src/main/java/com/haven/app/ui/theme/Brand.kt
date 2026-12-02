package com.haven.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The six-colour stripe band from the website and StatGarden (the Arc Raiders nod). */
@Composable
fun Stripes(modifier: Modifier = Modifier, height: Dp = 6.dp) {
    Row(modifier.fillMaxWidth().height(height)) {
        StripeColors.forEach { c ->
            Box(Modifier.weight(1f).fillMaxHeight().background(c))
        }
    }
}

/** A title in Jost caps with wide tracking: card titles, section headings, Ghost's name. */
@Composable
fun CapsTitle(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = CapsTitleStyle,
    color: Color = MaterialTheme.colorScheme.onSurface,
    textAlign: TextAlign? = null,
) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = style,
        color = color,
        textAlign = textAlign,
        maxLines = 1,
    )
}
