package com.haven.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.haven.app.R

/*
 * The shared theme's three faces, same as the website and StatGarden:
 *  - Jost: names, titles, headings (bundled, latin subset, 500/600)
 *  - Roboto: body and everyday UI (the system face, asked for by name so OEM skins can't swap it)
 *  - JetBrains Mono: small labels, numbers, times (bundled, 400/500)
 */
val Jost = FontFamily(
    Font(R.font.jost_medium, FontWeight.Medium),
    Font(R.font.jost_semibold, FontWeight.SemiBold),
)

val Roboto = FontFamily(
    Font(DeviceFontFamilyName("sans-serif"), FontWeight.Normal),
    Font(DeviceFontFamilyName("sans-serif"), FontWeight.Medium),
    Font(DeviceFontFamilyName("sans-serif"), FontWeight.Bold),
)

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
)

private fun TextStyle.jost(tracking: Double = 0.02) =
    copy(fontFamily = Jost, fontWeight = FontWeight.Medium, letterSpacing = tracking.em)

private fun TextStyle.roboto(weight: FontWeight = FontWeight.Normal) =
    copy(fontFamily = Roboto, fontWeight = weight)

/** Every style gets a family, so nothing falls back to Material's default face. */
val HavenTypography = Typography().run {
    copy(
        displayLarge   = displayLarge.jost(0.04),
        displayMedium  = displayMedium.jost(0.04),
        displaySmall   = displaySmall.jost(0.04),
        headlineLarge  = headlineLarge.jost(0.04).copy(fontSize = 28.sp),
        headlineMedium = headlineMedium.jost(0.04),
        headlineSmall  = headlineSmall.jost(0.04),
        titleLarge     = titleLarge.jost(),
        titleMedium    = titleMedium.jost().copy(fontSize = 16.sp),
        titleSmall     = titleSmall.jost(),
        bodyLarge      = bodyLarge.roboto(),
        bodyMedium     = bodyMedium.roboto().copy(fontSize = 14.sp),
        bodySmall      = bodySmall.roboto(),
        labelLarge     = labelLarge.roboto(FontWeight.Medium),
        labelMedium    = labelMedium.roboto(FontWeight.Medium),
        labelSmall     = labelSmall.copy(
            fontFamily = JetBrainsMono, fontWeight = FontWeight.Normal,
            fontSize = 11.sp, letterSpacing = 0.02.em
        ),
    )
}

/**
 * Title-card caps: Jost, wide tracking. Compose has no text-transform, so callers pass text that's
 * already uppercased (see [CapsTitle]).
 */
val CapsTitleStyle = TextStyle(
    fontFamily = Jost, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 0.12.em
)
