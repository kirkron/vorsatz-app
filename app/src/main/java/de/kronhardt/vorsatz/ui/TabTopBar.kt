package de.kronhardt.vorsatz.ui

import de.kronhardt.vorsatz.ui.a11yHeading
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow

/**
 * The one header for every main tab (D-61): the M3 Expressive large flexible top app bar (title in Display Small, 36 sp;
 * user feedback: the classic large bar's 28 sp looked too small). The big title sits low, which moves the content
 * towards the thumb (one-handed use), and collapses into a regular bar while scrolling. Pass [scroll] to the
 * Scaffold's `Modifier.nestedScroll(scroll.nestedScrollConnection)`.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TabTopBar(title: String, scroll: TopAppBarScrollBehavior, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    LargeFlexibleTopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.a11yHeading()) },
        subtitle = subtitle?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
        actions = actions,
        scrollBehavior = scroll,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberTabScroll(): TopAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
