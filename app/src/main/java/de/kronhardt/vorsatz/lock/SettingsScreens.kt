package de.kronhardt.vorsatz.lock

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kronhardt.vorsatz.BuildConfig
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.data.BlockRuleEntity
import de.kronhardt.vorsatz.ui.rememberTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Snackbars with Undo for the lock screens (D-30). */
@Composable
fun LockSnackbars(vm: LockViewModel, host: SnackbarHostState) {
    val c = LocalContext.current
    LaunchedEffect(vm) {
        vm.snacks.collect { s ->
            host.currentSnackbarData?.dismiss()
            val r = host.showSnackbar(s.text, actionLabel = s.undo?.let { c.getString(R.string.undo) }, withDismissAction = true,
                duration = if (s.undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) s.undo?.invoke()
        }
    }
}

/** Settings tab (prototype "settings"); M5 fills the Lock section. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: LockViewModel, onBlockedApps: () -> Unit, onSetup: (LockSetupStep) -> Unit) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    val stateRaw by vm.lockState.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { vm.refreshStatus(); onPauseOrDispose { } }
    val app = LocalContext.current.applicationContext as VorsatzApp
    val time = rememberTimeFormatter(app.lock.zone())
    val state = remember(stateRaw, status) { vm.effective() }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.settings_title)) }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item { Section(R.string.settings_lock) }
            item {
                ListItem(
                    leadingContent = { Icon(painterResource(if (state is LockState.Unlocked) R.drawable.ic_lock_open else R.drawable.ic_lock), null) },
                    headlineContent = { Text(stringResource(R.string.settings_lock_state)) },
                    supportingContent = {
                        Text(when (state) {
                            LockState.Unlocked -> stringResource(R.string.lock_state_unlocked)
                            is LockState.Locked -> stringResource(R.string.lock_state_locked)
                            is LockState.Postponed -> stringResource(R.string.lock_state_postponed, time(state.until))
                            is LockState.TempUnlocked -> stringResource(R.string.lock_state_emergency, time(state.until))
                        })
                    },
                )
            }
            if (!vm.setupDone) item {
                ListItem(
                    modifier = Modifier.clickable { onSetup(LockSetupStep.WHY) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_settings), null) },
                    headlineContent = { Text(stringResource(R.string.settings_setup_lock)) },
                    supportingContent = { Text(stringResource(R.string.settings_setup_lock_sub)) },
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable { onSetup(LockSetupStep.ACCESSIBILITY) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_accessibility), null) },
                    headlineContent = { Text(stringResource(R.string.settings_blocker)) },
                    supportingContent = { Text(stringResource(if (status.serviceOn) R.string.settings_blocker_on else R.string.settings_blocker_off)) },
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable(onClick = onBlockedApps),
                    leadingContent = { Icon(painterResource(R.drawable.ic_block), null) },
                    headlineContent = { Text(stringResource(R.string.blocked_apps_title)) },
                    supportingContent = { Text(pluralStringResource(R.plurals.blocked_count, rules.size, rules.size)) },
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable { onSetup(LockSetupStep.BATTERY) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_battery), null) },
                    headlineContent = { Text(stringResource(R.string.settings_battery)) },
                    supportingContent = { Text(stringResource(if (status.batteryUnrestricted) R.string.settings_battery_ok else R.string.settings_battery_todo)) },
                )
            }
            item {
                ListItem(
                    leadingContent = { Icon(painterResource(R.drawable.ic_lock_open), null) },
                    headlineContent = { Text(stringResource(R.string.settings_emergency)) },
                    supportingContent = { Text(stringResource(R.string.settings_emergency_sub)) },
                )
            }
            if (vm.setupDone) item {
                ListItem(
                    modifier = Modifier.clickable { onSetup(LockSetupStep.WHY) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_settings), null) },
                    headlineContent = { Text(stringResource(R.string.settings_setup_again)) },
                )
            }
            if (BuildConfig.DEBUG) {
                item { Section(R.string.settings_debug) }
                item {
                    ListItem(
                        modifier = Modifier.clickable { vm.testLock() },
                        leadingContent = { Icon(painterResource(R.drawable.ic_lock), null) },
                        headlineContent = { Text(stringResource(R.string.settings_test_lock)) },
                        supportingContent = { Text(stringResource(R.string.settings_test_lock_sub)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Section(res: Int) {
    Text(stringResource(res), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
}

@Composable
fun AppIcon(pkg: String, modifier: Modifier = Modifier) {
    val app = LocalContext.current.applicationContext as VorsatzApp
    val px = with(LocalDensity.current) { 40.dp.roundToPx() }
    val bmp by produceState<ImageBitmap?>(null, pkg) { value = withContext(Dispatchers.Default) { app.catalog.icon(pkg, px)?.asImageBitmap() } }
    val b = bmp
    if (b != null) Image(b, contentDescription = null, modifier = modifier.size(40.dp))
    else Box(modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(10.dp)))
}

fun sourceLabel(source: String): Int = when (source.removePrefix("AUTO_")) {
    "SOCIAL_VIDEO" -> R.string.cat_social_video
    "GAME" -> R.string.cat_games
    "BROWSER" -> R.string.cat_browsers
    else -> R.string.source_user
}

/** Blocked apps (FR-LCK-3, D-47, prototype "blocklist"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedAppsScreen(vm: LockViewModel, onBack: () -> Unit, onAdd: () -> Unit) {
    val rules by vm.rules.collectAsStateWithLifecycle()
    val stateRaw by vm.lockState.collectAsStateWithLifecycle()
    val locked = remember(stateRaw) { vm.isLockedNow() }
    val host = remember { SnackbarHostState() }
    LockSnackbars(vm, host)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.blocked_apps_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back)) } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(painterResource(R.drawable.ic_add), null) }, text = { Text(stringResource(R.string.add_apps)) })
        },
        snackbarHost = { SnackbarHost(host) },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
            if (locked) item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(stringResource(R.string.blocked_during_lock), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
                }
            }
            item {
                Text(
                    if (rules.isEmpty()) stringResource(R.string.blocked_empty) else pluralStringResource(R.plurals.blocked_intro, rules.size, rules.size),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(rules, key = { it.packageName }) { r -> BlockedRow(r, onRemove = { vm.remove(r) }, onKeep = { vm.keep(r.packageName) }) }
        }
    }
}

@Composable
private fun BlockedRow(r: BlockRuleEntity, onRemove: () -> Unit, onKeep: () -> Unit) {
    ListItem(
        leadingContent = { AppIcon(r.packageName) },
        headlineContent = { Text(r.label) },
        supportingContent = { Text(if (r.removeFrom != null) stringResource(R.string.unblocked_from_tomorrow) else stringResource(sourceLabel(r.source))) },
        trailingContent = {
            if (r.removeFrom != null) TextButton(onClick = onKeep) { Text(stringResource(R.string.keep_blocked)) }
            else IconButton(onClick = onRemove) { Icon(painterResource(R.drawable.ic_remove_circle), stringResource(R.string.remove_blocked_cd, r.label)) }
        },
    )
}

/** Picker of all installed launcher apps (FR-LCK-3 "Add apps", prototype "addapps"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAppsScreen(vm: LockViewModel, onClose: () -> Unit) {
    LaunchedEffect(Unit) { vm.loadApps() }
    val installed by vm.installed.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf(setOf<String>()) }
    val blocked = rules.mapTo(HashSet()) { it.packageName }
    val apps = installed.orEmpty().filter { it.packageName !in blocked && (query.isBlank() || it.label.contains(query.trim(), ignoreCase = true)) }
        .sortedWith(compareBy<InstalledApp> { it.alwaysAllowed }.thenBy { it.suggest == null }.thenBy { it.label.lowercase() })
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.add_apps)) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close)) } },
            )
        },
        bottomBar = {
            Column {
                HorizontalDivider()
                Button(
                    onClick = { vm.addApps(installed.orEmpty().filter { it.packageName in picked }); onClose() },
                    enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) { Text(if (picked.isEmpty()) stringResource(R.string.select_apps) else pluralStringResource(R.plurals.block_n_apps, picked.size, picked.size)) }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.search_apps)) }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
            if (installed == null) Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            LazyColumn(Modifier.fillMaxSize()) {
                items(apps, key = { it.packageName }) { a ->
                    val checked = a.packageName in picked
                    ListItem(
                        modifier = if (a.alwaysAllowed) Modifier else Modifier.toggleable(checked, role = Role.Checkbox) { on ->
                            picked = if (on) picked + a.packageName else picked - a.packageName
                        },
                        leadingContent = { AppIcon(a.packageName) },
                        headlineContent = { Text(a.label, color = if (a.alwaysAllowed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface) },
                        supportingContent = {
                            Text(when {
                                a.alwaysAllowed -> stringResource(R.string.always_allowed)
                                a.suggest != null -> stringResource(R.string.suggested_cat, stringResource(BlocklistRepository.categoryLabel(a.suggest)))
                                else -> stringResource(R.string.installed_app)
                            })
                        },
                        trailingContent = { if (!a.alwaysAllowed) Checkbox(checked = checked, onCheckedChange = null) },
                    )
                }
            }
        }
    }
}
