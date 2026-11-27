package de.kronhardt.vorsatz.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * Existing calendar events keep their own calendar color (brand/STYLEGUIDE.md §3.2): a tint of the
 * provider's DISPLAY_COLOR over the surface (24 % light, 34 % dark theme).
 */
@Composable
@ReadOnlyComposable
fun calendarTint(argb: Int): Color {
    val surface = MaterialTheme.colorScheme.surface
    val dark = surface.luminance() < 0.5f
    return lerp(surface, Color(argb).copy(alpha = 1f), if (dark) 0.34f else 0.24f)
}

/**
 * Text color on a calendar tint: onSurface if it reaches 4.5:1 (WCAG AA), otherwise whichever of
 * onSurface / inverseOnSurface has the higher contrast. Calendar colors are user-chosen, so this
 * must be checked per color rather than assumed (FR-UI-5).
 */
@Composable
@ReadOnlyComposable
fun textOnCalendarTint(background: Color): Color {
    val a = MaterialTheme.colorScheme.onSurface
    val b = MaterialTheme.colorScheme.inverseOnSurface
    val ca = contrast(a, background)
    return if (ca >= 4.5f || ca >= contrast(b, background)) a else b
}

fun contrast(x: Color, y: Color): Float {
    val lx = x.luminance(); val ly = y.luminance()
    return (maxOf(lx, ly) + 0.05f) / (minOf(lx, ly) + 0.05f)
}
