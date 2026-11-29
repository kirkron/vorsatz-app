package de.kronhardt.vorsatz.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

/**
 * Accessibility helpers (D-90, FR-UI-5).
 * - [a11yHeading]: screen and section titles, so TalkBack users can jump between them.
 * - [a11yLive]: text whose change should be spoken (quiz result, a moved block, the lock screen title).
 * - [scaledWithFont]: widths that hold text (time columns, the day grid's gutter) grow with the system font size.
 */
fun Modifier.a11yHeading(): Modifier = semantics { heading() }

fun Modifier.a11yLive(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

@Composable
fun scaledWithFont(base: Dp, maxScale: Float = 1.8f): Dp = base * LocalDensity.current.fontScale.coerceIn(1f, maxScale)

/** True when the system font is large enough that one-line layouts need to give way. */
@Composable
fun largeFont(): Boolean = LocalDensity.current.fontScale > 1.3f
