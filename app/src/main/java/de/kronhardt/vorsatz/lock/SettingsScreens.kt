package de.kronhardt.vorsatz.lock

import de.kronhardt.vorsatz.ui.TabTopBar
import de.kronhardt.vorsatz.ui.rememberTabScroll
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectable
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
fun SettingsScreen(vm: LockViewModel, onBlockedApps: () -> Unit, onSetup: (LockSetupStep) -> Unit, onReset: () -> Unit, onShowCalendars: () -> Unit) {
    var about by remember { mutableStateOf(false) }
    val rules by vm.rules.collectAsStateWithLifecycle()
    val stateRaw by vm.lockState.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { vm.refreshStatus(); vm.loadWriteTargets(); onPauseOrDispose { } }
    val trig by vm.trigger.collectAsStateWithLifecycle()
    val latest by vm.latestPostpone.collectAsStateWithLifecycle()
    val targets by vm.writeTargets.collectAsStateWithLifecycle()
    var chooseCalendar by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val host = remember { SnackbarHostState() }
    LockSnackbars(vm, host)
    val ctx = LocalContext.current
    val app = LocalContext.current.applicationContext as VorsatzApp
    val time = rememberTimeFormatter(app.lock.zone())
    fun hm(t: java.time.LocalTime) = time(java.time.LocalDate.now().atTime(t).atZone(app.lock.zone()).toInstant())
    // re-read the selected write calendar whenever the candidate list changes
    @Suppress("UNUSED_EXPRESSION") targets
    val state = remember(stateRaw, status) { vm.effective() }
    val scroll = rememberTabScroll()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { TabTopBar(stringResource(R.string.settings_title), scroll) },
        snackbarHost = { SnackbarHost(host) },
    ) { padding ->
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
            if (vm.setupDone) item {
                val next = vm.nextLock()
                ListItem(
                    leadingContent = { Icon(painterResource(R.drawable.ic_event), null) },
                    headlineContent = { Text(stringResource(R.string.settings_next_lock)) },
                    supportingContent = {
                        Text(next?.let {
                            stringResource(if (it.reason == LockReason.ALARM) R.string.next_lock_short_alarm else R.string.next_lock_short_fallback,
                                de.kronhardt.vorsatz.tasks.TaskFormat.relative(ctx, it.day, java.time.LocalDate.now()), time(it.at))
                        } ?: stringResource(R.string.next_lock_none))
                    },
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable { onSetup(LockSetupStep.CLOCK) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_alarm), null) },
                    headlineContent = { Text(stringResource(R.string.settings_alarm_source)) },
                    supportingContent = {
                        Text(when {
                            !vm.clockChosen -> stringResource(R.string.settings_not_set)
                            trig.clockPackage == null -> stringResource(R.string.setup_clock_any)
                            else -> app.catalog.label(trig.clockPackage!!)
                        } + " · " + stringResource(R.string.settings_morning_window))
                    },
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable { onSetup(LockSetupStep.FB_MODE) },
                    leadingContent = { Icon(painterResource(R.drawable.ic_lock_clock_alt), null) },
                    headlineContent = { Text(stringResource(R.string.settings_fallback)) },
                    supportingContent = {
                        val f = when (trig.fallbackMode) {
                            de.kronhardt.vorsatz.trigger.FallbackMode.SAME -> stringResource(R.string.fb_summary_same, hm(trig.fallback[0]))
                            de.kronhardt.vorsatz.trigger.FallbackMode.WEEKDAY_WEEKEND -> stringResource(R.string.fb_summary_weekend, hm(trig.fallback[0]), hm(trig.fallback[5]))
                            de.kronhardt.vorsatz.trigger.FallbackMode.EACH -> stringResource(R.string.fb_summary_each)
                        }
                        Text(stringResource(R.string.fb_summary, f, hm(latest)))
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
            item { Section(R.string.settings_planning) }
            item {
                ListItem(
                    modifier = Modifier.clickable { vm.loadWriteTargets(); chooseCalendar = true },
                    leadingContent = { Icon(painterResource(R.drawable.ic_calendars), null) },
                    headlineContent = { Text(stringResource(R.string.settings_write_to)) },
                    supportingContent = {
                        Text((vm.writeTarget()?.let { de.kronhardt.vorsatz.calendar.WriteTarget.label(it) } ?: stringResource(R.string.settings_not_set)) +
                            " · " + stringResource(R.string.settings_write_reminder, de.kronhardt.vorsatz.planning.SessionViewModel.REMINDER_MIN))
                    },
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable(onClick = onShowCalendars),
                    leadingContent = { Icon(painterResource(R.drawable.ic_event), null) },
                    headlineContent = { Text(stringResource(R.string.settings_calendars)) },
                    supportingContent = { Text(stringResource(R.string.settings_calendars_sub)) },
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable { vm.resetEvening() },
                    leadingContent = { Icon(painterResource(R.drawable.ic_notifications), null) },
                    headlineContent = { Text(stringResource(R.string.settings_evening)) },
                    supportingContent = {
                        Text(stringResource(if (vm.eveningLearned()) R.string.settings_evening_learned else R.string.settings_evening_default, hm(vm.eveningTime())))
                    },
                )
            }
            item { Section(R.string.settings_app) }
            item {
                ListItem(
                    modifier = Modifier.clickable { about = true },
                    leadingContent = { de.kronhardt.vorsatz.ui.BrandMark(28) },
                    headlineContent = { Text(stringResource(R.string.settings_about)) },
                    supportingContent = { Text(stringResource(R.string.tagline)) },
                )
            }
            item {
                ListItem(
                    modifier = Modifier.clickable { confirmReset = true },
                    leadingContent = { Icon(painterResource(R.drawable.ic_delete), null) },
                    headlineContent = { Text(stringResource(R.string.settings_reset)) },
                    supportingContent = { Text(stringResource(if (vm.canReset()) R.string.settings_reset_sub else R.string.settings_reset_locked)) },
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
    SettingsDialogs(vm, chooseCalendar, { chooseCalendar = false }, confirmReset, { confirmReset = false }, onReset)
    if (about) AlertDialog(
        onDismissRequest = { about = false },
        icon = { de.kronhardt.vorsatz.ui.AnimatedBrandMark(72) },
        title = { Text(stringResource(R.string.tagline)) },
        text = { Text(stringResource(R.string.about_body, de.kronhardt.vorsatz.BuildConfig.VERSION_NAME)) },
        confirmButton = { TextButton(onClick = { about = false }) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun SettingsDialogs(vm: LockViewModel, chooseCalendar: Boolean, onChooseDone: () -> Unit, confirmReset: Boolean, onResetDone: () -> Unit, onReset: () -> Unit) {
    val targets by vm.writeTargets.collectAsStateWithLifecycle()
    if (chooseCalendar) AlertDialog(
        onDismissRequest = onChooseDone,
        title = { Text(stringResource(R.string.choose_calendar_title)) },
        text = {
            Column {
                if (targets.isEmpty()) Text(stringResource(R.string.no_target_body))
                val current = vm.writeTarget()?.id
                targets.forEach { cal ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(current == cal.id, role = Role.RadioButton) { vm.setWriteTarget(cal.id); onChooseDone() },
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = current == cal.id, onClick = null)
                        Text(de.kronhardt.vorsatz.calendar.WriteTarget.label(cal), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onChooseDone) { Text(stringResource(R.string.close)) } },
    )
    if (confirmReset) AlertDialog(
        onDismissRequest = onResetDone,
        title = { Text(stringResource(R.string.reset_title)) },
        text = { Text(stringResource(if (vm.canReset()) R.string.reset_body else R.string.settings_reset_locked)) },
        confirmButton = {
            if (vm.canReset()) TextButton(onClick = { onResetDone(); vm.resetAll(onReset) }) { Text(stringResource(R.string.reset_confirm)) }
            else TextButton(onClick = onResetDone) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { if (vm.canReset()) TextButton(onClick = onResetDone) { Text(stringResource(R.string.cancel)) } },
    )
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

