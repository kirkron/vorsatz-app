package de.kronhardt.vorsatz.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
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
fun BrandMark(size: Int, modifier: Modifier = Modifier) {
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
            contentDescription = stringResource(R.string.logo_description),
            modifier = Modifier.requiredSize((size * 1.5f).dp),
        )
    }
}
