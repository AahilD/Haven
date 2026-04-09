# Haven — Theming

---

## Theme Options

Haven offers three themes selectable in Settings:

| Theme | Description | Android Version |
|---|---|---|
| **Light** | Static light theme, Haven brand colors | All |
| **Dark** | Static dark theme, Haven brand colors | All |
| **Material You** | Dynamic color pulled from user's wallpaper | Android 12+ (API 31+) |

Material You should be the default on supported devices, falling back to Light on older ones.

---

## Implementation

### Theme Entry Point

```kotlin
// ui/theme/Theme.kt

@Composable
fun HavenTheme(
    themeChoice: ThemeChoice = ThemeChoice.SYSTEM,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val isDark = when (themeChoice) {
        ThemeChoice.LIGHT  -> false
        ThemeChoice.DARK   -> true
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.MATERIAL_YOU -> isSystemInDarkTheme()
    }

    val colorScheme = when {
        themeChoice == ThemeChoice.MATERIAL_YOU -> {
            if (isDark) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        isDark -> HavenDarkColorScheme
        else   -> HavenLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = HavenTypography,
        content = content
    )
}

enum class ThemeChoice {
    LIGHT, DARK, SYSTEM, MATERIAL_YOU
}
```

---

## Haven Brand Colors

Used for Light and Dark static themes. Material You ignores these in favor of wallpaper-derived colors.

```kotlin
// ui/theme/Color.kt

// Brand
val HavenBlue       = Color(0xFF4A90D9)
val HavenBlueDark   = Color(0xFF2C6FAC)
val HavenAccent     = Color(0xFF7EC8C8)

// Light scheme surfaces
val LightBackground = Color(0xFFF8F9FB)
val LightSurface    = Color(0xFFFFFFFF)
val LightOnSurface  = Color(0xFF1A1C1E)

// Dark scheme surfaces
val DarkBackground  = Color(0xFF0F1117)
val DarkSurface     = Color(0xFF1C1F26)
val DarkOnSurface   = Color(0xFFE2E4E9)
```

```kotlin
// Light
val HavenLightColorScheme = lightColorScheme(
    primary       = HavenBlue,
    onPrimary     = Color.White,
    secondary     = HavenAccent,
    background    = LightBackground,
    surface       = LightSurface,
    onSurface     = LightOnSurface
)

// Dark
val HavenDarkColorScheme = darkColorScheme(
    primary       = HavenBlueDark,
    onPrimary     = Color.White,
    secondary     = HavenAccent,
    background    = DarkBackground,
    surface       = DarkSurface,
    onSurface     = DarkOnSurface
)
```

---

## Typography

```kotlin
// ui/theme/Type.kt

val HavenTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily  = FontFamily.Default,
        fontWeight  = FontWeight.SemiBold,
        fontSize    = 28.sp
    ),
    titleMedium = TextStyle(
        fontWeight  = FontWeight.Medium,
        fontSize    = 16.sp
    ),
    bodyMedium = TextStyle(
        fontWeight  = FontWeight.Normal,
        fontSize    = 14.sp
    ),
    labelSmall = TextStyle(
        fontWeight  = FontWeight.Normal,
        fontSize    = 11.sp,
        letterSpacing = 0.5.sp
    )
)
```

---

## Persisting Theme Choice

Store the user's selection in `HavenPreferences` via DataStore:

```kotlin
// data/local/prefs/HavenPreferences.kt

val THEME_KEY = stringPreferencesKey("theme_choice")

suspend fun saveTheme(choice: ThemeChoice) {
    dataStore.edit { it[THEME_KEY] = choice.name }
}

val themeFlow: Flow<ThemeChoice> = dataStore.data.map {
    ThemeChoice.valueOf(it[THEME_KEY] ?: ThemeChoice.MATERIAL_YOU.name)
}
```

---

## Settings UI

```kotlin
// Three options shown in SettingsScreen
// Material You option only visible on Android 12+

@Composable
fun ThemeSelector(current: ThemeChoice, onSelect: (ThemeChoice) -> Unit) {
    val options = listOf(
        ThemeChoice.LIGHT,
        ThemeChoice.DARK,
        ThemeChoice.SYSTEM,
        ThemeChoice.MATERIAL_YOU
    )
    // Render as segmented button or radio group
}
```

---

## Notes

- Material You (`dynamicColorScheme`) is available on all supported devices since Min SDK is 31
- `SYSTEM` follows the device light/dark toggle and is the safe default
- Dashboard cards should use `MaterialTheme.colorScheme.surface` and `surfaceVariant` so they adapt automatically across all three themes
- Avoid hardcoding colors in card composables — always reference the theme
