package de.kronhardt.vorsatz.onboarding

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.capture.NewTaskTileService
import de.kronhardt.vorsatz.ui.a11yHeading
import de.kronhardt.vorsatz.ui.a11yLive

/**
 * Quick capture (D-91, FR-TSK-4): the ways into the task tunnel from anywhere — the Quick Settings tile (added with one
 * tap on Android 13+), the app icon's shortcut and the share sheet. Shown once after the first-run setup and from
 * Settings. A thought caught during the day comes back as a suggestion in the morning (B3 capture).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureSetupScreen(onClose: () -> Unit) {
    val c = LocalContext.current
    var tileAdded by remember { mutableStateOf(NewTaskTileService.isAdded(c)) }
    LifecycleResumeEffect(Unit) { tileAdded = NewTaskTileService.isAdded(c); onPauseOrDispose { } }
    BackHandler(onBack = onClose)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.capture_setup_title)) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close)) } },
            )
        },
        bottomBar = {
            Column {
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(16.dp)) {
                    Spacer(Modifier.weight(1f))
                    Button(onClick = onClose) { Text(stringResource(R.string.done)) }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.capture_setup_q), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.a11yHeading())
            Text(stringResource(R.string.capture_setup_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Way(R.drawable.ic_tile_new_task, R.string.capture_tile_title, R.string.capture_tile_body) {
                if (tileAdded) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.a11yLive()) {
                        Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.capture_tile_added), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                    }
                } else if (Build.VERSION.SDK_INT >= 33) {
                    FilledTonalButton(onClick = { requestTile(c) { tileAdded = it } }) { Text(stringResource(R.string.capture_tile_add)) }
                } else {
                    Text(stringResource(R.string.capture_tile_manual), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Way(R.drawable.ic_add_task, R.string.capture_shortcut_title, R.string.capture_shortcut_body)
            Way(R.drawable.ic_share, R.string.capture_share_title, R.string.capture_share_body)
        }
    }
}

/** One way in: icon, title, how it works, and an optional action below. */
@Composable
private fun Way(icon: Int, title: Int, body: Int, action: (@Composable () -> Unit)? = null) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.a11yHeading())
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                action?.invoke()
            }
        }
    }
}

/** Android 13+: the system's own "Add tile?" dialog. A refusal or an error just leaves the button there. */
private fun requestTile(c: Context, onResult: (Boolean) -> Unit) {
    if (Build.VERSION.SDK_INT < 33) return
    val sbm = c.getSystemService(StatusBarManager::class.java) ?: return
    runCatching {
        sbm.requestAddTileService(
            ComponentName(c, NewTaskTileService::class.java),
            c.getString(R.string.tile_label),
            Icon.createWithResource(c, R.drawable.ic_tile_new_task),
            c.mainExecutor,
        ) { result ->
            val added = result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            if (added) NewTaskTileService.setAdded(c, true)
            onResult(added)
        }
    }
}
