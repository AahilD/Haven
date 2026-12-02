package com.haven.app.ui.theme

import androidx.compose.ui.graphics.Color

/*
 * The shared theme used by the personal website and StatGarden (Obsidian vault:
 * Theme/Theme & Color Palette). Only palette swatches, or the few additions listed in that note.
 */

// Palette
val Orange        = Color(0xFFF88436)
val RoyalBlue     = Color(0xFF3D45AA)
val Red           = Color(0xFFDA3D20)
val PaleYellow    = Color(0xFFFFF19B)
val ForestGreen   = Color(0xFF2E5A44)
val DustyRose     = Color(0xFFE4A5A2)
val Terracotta    = Color(0xFFB86B67)
val MutedLavender = Color(0xFF988BC7)
val DeepPlum      = Color(0xFF4E3B68)
val WarmMocha     = Color(0xFF8C6D53)
val WarmSand      = Color(0xFFD8C7B5)
val SlateTeal     = Color(0xFF4E878C)
val PastelSeafoam = Color(0xFFB2D3D2)

// Neutrals
val Obsidian  = Color(0xFF0B0B0C)
val Charcoal  = Color(0xFF141416)
val Porcelain = Color(0xFFFCFCFC)

// Additions from the theme note (text, overlays and borders the palette doesn't cover)
val OrangeInk      = Color(0xFFB8501A) // small orange text on light backgrounds; #F88436 is too faint
val InkLight       = Color(0xFF18181B) // main text, light mode (also text on solid orange)
val InkLight2      = Color(0xFF52525B) // secondary text, light mode
val InkDark        = Color(0xFFF4F4F5) // main text, dark mode
val InkDark2       = Color(0xFFA1A1AA) // secondary text, dark mode
val OverlayDark    = Color(0xFF1C1C20) // dark popovers and sheets
val BorderDark     = Color(0xFF232326)
val BorderDarkBold = Color(0xFF34343A)

/** The six-colour stripe, in order, same as the website and StatGarden. */
val StripeColors = listOf(Red, Orange, PaleYellow, PastelSeafoam, SlateTeal, RoyalBlue)
