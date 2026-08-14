package com.haven.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * One place for the app's motion, so transitions feel like the same product rather than five
 * separate ones.
 *
 * Before this, durations were picked per call site — `tween(300)` in four cards, `tween(350)`/
 * `tween(300)` for overlay enter/exit, and a bare `animateContentSize()` in StocksCard that used
 * Compose's default and visibly animated differently from its neighbours.
 *
 * Two Material 3 motion principles are worth stating, because they're the reason these aren't all
 * the same number:
 *
 * 1. **Exits are faster than entrances.** Something arriving should decelerate into place so the
 *    eye can follow it; something leaving should get out of the way. Equal durations make dismissal
 *    feel sluggish, which is what the old 350-in/300-out was doing.
 * 2. **Size and position changes want springs, not curves.** A spring settles based on the distance
 *    it actually travels, so a card growing SMALL->MEDIUM and one growing SMALL->LARGE both feel
 *    right. A fixed duration makes the short move feel slow and the long one feel rushed.
 */
object Motion {

    /** Brief, for small state changes that shouldn't draw attention. */
    const val DURATION_SHORT = 200

    /** The default for anything the user is actively watching. */
    const val DURATION_MEDIUM = 350

    // Material 3's emphasized easing pair. Decelerate for entrances (fast start, gentle landing),
    // accelerate for exits (gentle start, fast departure).
    private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    /**
     * Card grow/shrink. Spring rather than tween so the distance travelled sets the timing —
     * see the note above about SMALL->MEDIUM versus SMALL->LARGE.
     */
    val cardResize: FiniteAnimationSpec<IntSize> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    /** Full-screen overlay sliding in (chat, article reader). */
    val overlayEnter: FiniteAnimationSpec<IntOffset> =
        tween(DURATION_MEDIUM, easing = EmphasizedDecelerate)

    /** Overlay dismissal — deliberately quicker than [overlayEnter]. */
    val overlayExit: FiniteAnimationSpec<IntOffset> =
        tween(DURATION_SHORT, easing = EmphasizedAccelerate)

    /** Colour transitions (edit-mode highlight) — matches the fade timing. */
    val colorChange: FiniteAnimationSpec<Color> = tween(DURATION_MEDIUM, easing = EmphasizedDecelerate)

    /** Generic Dp transitions (border widths, spacing) — matches the fade timing. */
    val dpChange: FiniteAnimationSpec<Dp> = tween(DURATION_MEDIUM, easing = EmphasizedDecelerate)

    /** Fades paired with the overlay slides, so scrim and content move together. */
    val fadeIn: FiniteAnimationSpec<Float> = tween(DURATION_MEDIUM, easing = EmphasizedDecelerate)
    val fadeOut: FiniteAnimationSpec<Float> = tween(DURATION_SHORT, easing = EmphasizedAccelerate)
}
