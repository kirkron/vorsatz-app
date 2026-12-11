package de.kronhardt.vorsatz.lock

import de.kronhardt.vorsatz.ui.a11yHeading
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.kronhardt.vorsatz.BuildConfig
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.calendar.WriteTarget
import de.kronhardt.vorsatz.planning.SessionViewModel
import de.kronhardt.vorsatz.tasks.TaskFormat
import de.kronhardt.vorsatz.trigger.FallbackMode
import de.kronhardt.vorsatz.ui.AnimatedBrandMark
import de.kronhardt.vorsatz.ui.BrandMark
import de.kronhardt.vorsatz.ui.TabTopBar
import de.kronhardt.vorsatz.ui.rememberTabScroll
import de.kronhardt.vorsatz.ui.rememberTimeFormatter
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/** The pages of the Settings tab (D-69): a hierarchy instead of one long list. */
enum class SettingsPage { HOME, LOCK, PLANNING, INSIGHTS, DONE, APP, ABOUT, IMPRESSUM, PRIVACY, LICENSES, DEVELOPER }

private fun parentOf(p: SettingsPage) = when (p) {
    SettingsPage.ABOUT, SettingsPage.IMPRESSUM, SettingsPage.PRIVACY, SettingsPage.LICENSES -> SettingsPage.APP
    SettingsPage.INSIGHTS, SettingsPage.DONE -> SettingsPage.PLANNING
    else -> SettingsPage.HOME
}

/**
 * Settings (D-69, user feedback): a home with categories; each category page starts with a small brand info card for
 * everything that is information (status, schedule), followed by the things you can change (rows with a chevron).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    vm: LockViewModel, onBlockedApps: () -> Unit, onSetup: (LockSetupStep) -> Unit, onReset: () -> Unit, onShowCalendars: () -> Unit,
    onQuickCapture: () -> Unit,
    page: SettingsPage, setPage: (SettingsPage) -> Unit,
) {
    // the page lives outside: Blocked apps, Calendars and the setup replace this screen and must come back to it
    fun go(p: SettingsPage) = setPage(p)
    BackHandler(enabled = page != SettingsPage.HOME) { go(parentOf(page)) }
    LifecycleResumeEffect(Unit) { vm.refreshStatus(); vm.loadWriteTargets(); onPauseOrDispose { } }
    val host = remember { SnackbarHostState() }
    LockSnackbars(vm, host)
    var chooseCalendar by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    val titleRes = when (page) {
        SettingsPage.HOME -> R.string.settings_title
        SettingsPage.LOCK -> R.string.settings_lock
        SettingsPage.PLANNING -> R.string.settings_planning
        SettingsPage.INSIGHTS -> R.string.insights_title
        SettingsPage.DONE -> R.string.settings_done_tasks
        SettingsPage.APP -> R.string.settings_app
        SettingsPage.ABOUT -> R.string.settings_about
        SettingsPage.IMPRESSUM -> R.string.legal_impressum
        SettingsPage.PRIVACY -> R.string.legal_privacy
        SettingsPage.LICENSES -> R.string.legal_licenses
        SettingsPage.DEVELOPER -> R.string.settings_developer
    }
    val scroll = rememberTabScroll()
    Scaffold(
        modifier = if (page == SettingsPage.HOME) Modifier.nestedScroll(scroll.nestedScrollConnection) else Modifier,
        topBar = {
            if (page == SettingsPage.HOME) TabTopBar(stringResource(titleRes), scroll)
            else TopAppBar(
                title = { Text(stringResource(titleRes)) },
                navigationIcon = { IconButton(onClick = { go(parentOf(page)) }) { Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back)) } },
            )
        },
        snackbarHost = { SnackbarHost(host) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (page) {
                SettingsPage.HOME -> HomePage(vm, onQuickCapture) { go(it) }
                SettingsPage.LOCK -> LockPage(vm, onBlockedApps, onSetup)
                SettingsPage.PLANNING -> PlanningPage(vm, onShowCalendars, onChooseCalendar = { vm.loadWriteTargets(); chooseCalendar = true }, open = { go(it) })
                SettingsPage.INSIGHTS -> de.kronhardt.vorsatz.insights.InsightsPage(onResetEvening = { vm.resetEvening() }, onResetCalibration = { vm.resetCalibration() })
                SettingsPage.DONE -> DoneTasksPage(vm)
                SettingsPage.APP -> AppPage(vm, host, open = { go(it) }, onReset = { confirmReset = true })
                SettingsPage.ABOUT -> AboutPage()
                SettingsPage.IMPRESSUM -> LegalText(R.string.legal_impressum_body)
                SettingsPage.PRIVACY -> LegalText(R.string.legal_privacy_body)
                SettingsPage.LICENSES -> LicensesPage()
                SettingsPage.DEVELOPER -> DeveloperPage(vm) { go(SettingsPage.APP) }
            }
        }
    }
    SettingsDialogs(vm, chooseCalendar, { chooseCalendar = false }, confirmReset, { confirmReset = false }, onReset)
}

// ---------------------------------------------------------------- building blocks

/** A small brand surface for information (D-69; like the Today hero, D-64, but smaller). */
@Composable
private fun InfoCard(lines: List<String>, mark: @Composable (() -> Unit)? = null) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF6A40A5), Color(0xFF4F3F68)))),
    ) {
        Image(
            painterResource(R.drawable.ic_launcher_monochrome), contentDescription = null,
            colorFilter = ColorFilter.tint(Color.White.copy(alpha = 0.10f)),
            modifier = Modifier.align(Alignment.BottomEnd).requiredSize(140.dp).offset(x = 34.dp, y = 40.dp),
        )
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            mark?.invoke()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                lines.forEachIndexed { i, l ->
                    Text(l, color = Color.White, style = if (i == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** What a row's end says about a tap (D-119): a page opens (›), something opens outside the app (↗), or it just happens. */
private enum class Trailing { PAGE, EXTERNAL, ACTION }

/** A setting you can change (D-69). The end of the row says what a tap does (D-119). */
@Composable
private fun SettingRow(icon: Int?, title: String, value: String?, onClick: () -> Unit, iconContent: (@Composable () -> Unit)? = null,
                       trailing: Trailing = Trailing.PAGE) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = iconContent ?: icon?.let { { Icon(painterResource(it), null) } },
        headlineContent = { Text(title) },
        supportingContent = value?.let { { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
        trailingContent = when (trailing) {
            Trailing.PAGE -> { { Icon(painterResource(R.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
            Trailing.EXTERNAL -> { { Icon(painterResource(R.drawable.ic_open_in_new), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
            Trailing.ACTION -> null
        },
    )
}

/** An on/off setting: a switch at the end, the whole row toggles it (D-119). */
@Composable
private fun SwitchRow(icon: Int, title: String, value: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        modifier = Modifier.toggleable(value = checked, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange),
        leadingContent = { Icon(painterResource(icon), null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(value, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        trailingContent = { androidx.compose.material3.Switch(checked = checked, onCheckedChange = null) },
    )
}

@Composable
private fun Page(content: LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), content = content)
}

private fun devModeOn(vm: LockViewModel) = BuildConfig.DEBUG && vm.devMode

// ---------------------------------------------------------------- pages

@Composable
private fun HomePage(vm: LockViewModel, onQuickCapture: () -> Unit, open: (SettingsPage) -> Unit) {
    val stateRaw by vm.lockState.collectAsStateWithLifecycle()
    val app = LocalContext.current.applicationContext as VorsatzApp
    val time = rememberTimeFormatter(app.lock.zone())
    val state = remember(stateRaw) { vm.effective() }
    Page {
        item {
            SettingRow(if (state is LockState.Unlocked) R.drawable.ic_lock_open else R.drawable.ic_lock, stringResource(R.string.settings_lock),
                lockStateText(state, time), onClick = { open(SettingsPage.LOCK) })
        }
        item { SettingRow(R.drawable.ic_event, stringResource(R.string.settings_planning), stringResource(R.string.settings_planning_sub), onClick = { open(SettingsPage.PLANNING) }) }
        item { SettingRow(R.drawable.ic_add_task, stringResource(R.string.settings_capture), stringResource(R.string.settings_capture_sub), onClick = onQuickCapture) }   // D-91
        item {
            SettingRow(null, stringResource(R.string.settings_app), stringResource(R.string.settings_app_sub), onClick = { open(SettingsPage.APP) },
                iconContent = { BrandMark(28, decorative = true) })
        }
        if (devModeOn(vm)) item { SettingRow(R.drawable.ic_settings, stringResource(R.string.settings_developer), null, onClick = { open(SettingsPage.DEVELOPER) }) }
    }
}

@Composable
private fun lockStateText(state: LockState, time: (java.time.Instant) -> String): String = when (state) {
    LockState.Unlocked -> stringResource(R.string.lock_state_unlocked)
    is LockState.Locked -> stringResource(R.string.lock_state_locked)
    is LockState.Postponed -> stringResource(R.string.lock_state_postponed, time(state.until))
    is LockState.TempUnlocked -> stringResource(R.string.lock_state_emergency, time(state.until))
}

@Composable
private fun LockPage(vm: LockViewModel, onBlockedApps: () -> Unit, onSetup: (LockSetupStep) -> Unit) {
    val c = LocalContext.current
    val app = c.applicationContext as VorsatzApp
    val time = rememberTimeFormatter(app.lock.zone())
    fun hm(t: LocalTime) = time(LocalDate.now().atTime(t).atZone(app.lock.zone()).toInstant())
    val stateRaw by vm.lockState.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val rules by vm.rules.collectAsStateWithLifecycle()
    val trig by vm.trigger.collectAsStateWithLifecycle()
    val latest by vm.latestPostpone.collectAsStateWithLifecycle()
    val state = remember(stateRaw, status) { vm.effective() }
    val next = vm.nextLock()
    Page {
        item {
            InfoCard(listOfNotNull(
                lockStateText(state, time),
                if (vm.setupDone) next?.let {
                    stringResource(if (it.reason == LockReason.ALARM) R.string.next_lock_alarm else R.string.next_lock_fallback,
                        TaskFormat.relative(c, it.day, LocalDate.now()), time(it.at))
                } else stringResource(R.string.settings_lock_not_set_up),
                stringResource(if (status.serviceOn) R.string.info_blocker_on else R.string.info_blocker_off),
                stringResource(if (status.batteryUnrestricted) R.string.settings_battery_ok else R.string.info_battery_optimised),
                stringResource(R.string.settings_emergency_sub),
            ))
        }
        if (!vm.setupDone) item { SettingRow(R.drawable.ic_settings, stringResource(R.string.settings_setup_lock), stringResource(R.string.settings_setup_lock_sub), onClick = { onSetup(LockSetupStep.WHY) }) }
        item { SettingRow(R.drawable.ic_block, stringResource(R.string.blocked_apps_title), pluralStringResource(R.plurals.blocked_count, rules.size, rules.size), onClick = onBlockedApps) }
        item {
            SettingRow(R.drawable.ic_alarm, stringResource(R.string.settings_alarm_source),
                when {
                    !vm.clockChosen -> stringResource(R.string.settings_not_set)
                    trig.clockPackage == null -> stringResource(R.string.setup_clock_any)
                    else -> app.catalog.label(trig.clockPackage!!)
                } + " · " + stringResource(R.string.settings_morning_window), onClick = { onSetup(LockSetupStep.CLOCK) })
        }
        item {
            val f = when (trig.fallbackMode) {
                FallbackMode.SAME -> stringResource(R.string.fb_summary_same, hm(trig.fallback[0]))
                FallbackMode.WEEKDAY_WEEKEND -> stringResource(R.string.fb_summary_weekend, hm(trig.fallback[0]), hm(trig.fallback[5]))
                FallbackMode.EACH -> stringResource(R.string.fb_summary_each)
            }
            SettingRow(R.drawable.ic_lock_clock_alt, stringResource(R.string.settings_fallback), stringResource(R.string.fb_summary, f, hm(latest)), onClick = { onSetup(LockSetupStep.FB_MODE) })
        }
        item { SettingRow(R.drawable.ic_accessibility, stringResource(R.string.settings_blocker), stringResource(R.string.settings_blocker_change), onClick = { onSetup(blockerSetupStart()) }) }
        item { SettingRow(R.drawable.ic_battery, stringResource(R.string.settings_battery), stringResource(R.string.settings_battery_change), onClick = { onSetup(LockSetupStep.BATTERY) }) }
        if (vm.setupDone) item { SettingRow(R.drawable.ic_settings, stringResource(R.string.settings_setup_again), null, onClick = { onSetup(LockSetupStep.WHY) }) }
    }
}

@Composable
private fun PlanningPage(vm: LockViewModel, onShowCalendars: () -> Unit, onChooseCalendar: () -> Unit, open: (SettingsPage) -> Unit) {
    val c = LocalContext.current
    val app = c.applicationContext as VorsatzApp
    val time = rememberTimeFormatter(app.lock.zone())
    fun hm(t: LocalTime) = time(LocalDate.now().atTime(t).atZone(app.lock.zone()).toInstant())
    val targets by vm.writeTargets.collectAsStateWithLifecycle()
    @Suppress("UNUSED_EXPRESSION") targets
    val target = vm.writeTarget()?.let { WriteTarget.label(it) } ?: stringResource(R.string.settings_not_set)
    val calib = vm.calibrationApplied()
    var keep by remember { mutableStateOf(vm.keepFor) }
    var chooseKeep by remember { mutableStateOf(false) }
    Page {
        item {
            InfoCard(listOf(
                stringResource(R.string.info_blocks_go_to, target),
                stringResource(R.string.settings_write_reminder, SessionViewModel.REMINDER_MIN).replaceFirstChar { it.uppercase() },
                stringResource(if (vm.eveningLearned()) R.string.info_evening_learned else R.string.info_evening_default, hm(vm.eveningTime())),
                if (calib == 1.0) stringResource(R.string.info_calibration_none)
                else stringResource(R.string.info_calibration, de.kronhardt.vorsatz.monitor.CheckInRules.example(calib).second),
            ))
        }
        item { SettingRow(R.drawable.ic_calendars, stringResource(R.string.settings_write_to), target, onClick = onChooseCalendar) }
        item { SettingRow(R.drawable.ic_event, stringResource(R.string.settings_calendars), stringResource(R.string.settings_calendars_sub), onClick = onShowCalendars) }
        item {
            var pace by remember { mutableStateOf(vm.paceLearning) }
            SwitchRow(R.drawable.ic_looks_one, stringResource(R.string.settings_pace),
                stringResource(if (pace) R.string.settings_pace_on else R.string.settings_pace_off), pace) { pace = it; vm.paceLearning = it }
        }
        item { SettingRow(R.drawable.ic_check_circle, stringResource(R.string.settings_done_tasks), stringResource(R.string.settings_done_tasks_sub), onClick = { open(SettingsPage.DONE) }) }
        item { SettingRow(R.drawable.ic_history, stringResource(R.string.settings_keep), stringResource(keepLabel(keep)), onClick = { chooseKeep = true }) }
        // D-115, last on the page (D-119)
        item { SettingRow(R.drawable.ic_bar_chart, stringResource(R.string.insights_title), stringResource(R.string.insights_sub), onClick = { open(SettingsPage.INSIGHTS) }) }
    }
    if (chooseKeep) KeepForDialog(keep, onDismiss = { chooseKeep = false }) { keep = it; vm.keepFor = it; chooseKeep = false }
}

private fun keepLabel(k: de.kronhardt.vorsatz.tasks.KeepFor) = when (k) {
    de.kronhardt.vorsatz.tasks.KeepFor.FOREVER -> R.string.keep_forever
    de.kronhardt.vorsatz.tasks.KeepFor.DAYS_30 -> R.string.keep_30
    de.kronhardt.vorsatz.tasks.KeepFor.MONTHS_3 -> R.string.keep_3m
    de.kronhardt.vorsatz.tasks.KeepFor.YEAR_1 -> R.string.keep_1y
}

/** D-118: how long completed tasks and planning history are kept. */
@Composable
private fun KeepForDialog(current: de.kronhardt.vorsatz.tasks.KeepFor, onDismiss: () -> Unit, onSave: (de.kronhardt.vorsatz.tasks.KeepFor) -> Unit) {
    var pick by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_keep)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                de.kronhardt.vorsatz.tasks.KeepFor.entries.forEach { k ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = pick == k, role = androidx.compose.ui.semantics.Role.RadioButton) { pick = k }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = pick == k, onClick = null)
                        Text(stringResource(keepLabel(k)), modifier = Modifier.padding(start = 12.dp))
                    }
                }
                Text(stringResource(R.string.keep_explain), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
                if (pick != de.kronhardt.vorsatz.tasks.KeepFor.FOREVER) Text(stringResource(R.string.keep_now), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onSave(pick) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** D-117: completed one-off tasks; bring one back or delete it (each with Undo, D-30). */
@Composable
private fun DoneTasksPage(vm: LockViewModel) {
    val c = LocalContext.current
    val done by vm.doneTasks.collectAsStateWithLifecycle(initialValue = null)
    val zone = java.time.ZoneId.systemDefault()
    val today = LocalDate.now()
    Page {
        item { InfoCard(listOf(stringResource(R.string.settings_done_tasks), stringResource(R.string.done_info))) }
        val list = done ?: return@Page
        if (list.isEmpty()) item { Text(stringResource(R.string.done_empty), modifier = Modifier.padding(16.dp)) }
        list.forEach { t ->
            item(key = t.id) {
                ListItem(
                    headlineContent = { Text(t.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    supportingContent = t.lastCompletedAt?.let { at -> { Text(stringResource(R.string.done_on, TaskFormat.relative(c, at.atZone(zone).toLocalDate(), today))) } },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { vm.restoreTask(t) }) { Icon(painterResource(R.drawable.ic_undo), stringResource(R.string.done_restore)) }
                            IconButton(onClick = { vm.deleteTask(t) }) { Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete)) }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AppPage(vm: LockViewModel, host: SnackbarHostState, open: (SettingsPage) -> Unit, onReset: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var taps by remember { mutableIntStateOf(0) }
    Page {
        item {
            // the version line is the hidden door to the developer options (5 taps, like Android's build number)
            // only debug builds have the door; in release the card isn't announced as a button that does nothing (D-90)
            Box(if (!BuildConfig.DEBUG) Modifier else Modifier.clickable {
                taps++
                if (taps >= 5 && !vm.devMode) {
                    vm.devMode = true
                    scope.launch { host.showSnackbar(c.getString(R.string.dev_on)) }
                }
            }) {
                InfoCard(
                    listOf(stringResource(R.string.tagline), stringResource(R.string.info_version, BuildConfig.VERSION_NAME), stringResource(R.string.info_local)),
                    mark = { AnimatedBrandMark(56, decorative = true) },
                )
            }
        }
        item { SettingRow(R.drawable.ic_info, stringResource(R.string.settings_about), stringResource(R.string.settings_about_sub), onClick = { open(SettingsPage.ABOUT) }) }
        item {
            // D-97: no internet permission, so the website does the comparing: it gets this version and says if it's current
            val ctx = LocalContext.current
            SettingRow(R.drawable.ic_new_releases, stringResource(R.string.settings_updates), stringResource(R.string.settings_updates_sub), onClick = {
                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(updateCheckUrl(ctx)))) }
            }, trailing = Trailing.EXTERNAL)
        }
        item {
            // D-97: Obtainium installs updates straight from GitHub releases; without it, its website explains it.
            // Its add link only fills in the address, and the button to confirm is a small + in the field, easy to miss:
            // say so first (D-101)
            val ctx = LocalContext.current
            var hint by remember { mutableStateOf(false) }
            SettingRow(R.drawable.ic_repeat, stringResource(R.string.settings_obtainium), stringResource(R.string.settings_obtainium_sub), onClick = { hint = true }, trailing = Trailing.EXTERNAL)
            if (hint) AlertDialog(
                onDismissRequest = { hint = false },
                title = { Text(stringResource(R.string.obtainium_hint_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.obtainium_hint_text))
                        Image(
                            painterResource(R.drawable.obtainium_add), stringResource(R.string.obtainium_hint_image),
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        hint = false
                        val add = Intent(Intent.ACTION_VIEW, Uri.parse("obtainium://add/https://github.com/kirkron/vorsatz-app"))
                        runCatching { ctx.startActivity(add) }.onFailure {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://obtainium.imranr.dev/"))) }
                        }
                    }) { Text(stringResource(R.string.obtainium_hint_open)) }
                },
                dismissButton = { TextButton(onClick = { hint = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        item { SettingRow(R.drawable.ic_description, stringResource(R.string.legal_impressum), null, onClick = { open(SettingsPage.IMPRESSUM) }) }
        item { SettingRow(R.drawable.ic_security, stringResource(R.string.legal_privacy), null, onClick = { open(SettingsPage.PRIVACY) }) }
        item { SettingRow(R.drawable.ic_list, stringResource(R.string.legal_licenses), stringResource(R.string.legal_licenses_sub), onClick = { open(SettingsPage.LICENSES) }) }
        item { BackupRows(vm, host) }
        item {
            SettingRow(R.drawable.ic_delete, stringResource(R.string.settings_reset),
                stringResource(if (vm.canReset()) R.string.settings_reset_sub else R.string.settings_reset_locked), onClick = onReset, trailing = Trailing.ACTION)
        }
    }
}

@Composable
private fun AboutPage() {
    val c = LocalContext.current
    fun open(url: String) = runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        InfoCard(listOf(stringResource(R.string.tagline), stringResource(R.string.about_short)), mark = { AnimatedBrandMark(56, decorative = true) })
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.about_for_h), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp).a11yHeading())
            Text(stringResource(R.string.about_for), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.about_what_h), style = MaterialTheme.typography.titleMedium, modifier = Modifier.a11yHeading())
            Text(stringResource(R.string.about_what), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.about_background_h), style = MaterialTheme.typography.titleMedium, modifier = Modifier.a11yHeading())
            Text(stringResource(R.string.about_background), style = MaterialTheme.typography.bodyMedium)
            REFERENCES.forEach { (text, url) ->
                Text(text, style = MaterialTheme.typography.bodySmall,
                    color = if (url != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = if (url != null) Modifier.clickable { open(url) } else Modifier)
            }
            Text(stringResource(R.string.about_dev_h), style = MaterialTheme.typography.titleMedium, modifier = Modifier.a11yHeading())
            Text(stringResource(R.string.about_dev), style = MaterialTheme.typography.bodyMedium)
            Text(DEVELOPER_EMAIL, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { open("mailto:$DEVELOPER_EMAIL") })
        }
    }
}

/** Published contact (impressum, privacy policy, About; user decision on 2026-11-28). */
const val DEVELOPER_EMAIL = "kirill.kronhardt@tu-dortmund.de"

/** The concepts behind Vorsatz (CONCEPT.md §12), as shown in About. */
private val REFERENCES = listOf(
    "Kronhardt, K., & Gerken, J. (2026). Systemic Digital Exploitation and Counteractive Persuasive Technologies: intermediate-level concept synthesis from an annotated portfolio. Frontiers in Artificial Intelligence, 9, 1952265." to "https://doi.org/10.3389/frai.2026.1952265",
    "Fogg, B. J. (2009). A behavior model for persuasive design. Persuasive '09." to "https://doi.org/10.1145/1541948.1541999",
    "Oinas-Kukkonen, H., & Harjumaa, M. (2009). Persuasive Systems Design: Key issues, process model, and system features. CAIS, 24, 485–500." to "https://doi.org/10.17705/1CAIS.02428",
    "Gollwitzer, P. M. (1999). Implementation intentions: Strong effects of simple plans. American Psychologist, 54(7), 493–503." to null,
    "Sheeran, P., & Webb, T. L. (2016). The intention–behavior gap. Social and Personality Psychology Compass, 10(9), 503–518." to null,
    "Ryan, R. M., & Deci, E. L. (2000). Self-determination theory and the facilitation of intrinsic motivation. American Psychologist, 55(1), 68–78." to null,
    "Gray, C. M., Santos, C. T., Bielova, N., & Mildner, T. (2024). An ontology of dark patterns knowledge. CHI '24." to "https://doi.org/10.1145/3613904.3642436",
    "Spiel, K., Hornecker, E., Williams, R. M., & Good, J. (2022). ADHD and technology research – investigated by neurodivergent readers. CHI '22." to "https://doi.org/10.1145/3491102.3517592",
    "WHO / DIMDI (2005). ICF – International Classification of Functioning, Disability and Health." to null,
)

/** Impressum and privacy policy as structured documents (D-77, [LegalMarkup]); the email is a mailto link. */
@Composable
private fun LegalText(body: Int) {
    val text = stringResource(body, DEVELOPER_EMAIL)
    val blocks = remember(text) { LegalMarkup.parse(text) }
    val link = MaterialTheme.colorScheme.primary
    fun linked(s: String) = androidx.compose.ui.text.buildAnnotatedString {
        val i = s.indexOf(DEVELOPER_EMAIL)
        if (i < 0) { append(s); return@buildAnnotatedString }
        append(s.substring(0, i))
        withLink(androidx.compose.ui.text.LinkAnnotation.Url("mailto:$DEVELOPER_EMAIL",
            androidx.compose.ui.text.TextLinkStyles(androidx.compose.ui.text.SpanStyle(color = link)))) { append(DEVELOPER_EMAIL) }
        append(s.substring(i + DEVELOPER_EMAIL.length))
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        blocks.forEach { b ->
            when (b) {
                is LegalMarkup.Info -> InfoCard(b.lines)
                is LegalMarkup.Contact -> androidx.compose.material3.OutlinedCard(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        b.lines.forEachIndexed { i, l ->
                            Text(linked(l), style = if (i == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is LegalMarkup.Heading -> Text(b.text, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp).a11yHeading())
                is LegalMarkup.Paragraph -> Text(linked(b.text), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                is LegalMarkup.Bullet -> Row(Modifier.padding(start = 20.dp, end = 16.dp, top = 3.dp, bottom = 3.dp)) {
                    Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 10.dp))
                    Text(linked(b.text), style = MaterialTheme.typography.bodyMedium)
                }
                is LegalMarkup.Note -> androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(linked(b.text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp))
                }
                is LegalMarkup.Footer -> Text(b.text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp))
            }
        }
    }
}

private data class Lic(val name: String, val by: String, val license: String, val raw: Int)

@Composable
private fun LicensesPage() {
    val c = LocalContext.current
    val items = listOf(
        Lic("Vorsatz (code)", "Kirill Kronhardt", "Apache License 2.0", R.raw.license_apache),
        Lic("Vorsatz (concept, docs, brand)", "Kirill Kronhardt", "CC BY 4.0", R.raw.license_ccby),
        Lic("Atkinson Hyperlegible Next", "Braille Institute of America", "SIL Open Font License 1.1", R.raw.license_ofl),
        Lic("Material Symbols (icons)", "Google", "Apache License 2.0", R.raw.license_apache),
        Lic("AndroidX, Jetpack Compose, Room", "The Android Open Source Project", "Apache License 2.0", R.raw.license_apache),
        Lic("Kotlin, kotlinx.coroutines", "JetBrains", "Apache License 2.0", R.raw.license_apache),
    )
    var showing by remember { mutableStateOf<Lic?>(null) }
    Page {
        items.forEach { l -> item { SettingRow(null, l.name, "${l.license} · ${l.by}", onClick = { showing = l }) } }
    }
    showing?.let { l ->
        val text = remember(l.raw) { c.resources.openRawResource(l.raw).bufferedReader().use { it.readText() } }
        AlertDialog(
            onDismissRequest = { showing = null },
            title = { Text(l.license) },
            text = { Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { showing = null }) { Text(stringResource(R.string.close)) } },
        )
    }
}

@Composable
private fun DeveloperPage(vm: LockViewModel, onLeave: () -> Unit) {
    Page {
        item { InfoCard(listOf(stringResource(R.string.settings_developer), stringResource(R.string.dev_info))) }
        item { SettingRow(R.drawable.ic_lock, stringResource(R.string.settings_test_lock), stringResource(R.string.settings_test_lock_sub), onClick = { vm.testLock() }, trailing = Trailing.ACTION) }
        item { SettingRow(R.drawable.ic_close, stringResource(R.string.dev_off), null, onClick = { vm.devMode = false; onLeave() }, trailing = Trailing.ACTION) }
    }
}

/**
 * D-86: Export (a zip at a place the user picks, e.g. Downloads or a cloud folder) and Import (replaces everything,
 * then restarts). Ships in release builds: it's how data moves from a debug build to a release, or to a new phone.
 */
@Composable
private fun BackupRows(vm: LockViewModel, host: SnackbarHostState) {
    val c = LocalContext.current
    val app = c.applicationContext as VorsatzApp
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Pair<Uri, de.kronhardt.vorsatz.data.Backup.Info>?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun describe(r: de.kronhardt.vorsatz.data.Backup.Result): String? = when (r) {
        is de.kronhardt.vorsatz.data.Backup.Result.Ok -> null
        de.kronhardt.vorsatz.data.Backup.Result.Locked -> c.getString(R.string.settings_import_locked)
        is de.kronhardt.vorsatz.data.Backup.Result.Refused -> when (val p = r.problem) {
            de.kronhardt.vorsatz.data.BackupFormat.Problem.NotABackup -> c.getString(R.string.import_not_backup)
            is de.kronhardt.vorsatz.data.BackupFormat.Problem.Newer -> c.getString(R.string.import_newer, p.appVersion)
        }
    }

    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val ok = runCatching { app.backup.export(uri) }
            busy = false
            host.showSnackbar(ok.fold({ c.getString(R.string.export_done) }, { c.getString(R.string.export_failed, it.message ?: it.javaClass.simpleName) }))
        }
    }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val r = app.backup.peek(uri)
            busy = false
            if (r is de.kronhardt.vorsatz.data.Backup.Result.Ok) pending = uri to r.info else problem = describe(r)
        }
    }

    // on a fresh install, ask for calendar access first: the import maps calendar ids with it (D-86)
    val zipTypes = arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")
    val calendarPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { importLauncher.launch(zipTypes) }

    Column {
        SettingRow(R.drawable.ic_file_download, stringResource(R.string.settings_export), stringResource(R.string.settings_export_sub), onClick = {
            if (!busy) exportLauncher.launch(app.backup.fileName(java.time.LocalDate.now()))
        }, trailing = Trailing.ACTION)
        SettingRow(R.drawable.ic_file_upload, stringResource(R.string.settings_import),
            stringResource(if (vm.canReset()) R.string.settings_import_sub else R.string.settings_import_locked), onClick = {
                if (busy) return@SettingRow
                if (!vm.canReset()) { problem = c.getString(R.string.settings_import_locked); return@SettingRow }
                val granted = androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.READ_CALENDAR) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                if (granted) importLauncher.launch(zipTypes) else calendarPermission.launch(android.Manifest.permission.READ_CALENDAR)
            }, trailing = Trailing.ACTION)
    }

    pending?.let { (uri, info) ->
        val created = info.created?.let { java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
            .withZone(java.time.ZoneId.systemDefault()).format(it) } ?: "?"
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.import_confirm_title)) },
            text = { Text(stringResource(R.string.import_confirm_body, created, info.appVersion)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    busy = true
                    scope.launch {
                        val r = runCatching { app.backup.import(uri) }.getOrElse { e ->
                            busy = false; problem = c.getString(R.string.import_failed, e.message ?: e.javaClass.simpleName); return@launch
                        }
                        if (r is de.kronhardt.vorsatz.data.Backup.Result.Ok) de.kronhardt.vorsatz.data.Backup.restart(c)
                        else { busy = false; problem = describe(r) }
                    }
                }) { Text(stringResource(R.string.import_confirm_ok)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    problem?.let { msg ->
        AlertDialog(
            onDismissRequest = { problem = null },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { problem = null }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/** D-97: the website in the app's language, with the installed version ("0.12.1", without a "-debug" suffix). */
fun updateCheckUrl(c: android.content.Context): String {
    val base = if (c.resources.configuration.locales[0].language == "de") "https://kirkron.github.io/vorsatz-app/de/" else "https://kirkron.github.io/vorsatz-app/"
    return base + "?v=" + BuildConfig.VERSION_NAME.substringBefore('-')
}
