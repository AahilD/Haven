package com.haven.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/*
 * Role map, the same jobs the colours do on the website and StatGarden:
 *  - primary          orange as text and icons (Orange Ink in light mode, where #F88436 is too faint)
 *  - primaryContainer solid orange fills (FAB, your chat bubbles, today), dark text on top
 *  - secondary        Royal Blue; secondaryContainer is Haven's own seafoam (its website card colour)
 *  - tertiary         "up" / good (Forest Green light, Pastel Seafoam dark, where green is too dark)
 *  - error            Red
 *  - surfaceVariant   the sunken fill for inputs, chips and source cards (StatGarden's --sunken)
 * surfaceTint is transparent so tonal elevation never washes surfaces orange.
 */
val HavenLightColorScheme = lightColorScheme(
    primary                 = OrangeInk,
    onPrimary               = Color.White,
    primaryContainer        = Orange,
    onPrimaryContainer      = InkLight,
    inversePrimary          = Orange,
    secondary               = RoyalBlue,
    onSecondary             = Color.White,
    secondaryContainer      = PastelSeafoam,
    onSecondaryContainer    = InkLight,
    tertiary                = ForestGreen,
    onTertiary              = Color.White,
    tertiaryContainer       = PastelSeafoam,
    onTertiaryContainer     = ForestGreen,
    error                   = Red,
    onError                 = Color.White,
    errorContainer          = DustyRose,
    onErrorContainer        = InkLight,
    background              = WarmSand,
    onBackground            = InkLight,
    surface                 = Color.White,
    onSurface               = InkLight,
    surfaceVariant          = Porcelain,
    onSurfaceVariant        = InkLight2,
    surfaceTint             = Color.Transparent,
    inverseSurface          = Charcoal,
    inverseOnSurface        = InkDark,
    outline                 = WarmMocha,
    outlineVariant          = WarmSand,
    surfaceBright           = Color.White,
    surfaceDim              = WarmSand,
    surfaceContainerLowest  = Color.White,
    surfaceContainerLow     = Color.White,
    surfaceContainer        = Color.White,
    surfaceContainerHigh    = Porcelain,
    surfaceContainerHighest = Porcelain,
)

val HavenDarkColorScheme = darkColorScheme(
    primary                 = Orange,
    onPrimary               = Charcoal,
    primaryContainer        = Orange,
    onPrimaryContainer      = Charcoal,
    inversePrimary          = OrangeInk,
    secondary               = RoyalBlue,
    onSecondary             = Color.White,
    secondaryContainer      = Color(0xFF1D3537), // website's dark Haven banner: Slate Teal into Obsidian
    onSecondaryContainer    = PastelSeafoam,
    tertiary                = PastelSeafoam,
    onTertiary              = Charcoal,
    tertiaryContainer       = Color(0xFF1D3537),
    onTertiaryContainer     = PastelSeafoam,
    error                   = Red,
    onError                 = Color.White,
    errorContainer          = Color(0xFF3C1C18), // Red 20% over Charcoal
    onErrorContainer        = DustyRose,
    background              = Obsidian,
    onBackground            = InkDark,
    surface                 = Charcoal,
    onSurface               = InkDark,
    surfaceVariant          = Obsidian,
    onSurfaceVariant        = InkDark2,
    surfaceTint             = Color.Transparent,
    inverseSurface          = Porcelain,
    inverseOnSurface        = InkLight,
    outline                 = BorderDarkBold,
    outlineVariant          = BorderDark,
    surfaceBright           = OverlayDark,
    surfaceDim              = Obsidian,
    surfaceContainerLowest  = Obsidian,
    surfaceContainerLow     = Charcoal,
    surfaceContainer        = Charcoal,
    surfaceContainerHigh    = OverlayDark,
    surfaceContainerHighest = OverlayDark,
)

/** Theme geometry: 12 cards and sheets, 8 buttons and inputs, 6 chips. */
val HavenShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small      = RoundedCornerShape(6.dp),
    medium     = RoundedCornerShape(8.dp),
    large      = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

enum class ThemeChoice { LIGHT, DARK, SYSTEM, MATERIAL_YOU }

@Composable
fun HavenTheme(
    themeChoice: ThemeChoice = ThemeChoice.SYSTEM,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val isDark = when (themeChoice) {
        ThemeChoice.LIGHT        -> false
        ThemeChoice.DARK         -> true
        ThemeChoice.SYSTEM,
        ThemeChoice.MATERIAL_YOU -> isSystemInDarkTheme()
    }

    val colorScheme = when (themeChoice) {
        ThemeChoice.MATERIAL_YOU -> if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else                     -> if (isDark) HavenDarkColorScheme else HavenLightColorScheme
    }

    // Status and navigation bar icons follow the app's theme, not the phone's: with the phone in
    // dark mode and Haven on Light, the clock and battery were white on Warm Sand.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography  = HavenTypography,
        shapes      = HavenShapes,
        content     = content
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 8dp buttons, per the theme. Material's Button/TextButton shape is fixed to a pill and doesn't
 * read [Shapes], so every call passes this.
 */
val ButtonShape = RoundedCornerShape(8.dp)
