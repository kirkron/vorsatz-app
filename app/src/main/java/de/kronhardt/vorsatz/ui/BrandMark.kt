package de.kronhardt.vorsatz.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R

/**
 * The launcher icon as an in-app mark (FR-UI-10). Brand surfaces appear only on welcome/end screens
 * (brand/STYLEGUIDE.md §3.2 rule 4). The gradient hex values are fixed brand values, not theme roles.
 */
@Composable
fun BrandMark(size: Int, modifier: Modifier = Modifier, decorative: Boolean = false) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFC49AFF), Color(0xFF4F3F68)))),
        contentAlignment = Alignment.Center,
    ) {
        // The foreground layer is a 108 dp canvas whose middle 72 dp is the visible icon, so it is drawn
        // at 1.5x the tile and clipped. requiredSize() is needed: size() would be capped by the parent's
        // constraints and squeeze the whole 108 dp canvas into the tile.
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = if (decorative) null else stringResource(R.string.logo_description),
            modifier = Modifier.requiredSize((size * 1.5f).dp),
        )
    }
}

/**
 * The mark with its animation (D-63): today pops, the leap sweeps along its arc, the planned day pops when it lands.
 * Plays once when shown; respects the system "remove animations" setting by showing the end state (FR-UI-6).
 */
@OptIn(androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi::class)
@Composable
fun AnimatedBrandMark(size: Int, modifier: Modifier = Modifier, decorative: Boolean = false) {
    val image = AnimatedImageVector.animatedVectorResource(R.drawable.anim_leap)
    var atEnd by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { atEnd = true }
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFC49AFF), Color(0xFF4F3F68)))),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = rememberAnimatedVectorPainter(image, atEnd),
            contentDescription = if (decorative) null else stringResource(R.string.logo_description),
            modifier = Modifier.requiredSize((size * 1.5f).dp),
        )
    }
}
