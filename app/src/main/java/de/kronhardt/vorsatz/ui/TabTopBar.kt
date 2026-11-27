package de.kronhardt.vorsatz.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow

/**
 * The one header for every main tab (D-61): an M3 large top app bar. The big title sits low, which moves the content
 * towards the thumb (one-handed use), and collapses into a regular bar while scrolling. Pass [scroll] to the
 * Scaffold's `Modifier.nestedScroll(scroll.nestedScrollConnection)`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabTopBar(title: String, scroll: TopAppBarScrollBehavior, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    LargeTopAppBar(
        title = {
            Column {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        actions = actions,
        scrollBehavior = scroll,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberTabScroll(): TopAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
