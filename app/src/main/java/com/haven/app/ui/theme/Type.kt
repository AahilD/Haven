package com.haven.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Roboto, requested by name rather than left to [FontFamily.Default].
 *
 * The default resolves to whatever the OEM ships as the system sans, which on non-stock Android is
 * often a substituted face — so text drifted between devices. Asking for "sans-serif" by device
 * family name pins it to Roboto without bundling ~500KB of font binary, and falls back gracefully
 * on anything that genuinely lacks it.
 */
private val Roboto = FontFamily(Font(DeviceFontFamilyName("sans-serif")))

/**
 * Applies one family across the entire Material scale.
 *
 * Only four styles used to be overridden, and those set weight/size without a family — so the other
 * eleven silently kept Material's default. Every style is covered here so nothing renders in a
 * different face depending on which one a composable happened to use.
 */
private fun Typography.withFamily(family: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family)
)

val HavenTypography = Typography().withFamily(Roboto).run {
    copy(
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 28.sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Medium, fontSize = 16.sp),
        bodyMedium = bodyMedium.copy(fontWeight = FontWeight.Normal, fontSize = 14.sp),
        labelSmall = labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.5.sp)
    )
}
