package de.kronhardt.vorsatz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.ui.theme.VorsatzTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VorsatzTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    M0Screen()
                }
            }
        }
    }
}

/** M0 placeholder (milestone M0): proves theme, font, strings and the brand mark. Replaced in M1+. */
@Composable
fun M0Screen() {
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BrandMark(size = 120)
        Text(stringResource(R.string.m0_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.m0_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.m0_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The launcher icon as an in-app mark (brand/STYLEGUIDE.md: brand surfaces only on onboarding/end screens).
 * Brand gradient colors are fixed brand values, not theme roles, by design of the style guide.
 */
@Composable
fun BrandMark(size: Int) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFC49AFF), Color(0xFF4F3F68)))),
        contentAlignment = Alignment.Center,
    ) {
        // The foreground layer is a 108 dp canvas whose middle 72 dp is the visible icon (FR-UI-10),
        // so it is drawn at 1.5x the tile and clipped. requiredSize() is needed: size() would be capped
        // by the parent's constraints and squeeze the whole 108 dp canvas into the tile.
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = stringResource(R.string.logo_description),
            modifier = Modifier.requiredSize((size * 1.5f).dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun M0Preview() {
    VorsatzTheme { Surface { M0Screen() } }
}
