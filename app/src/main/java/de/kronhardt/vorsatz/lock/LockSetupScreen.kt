package de.kronhardt.vorsatz.lock

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kronhardt.vorsatz.R

/** Steps of the lock setup tunnel (FR-SET-1 subset for M5; prototype onboarding "block" … "exit"). */
enum class LockSetupStep { WHY, BLOCK, ALLOW, ACCESSIBILITY, NOTIFICATIONS, BATTERY, EXIT }

private fun steps(): List<LockSetupStep> = LockSetupStep.entries.filter { it != LockSetupStep.NOTIFICATIONS || Build.VERSION.SDK_INT >= 33 }

/**
 * Lock setup as a tunnel (D-27): one decision or one system permission per screen, each detour to system settings
 * comes back to the same step and shows whether it worked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockSetupScreen(vm: LockViewModel, start: LockSetupStep, onClose: () -> Unit) {
    val c = LocalContext.current
    val list = steps()
    var step by rememberSaveable { mutableStateOf(start) }
    val status by vm.status.collectAsStateWithLifecycle()
    val installed by vm.installed.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(Unit) { vm.loadApps() }
    LifecycleResumeEffect(Unit) { vm.refreshStatus(); onPauseOrDispose { } }
    // suggestions are pre-ticked; the user unticks what they need in the morning (prototype "block" step)
    LaunchedEffect(installed) { if (selected == null && installed != null) selected = installed!!.filter { it.suggest != null && !it.alwaysAllowed }.mapTo(HashSet()) { it.packageName } }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshStatus() }

    val i = list.indexOf(step).coerceAtLeast(0)
    fun back() { if (i == 0) onClose() else step = list[i - 1] }
    fun next() {
        if (step == LockSetupStep.BLOCK) vm.finishSetup(installed.orEmpty().filter { it.packageName in selected.orEmpty() })
        if (i == list.lastIndex) { vm.finishSetup(emptyList()); onClose() } else step = list[i + 1]
    }
    BackHandler { back() }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.setup_lock_title)) },
                    navigationIcon = { IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close)) } },
                    actions = {
                        Text(stringResource(R.string.tunnel_progress, i + 1, list.size), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 16.dp))
                    },
                )
                LinearProgressIndicator(progress = { (i + 1f) / list.size }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (i > 0) TextButton(onClick = ::back) { Text(stringResource(R.string.back)) }
                    Spacer(Modifier.weight(1f))
                    val pending = (step == LockSetupStep.ACCESSIBILITY && !status.serviceOn) ||
                        (step == LockSetupStep.BATTERY && !status.batteryUnrestricted) ||
                        (step == LockSetupStep.NOTIFICATIONS && !status.notificationsAllowed)
                    Button(onClick = ::next) {
                        Text(stringResource(when {
                            i == list.lastIndex -> R.string.setup_finish
                            pending -> R.string.setup_later
                            else -> R.string.next
                        }))
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (step) {
                LockSetupStep.WHY -> {
                    Headline(R.string.setup_why_q)
                    Body(R.string.setup_why_body)
                    Body(R.string.setup_why_body2)
                }
                LockSetupStep.BLOCK -> {
                    Headline(R.string.setup_block_q)
                    Body(R.string.setup_block_sub)
                    val apps = installed
                    if (apps == null) CircularProgressIndicator()
                    else {
                        val suggested = apps.filter { it.suggest != null && !it.alwaysAllowed }
                        if (suggested.isEmpty()) Body(R.string.setup_block_none)
                        SuggestCategory.entries.forEach { cat ->
                            val group = suggested.filter { it.suggest == cat }
                            if (group.isNotEmpty()) {
                                Text(stringResource(BlocklistRepository.categoryLabel(cat)), style = MaterialTheme.typography.titleSmall)
                                group.forEach { a ->
                                    val on = a.packageName in selected.orEmpty()
                                    ListItem(
                                        modifier = Modifier.toggleable(on, role = Role.Checkbox) { v ->
                                            selected = if (v) selected.orEmpty() + a.packageName else selected.orEmpty() - a.packageName
                                        },
                                        leadingContent = { AppIcon(a.packageName) },
                                        headlineContent = { Text(a.label) },
                                        trailingContent = { Checkbox(on, onCheckedChange = null) },
                                    )
                                }
                            }
                        }
                        Text(stringResource(R.string.setup_block_more), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                LockSetupStep.ALLOW -> {
                    Headline(R.string.setup_allow_q)
                    Card(colors = CardDefaults.outlinedCardColors()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.setup_allow_1), style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(R.string.setup_allow_2), style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(R.string.setup_allow_3), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                LockSetupStep.ACCESSIBILITY -> {
                    Headline(R.string.setup_acc_q)
                    Body(R.string.setup_acc_sub)
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.setup_acc_1), style = MaterialTheme.typography.bodyMedium)
                            Text(stringResource(R.string.setup_acc_2), style = MaterialTheme.typography.bodyMedium)
                            Text(stringResource(R.string.setup_acc_3), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    StatusOr(status.serviceOn, R.string.setup_acc_done) {
                        Button(onClick = { c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text(stringResource(R.string.setup_acc_open)) }
                        FilledTonalButton(onClick = { openAppInfo(c) }) { Text(stringResource(R.string.setup_open_app_info)) }
                    }
                }
                LockSetupStep.NOTIFICATIONS -> {
                    Headline(R.string.setup_notif_q)
                    Body(R.string.setup_notif_sub)
                    StatusOr(status.notificationsAllowed, R.string.setup_allowed) {
                        Button(onClick = { if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text(stringResource(R.string.setup_notif_allow)) }
                    }
                }
                LockSetupStep.BATTERY -> {
                    Headline(R.string.setup_battery_q)
                    Body(R.string.setup_battery_sub)
                    StatusOr(status.batteryUnrestricted, R.string.setup_battery_done) {
                        Button(onClick = { requestUnrestricted(c) }) { Text(stringResource(R.string.setup_battery_allow)) }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.setup_autostart), style = MaterialTheme.typography.bodyMedium)
                            FilledTonalButton(onClick = { openAppInfo(c) }) { Text(stringResource(R.string.setup_open_app_info)) }
                        }
                    }
                }
                LockSetupStep.EXIT -> {
                    Headline(R.string.setup_exit_q)
                    Body(R.string.setup_exit_body)
                    Body(R.string.setup_exit_body2)
                }
            }
        }
    }
}

@Composable private fun Headline(res: Int) = Text(stringResource(res), style = MaterialTheme.typography.headlineMedium)
@Composable private fun Body(res: Int) = Text(stringResource(res), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun StatusOr(done: Boolean, doneText: Int, actions: @Composable () -> Unit) {
    if (done) Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_check), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(doneText), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
}

private fun openAppInfo(c: android.content.Context) =
    c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null)))

/** Personal sideloaded app (D-25): asking directly for the battery exemption is fine here (§8.3 NebulaOS row). */
@SuppressLint("BatteryLife")
private fun requestUnrestricted(c: android.content.Context) {
    runCatching { c.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", c.packageName, null))) }
        .onFailure { openAppInfo(c) }
}
