package com.haven.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

val HavenLightColorScheme = lightColorScheme(
    primary    = HavenBlue,
    onPrimary  = Color.White,
    secondary  = HavenAccent,
    background = LightBackground,
    surface    = LightSurface,
    onSurface  = LightOnSurface
)

val HavenDarkColorScheme = darkColorScheme(
    primary    = HavenBlueDark,
    onPrimary  = Color.White,
    secondary  = HavenAccent,
    background = DarkBackground,
    surface    = DarkSurface,
    onSurface  = DarkOnSurface
)

enum class ThemeChoice { LIGHT, DARK, SYSTEM, MATERIAL_YOU }

@Composable
fun HavenTheme(
    themeChoice: ThemeChoice = ThemeChoice.MATERIAL_YOU,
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
        ThemeChoice.DARK         -> HavenDarkColorScheme
        ThemeChoice.LIGHT        -> HavenLightColorScheme
        ThemeChoice.SYSTEM       -> if (isDark) HavenDarkColorScheme else HavenLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography  = HavenTypography,
        content     = content
    )
}
