# Haven — UI & Brand Redesign Specification
*For Automated Agent Execution*

---

## 1. Overview & Brand Alignment

This document provides complete, unambiguous, file-by-file code replacements and design guidelines to unify the visual identity of **Haven** with the creator's **Personal Website** and **YouTube / Dissected Lab** design system.

### The Unified Brand Language
- **Base Backgrounds**: Obsidian Deep Black (`#0B0B0C`) for Dark Mode / Crisp Porcelain (`#FCFCFC`) for Light Mode.
- **Card Surfaces**: Raised Charcoal (`#141416`) with subtle `1px` structural borders (`#232326` Dark / `#E7E7E9` Light) rather than heavy drop shadows.
- **Primary Accent**: Ember Orange (`#F88436`) for Ghost active states, eye glows, primary buttons, and focus highlights.
- **Secondary Accent**: Deep Indigo / Royal Blue (`#3D45AA`) for tags, search badges, weather accents.
- **Semantic Accents**: Signal Red (`#DA3D20`) for negative stock trends/overdue tasks, Pale Amber (`#FFF19B`) for warnings/highlights.
- **Iconography**: Minimalist, authentic **Destiny 1/2 Ghost** vector graphic featuring 4 angled diamond shell plates and a distinct glowing central eye.

---

## 2. File Implementation Map

```
app/
├── src/main/res/drawable/
│   ├── ic_ghost.xml                  <-- [CREATE] Full 24dp/48dp Destiny Ghost vector
│   └── ic_ghost_notification.xml     <-- [REPLACE] Minimal status bar silhouette
├── src/main/java/com/haven/app/ui/
│   ├── theme/
│   │   ├── Color.kt                  <-- [REPLACE] New brand color tokens
│   │   ├── Theme.kt                  <-- [REPLACE] M3 ColorScheme mapping
│   │   └── Type.kt                   <-- [REPLACE] Typography hierarchy & letter-spacing
│   └── cards/
│       └── DashboardCard.kt          <-- [REPLACE] 1px wireframe border styling
```

---

## 3. Step-by-Step Code Replacements

### Step 1: Create `app/src/main/res/drawable/ic_ghost.xml`
Create the detailed Destiny Ghost icon with the 4 angled shell plates and illuminated center core:

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">

    <!-- Top Wing Plate -->
    <path
        android:fillColor="?attr/colorControlNormal"
        android:pathData="M12,2 L15,8 L12,9.8 L9,8 Z" />

    <!-- Bottom Wing Plate -->
    <path
        android:fillColor="?attr/colorControlNormal"
        android:pathData="M12,22 L9,16 L12,14.2 L15,16 Z" />

    <!-- Left Wing Plate -->
    <path
        android:fillColor="?attr/colorControlNormal"
        android:pathData="M2,12 L8,9 L9.8,12 L8,15 Z" />

    <!-- Right Wing Plate -->
    <path
        android:fillColor="?attr/colorControlNormal"
        android:pathData="M22,12 L16,15 L14.2,12 L16,9 Z" />

    <!-- Central Core Hexagon -->
    <path
        android:fillColor="?attr/colorControlNormal"
        android:pathData="M12,7.5 L15.5,9.5 L15.5,14.5 L12,16.5 L8.5,14.5 L8.5,9.5 Z" />

    <!-- Central Eye / Pupil (Ghost Glowing Core) -->
    <path
        android:fillColor="#F88436"
        android:pathData="M12,10.2 A1.8,1.8 0 1,0 12,13.8 A1.8,1.8 0 1,0 12,10.2 Z" />
</vector>
```

---

### Step 2: Replace `app/src/main/res/drawable/ic_ghost_notification.xml`
Clean monochrome silhouette for status bar notifications:

```xml
<?xml version="1.0" encoding="utf-8"?>
<!--
  Minimal monochrome Destiny Ghost silhouette for Android status bar / notifications.
  Draws as an alpha mask respecting system tinting.
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">

    <!-- 4 Angled Diamond Plates -->
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M12,1.8 L15.2,8.2 L12,10.2 L8.8,8.2 Z" />
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M12,22.2 L8.8,15.8 L12,13.8 L15.2,15.8 Z" />
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M1.8,12 L8.2,8.8 L10.2,12 L8.2,15.2 Z" />
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M22.2,12 L15.8,15.2 L13.8,12 L15.8,8.8 Z" />

    <!-- Center Core & Eye -->
    <path
        android:fillColor="#FFFFFF"
        android:pathData="M12,7.8 L15.2,9.8 L15.2,14.2 L12,16.2 L8.8,14.2 L8.8,9.8 Z" />
    <!-- Negative space cutout for eye pupil -->
    <path
        android:fillColor="#00000000"
        android:pathData="M12,10.5 A1.5,1.5 0 1,0 12,13.5 A1.5,1.5 0 1,0 12,10.5 Z" />
</vector>
```

---

### Step 3: Replace `app/src/main/java/com/haven/app/ui/theme/Color.kt`

```kotlin
package com.haven.app.ui.theme

import androidx.compose.ui.graphics.Color

// ==========================================
// UNIFIED BRAND SYSTEM (Website + YouTube + Haven)
// ==========================================

// Primary Accents
val EmberOrange      = Color(0xFFF88436) // Brand primary accent & Ghost eye
val RoyalIndigo      = Color(0xFF3D45AA) // Secondary brand / informational
val SignalRed        = Color(0xFFDA3D20) // Alert / Negative stock deltas
val PaleSunlight     = Color(0xFFFFF19B) // Warm warning / highlight

// Dark Scheme (Obsidian & Charcoal)
val ObsidianBg       = Color(0xFF0B0B0C)
val CharcoalSurface  = Color(0xFF141416)
val DarkBorder       = Color(0xFF232326)
val TextLightPrimary = Color(0xFFF4F4F5)
val TextLightMuted   = Color(0xFFA1A1AA)
val TextLightDim     = Color(0xFF5B5B61)

// Light Scheme (Porcelain & Clean White)
val PorcelainBg      = Color(0xFFFCFCFC)
val PureWhiteSurface = Color(0xFFFFFFFF)
val LightBorder      = Color(0xFFE7E7E9)
val TextDarkPrimary  = Color(0xFF18181B)
val TextDarkMuted    = Color(0xFF52525B)
val TextDarkDim      = Color(0xFFA1A1AA)

// Backward-compatible Aliases
val HavenBlue        = EmberOrange
val HavenBlueDark    = EmberOrange
val HavenAccent      = RoyalIndigo
val LightBackground  = PorcelainBg
val LightSurface     = PureWhiteSurface
val LightOnSurface   = TextDarkPrimary
val DarkBackground   = ObsidianBg
val DarkSurface      = CharcoalSurface
val DarkOnSurface    = TextLightPrimary
```

---

### Step 4: Replace `app/src/main/java/com/haven/app/ui/theme/Theme.kt`

```kotlin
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
    primary              = EmberOrange,
    onPrimary            = Color.White,
    primaryContainer     = Color(0xFFFFECE5),
    onPrimaryContainer   = Color(0xFF5A1D05),
    secondary            = RoyalIndigo,
    onSecondary          = Color.White,
    secondaryContainer   = Color(0xFFE3E6FF),
    onSecondaryContainer = Color(0xFF0C1366),
    tertiary             = PaleSunlight,
    error                = SignalRed,
    onError              = Color.White,
    background           = PorcelainBg,
    onBackground         = TextDarkPrimary,
    surface              = PureWhiteSurface,
    onSurface            = TextDarkPrimary,
    surfaceVariant       = Color(0xFFF4F4F5),
    onSurfaceVariant     = TextDarkMuted,
    outline              = LightBorder
)

val HavenDarkColorScheme = darkColorScheme(
    primary              = EmberOrange,
    onPrimary            = Color(0xFF381202),
    primaryContainer     = Color(0xFF5A2208),
    onPrimaryContainer   = Color(0xFFFFDBCD),
    secondary            = RoyalIndigo,
    onSecondary          = Color.White,
    secondaryContainer   = Color(0xFF232A78),
    onSecondaryContainer = Color(0xFFD6DBFF),
    tertiary             = PaleSunlight,
    error                = SignalRed,
    onError              = Color.White,
    background           = ObsidianBg,
    onBackground         = TextLightPrimary,
    surface              = CharcoalSurface,
    onSurface            = TextLightPrimary,
    surfaceVariant       = Color(0xFF1B1B1E),
    onSurfaceVariant     = TextLightMuted,
    outline              = DarkBorder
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
```

---

### Step 5: Replace `app/src/main/java/com/haven/app/ui/theme/Type.kt`

```kotlin
package com.haven.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val HavenTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily    = FontFamily.Default,
        fontWeight    = FontWeight.SemiBold,
        fontSize      = 28.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily    = FontFamily.Default,
        fontWeight    = FontWeight.SemiBold,
        fontSize      = 22.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily    = FontFamily.Default,
        fontWeight    = FontWeight.SemiBold,
        fontSize      = 16.sp,
        letterSpacing = (-0.2).sp
    ),
    bodyLarge = TextStyle(
        fontFamily    = FontFamily.Default,
        fontWeight    = FontWeight.Normal,
        fontSize      = 15.sp,
        lineHeight    = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily    = FontFamily.Default,
        fontWeight    = FontWeight.Normal,
        fontSize      = 13.5.sp,
        lineHeight    = 19.sp
    ),
    labelSmall = TextStyle(
        fontFamily    = FontFamily.Default,
        fontWeight    = FontWeight.SemiBold,
        fontSize      = 10.sp,
        letterSpacing = 1.1.sp // Uppercase micro-tracking
    ),
    labelMedium = TextStyle(
        fontFamily    = FontFamily.Monospace,
        fontWeight    = FontWeight.Normal,
        fontSize      = 11.sp,
        letterSpacing = 0.4.sp // Monospace numbers & timing badges
    )
)
```

---

### Step 6: Replace `app/src/main/java/com/haven/app/ui/cards/DashboardCard.kt`

```kotlin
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
import com.haven.app.ui.theme.Motion

private val CardShape = RoundedCornerShape(12.dp)

/**
 * The shell every dashboard card sits in:
 * - 1px crisp outline border matching the website aesthetic
 * - 12dp rounded corners
 * - Flat elevation with subtle contrast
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
    val borderColor by animateColorAsState(
        targetValue = if (editMode) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outline,
        animationSpec = Motion.colorChange,
        label = "cardBorderColor"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (editMode) 2.dp else 1.dp,
        animationSpec = Motion.dpChange,
        label = "cardBorderWidth"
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
            .padding(horizontal = 14.dp, vertical = 8.dp),
        space = 0.dp
    ) {
        sizes.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == current,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = sizes.size),
                label = {
                    Text(
                        text = when (option) {
                            CardSize.SMALL -> "Small"
                            CardSize.MEDIUM -> "Medium"
                            CardSize.LARGE -> "Large"
                        },
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            )
        }
    }
}
```

---

## 4. Verification

After executing changes, compile the project to verify all types and resources:
```bash
./gradlew assembleDebug
```
Ensure there are no unresolved references to theme colors or drawables.
