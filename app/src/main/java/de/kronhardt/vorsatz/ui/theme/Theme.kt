package de.kronhardt.vorsatz.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Vorsatz theme (FR-UI-2, D-45).
 * Default: the generated brand scheme (Color.kt). Wallpaper-based dynamic color is opt-in (a setting from M1+).
 * Role meanings are fixed in brand/STYLEGUIDE.md: tertiary (orange) means "planned/committed" only.
 */
@Composable
fun VorsatzTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> BrandDarkColors
        else -> BrandLightColors
    }
    MaterialTheme(colorScheme = colorScheme, typography = VorsatzTypography, content = content)
}
