package de.kronhardt.vorsatz.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import de.kronhardt.vorsatz.R

/**
 * Atkinson Hyperlegible Next for every type role (FR-UI-3, D-29). Bundled variable font (SIL OFL 1.1,
 * licenses/OFL-AtkinsonHyperlegibleNext.txt); each weight is a variation instance of the same file.
 */
private fun atkinson(weight: Int, italic: Boolean = false) = Font(
    resId = if (italic) R.font.atkinson_hyperlegible_next_italic else R.font.atkinson_hyperlegible_next,
    weight = FontWeight(weight),
    style = if (italic) FontStyle.Italic else FontStyle.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Atkinson = FontFamily(
    listOf(400, 500, 700).flatMap { w -> listOf(atkinson(w), atkinson(w, italic = true)) },
)

private val Default = Typography()

private fun TextStyle.atkinson() = copy(fontFamily = Atkinson)

/** M3 type scale (sizes and line heights unchanged), set in Atkinson Hyperlegible Next. */
val VorsatzTypography = Typography(
    displayLarge = Default.displayLarge.atkinson(),
    displayMedium = Default.displayMedium.atkinson(),
    displaySmall = Default.displaySmall.atkinson(),
    headlineLarge = Default.headlineLarge.atkinson(),
    headlineMedium = Default.headlineMedium.atkinson(),
    headlineSmall = Default.headlineSmall.atkinson(),
    titleLarge = Default.titleLarge.atkinson(),
    titleMedium = Default.titleMedium.atkinson(),
    titleSmall = Default.titleSmall.atkinson(),
    bodyLarge = Default.bodyLarge.atkinson(),
    bodyMedium = Default.bodyMedium.atkinson(),
    bodySmall = Default.bodySmall.atkinson(),
    labelLarge = Default.labelLarge.atkinson(),
    labelMedium = Default.labelMedium.atkinson(),
    labelSmall = Default.labelSmall.atkinson(),
)
