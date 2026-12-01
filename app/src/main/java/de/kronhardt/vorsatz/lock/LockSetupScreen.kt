package de.kronhardt.vorsatz.lock

import de.kronhardt.vorsatz.ui.a11yHeading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.remember
import de.kronhardt.vorsatz.tasks.TaskFormat
import de.kronhardt.vorsatz.trigger.FallbackMode
import de.kronhardt.vorsatz.ui.rememberTimeFormatter
import java.time.LocalDate
import java.time.LocalTime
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
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.key
import de.kronhardt.vorsatz.R

/** Steps of the lock setup tunnel (FR-SET-1 subset for M5; prototype onboarding "block" … "exit"). */
enum class LockSetupStep { WHY, CLOCK, FB_MODE, FB_TIMES, FB_LATEST, BLOCK, ALLOW, RESTRICTED, ACCESSIBILITY, NOTIFICATIONS, BATTERY, EXIT }

/**
 * D-88: from Android 13 on, apps installed outside an app store (Vorsatz comes from GitHub) need "Allow restricted
 * settings" before their accessibility service can be switched on; that step is shown only there.
 */
private fun steps(): List<LockSetupStep> = LockSetupStep.entries.filter {
    (it != LockSetupStep.NOTIFICATIONS && it != LockSetupStep.RESTRICTED) || Build.VERSION.SDK_INT >= 33
}

/** Where "turn the blocker on" starts: the restricted-settings step where it exists (a reinstall resets it, D-88). */
fun blockerSetupStart(): LockSetupStep = if (Build.VERSION.SDK_INT >= 33) LockSetupStep.RESTRICTED else LockSetupStep.ACCESSIBILITY

/**
 * D-93: the steps to show. WHY = the whole setup (first run, "set up again"); any other start comes from one settings
 * row (or the Today hint) and shows only the steps of that one setting, then closes, so Back and Done lead back.
 */
private fun stepsFrom(start: LockSetupStep): List<LockSetupStep> {
    val all = steps()
    if (start == LockSetupStep.WHY) return all
    val group = when (start) {
        LockSetupStep.FB_MODE, LockSetupStep.FB_TIMES, LockSetupStep.FB_LATEST ->
            listOf(LockSetupStep.FB_MODE, LockSetupStep.FB_TIMES, LockSetupStep.FB_LATEST)
        LockSetupStep.RESTRICTED, LockSetupStep.ACCESSIBILITY -> listOf(LockSetupStep.RESTRICTED, LockSetupStep.ACCESSIBILITY)
        else -> listOf(start)
    }
    return all.filter { it in group && all.indexOf(it) >= all.indexOf(start) }
}

/**
 * Lock setup as a tunnel (D-27): one decision or one system permission per screen, each detour to system settings
 * comes back to the same step and shows whether it worked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockSetupScreen(vm: LockViewModel, start: LockSetupStep, onClose: () -> Unit) {
    val c = LocalContext.current
    val list = remember(start) { stepsFrom(start) }
    var step by rememberSaveable { mutableStateOf(start) }
    val status by vm.status.collectAsStateWithLifecycle()
    val installed by vm.installed.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(Unit) { vm.loadApps() }
    LifecycleResumeEffect(Unit) { vm.refreshStatus(); onPauseOrDispose { } }
    // suggestions are pre-ticked; the user unticks what they need in the morning (prototype "block" step)
    val rules by vm.rules.collectAsStateWithLifecycle()
    // first setup: the distracting suggestions are pre-ticked; running it again starts from the current blocklist
    LaunchedEffect(installed) {
        if (selected == null && installed != null) selected =
            if (vm.setupDone && rules.isNotEmpty()) rules.mapTo(HashSet()) { it.packageName }
            else installed!!.filter { it.suggest != null && !it.alwaysAllowed }.mapTo(HashSet()) { it.packageName }
    }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshStatus() }

    val i = list.indexOf(step).coerceAtLeast(0)
    fun back() { if (i == 0) onClose() else step = list[i - 1] }
    fun next() {
        if (step == LockSetupStep.BLOCK) vm.finishSetup(installed.orEmpty().filter { it.packageName in selected.orEmpty() }, all = installed.orEmpty())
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
                        if (list.size < 2) return@TopAppBar      // one screen from Settings: no progress
                        val stepCd = stringResource(R.string.step_of, i + 1, list.size)
                        Text(stringResource(R.string.tunnel_progress, i + 1, list.size), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 16.dp).semantics { contentDescription = stepCd })
                    },
                )
                if (list.size > 1) LinearProgressIndicator(progress = { (i + 1f) / list.size }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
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
                            i == list.lastIndex && start != LockSetupStep.WHY -> R.string.done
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
                LockSetupStep.CLOCK -> ClockStep(vm)
                LockSetupStep.FB_MODE -> FallbackModeStep(vm)
                LockSetupStep.FB_TIMES -> FallbackTimesStep(vm)
                LockSetupStep.FB_LATEST -> LatestStep(vm)
                LockSetupStep.BLOCK -> {
                    Headline(R.string.setup_block_q)
                    Body(R.string.setup_block_sub)
                    val apps = installed
                    if (apps == null) CircularProgressIndicator()
                    else {
                        // D-71: every installed app; the especially distracting ones on top (pre-ticked), all others under "Other"
                        val distracting = apps.filter { it.suggest != null && !it.alwaysAllowed }
                        val other = apps.filter { it.suggest == null || it.alwaysAllowed }.sortedBy { it.alwaysAllowed }
                        @Composable
                        fun row(a: InstalledApp) {
                            val on = a.packageName in selected.orEmpty()
                            ListItem(
                                modifier = if (a.alwaysAllowed) Modifier else Modifier.toggleable(on, role = Role.Checkbox) { v ->
                                    selected = if (v) selected.orEmpty() + a.packageName else selected.orEmpty() - a.packageName
                                },
                                leadingContent = { AppIcon(a.packageName) },
                                headlineContent = { Text(a.label, color = if (a.alwaysAllowed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface) },
                                supportingContent = when {
                                    a.alwaysAllowed -> { { Text(stringResource(R.string.always_allowed)) } }
                                    a.suggest != null -> { { Text(stringResource(BlocklistRepository.categoryLabel(a.suggest))) } }
                                    else -> null
                                },
                                trailingContent = { if (!a.alwaysAllowed) Checkbox(on, onCheckedChange = null) },
                            )
                        }
                        Text(stringResource(R.string.setup_block_distracting), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        if (distracting.isEmpty()) Body(R.string.setup_block_none)
                        distracting.sortedWith(compareBy<InstalledApp> { it.suggest!!.ordinal }.thenBy { it.label.lowercase() }).forEach { row(it) }
                        Text(stringResource(R.string.setup_block_other), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp))
                        other.forEach { row(it) }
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
                LockSetupStep.RESTRICTED -> {
                    Headline(R.string.setup_restricted_q)
                    Body(R.string.setup_restricted_sub)
                    if (status.serviceOn) StatusOr(true, R.string.setup_restricted_done) {}
                    else {
                        RestrictedStep(1, R.string.setup_restricted_1) {
                            FilledTonalButton(onClick = { c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text(stringResource(R.string.setup_acc_open)) }
                        }
                        RestrictedStep(2, R.string.setup_restricted_2) {
                            RestrictedMenuSketch()
                            Button(onClick = { openAppInfo(c) }) { Text(stringResource(R.string.setup_open_app_info)) }
                        }
                        RestrictedStep(3, R.string.setup_restricted_3) {}
                        Text(stringResource(R.string.setup_restricted_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** D-88: one numbered instruction of the restricted-settings tutorial, with its action below. */
@Composable
private fun RestrictedStep(n: Int, text: Int, actions: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.sizeIn(minWidth = 28.dp, minHeight = 28.dp)) {
            Box(contentAlignment = Alignment.Center) { Text("$n", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
            actions()
        }
    }
}

/** D-88: what to look for in App info: the ⋮ menu at the top right and its "Allow restricted settings" entry. */
@Composable
private fun RestrictedMenuSketch() {
    val sketchCd = stringResource(R.string.sketch_cd)
    val outline = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.fillMaxWidth().heightIn(min = 128.dp)
            .border(1.dp, outline, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .padding(12.dp)
            // D-90: an illustration, not controls: one description instead of "App info, ⋮, Uninstall updates, …"
            .clearAndSetSemantics { contentDescription = sketchCd },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_arrow_back), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.sketch_app_info), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 12.dp).weight(1f))
            Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(32.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("⋮", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer) }
            }
        }
        Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), shadowElevation = 6.dp, tonalElevation = 2.dp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp),
        ) {
            Column(Modifier.padding(vertical = 4.dp)) {
                Text(stringResource(R.string.sketch_uninstall), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                // highlighted with primary: tertiary (amber) means "planned" only (CLAUDE.md colors)
                Text(stringResource(R.string.sketch_allow_restricted), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 16.dp, vertical = 6.dp))
            }
        }
    }
}

@Composable private fun Headline(res: Int) = Text(stringResource(res), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.a11yHeading())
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

// ---------------------------------------------------------------- alarm steps (M6, FR-SET-1, prototype clock/fbMode/fbTimes/fbLatest)

@Composable
private fun ChoiceRow(selected: Boolean, title: String, sub: String?, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        headlineContent = { Text(title) },
        supportingContent = sub?.let { { Text(it) } },
    )
}

@Composable
private fun ClockStep(vm: LockViewModel) {
    val s by vm.trigger.collectAsStateWithLifecycle()
    val apps = remember { vm.clockApps() }
    val next = remember { vm.nextAlarm() }
    val time = rememberTimeFormatter(java.time.ZoneId.systemDefault())
    // The selection is this step's own observable state (it changes the instant a row is tapped); the stored setting
    // follows. Before, "selected" also depended on clockChosen, a plain preference Compose can't observe, and on a
    // first visit (nothing chosen yet) taps were saved but not drawn until the step was left and re-entered.
    // A one-element list: the outer null = "not chosen yet", the element null = "any clock app".
    var choice by remember { mutableStateOf(if (vm.clockChosen) listOf(s.clockPackage) else null) }
    fun choose(pkg: String?) { choice = listOf(pkg); vm.setClock(pkg) }
    Headline(R.string.setup_clock_q)
    Body(R.string.setup_clock_sub)
    val nextText = next?.let { a ->
        val d = a.at.atZone(java.time.ZoneId.systemDefault())
        stringResource(R.string.next_alarm, TaskFormat.relative(LocalContext.current, d.toLocalDate(), java.time.LocalDate.now()), time(a.at))
    }
    apps.forEach { (pkg, label) ->
        key(pkg) { ChoiceRow(choice == listOf(pkg), label, nextText?.takeIf { next?.creatorPackage == pkg }) { choose(pkg) } }
    }
    ChoiceRow(choice == listOf<String?>(null), stringResource(R.string.setup_clock_any), stringResource(R.string.setup_clock_any_sub)) { choose(null) }
    Text(nextText ?: stringResource(R.string.next_alarm_none), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun FallbackModeStep(vm: LockViewModel) {
    val s by vm.trigger.collectAsStateWithLifecycle()
    Headline(R.string.setup_fb_mode_q)
    listOf(
        FallbackMode.SAME to R.string.fb_same, FallbackMode.WEEKDAY_WEEKEND to R.string.fb_weekend, FallbackMode.EACH to R.string.fb_each,
    ).forEach { (mode, label) ->
        ChoiceRow(s.fallbackMode == mode, stringResource(label), null) {
            // keep the times already set; the first (and the weekend) value carry over
            val entered = when (mode) {
                FallbackMode.SAME -> listOf(s.fallback[0])
                FallbackMode.WEEKDAY_WEEKEND -> listOf(s.fallback[0], s.fallback[5])
                FallbackMode.EACH -> s.fallback
            }
            vm.setFallback(mode, entered)
        }
    }
}

@Composable
private fun FallbackTimesStep(vm: LockViewModel) {
    val s by vm.trigger.collectAsStateWithLifecycle()
    val time = rememberTimeFormatter(java.time.ZoneOffset.UTC)
    Headline(R.string.setup_fb_times_q)
    Body(R.string.setup_fb_times_sub)
    val rows: List<Pair<String, Int>> = when (s.fallbackMode) {
        FallbackMode.SAME -> listOf(stringResource(R.string.fb_every_day) to 0)
        FallbackMode.WEEKDAY_WEEKEND -> listOf(stringResource(R.string.fb_mon_fri) to 0, stringResource(R.string.fb_sat_sun) to 5)
        FallbackMode.EACH -> (0..6).map { TaskFormat.weekday(java.time.DayOfWeek.of(it + 1)) to it }
    }
    var editing by remember { mutableStateOf<Int?>(null) }
    rows.forEach { (label, idx) ->
        ListItem(
            modifier = Modifier.clickable { editing = idx },
            headlineContent = { Text(label) },
            trailingContent = { Text(time(LocalDate.of(1970, 1, 1).atTime(s.fallback[idx]).toInstant(java.time.ZoneOffset.UTC)), style = MaterialTheme.typography.titleMedium) },
        )
    }
    editing?.let { idx ->
        TimeDialog(s.fallback[idx], onDismiss = { editing = null }) { t ->
            editing = null
            val entered = when (s.fallbackMode) {
                FallbackMode.SAME -> listOf(t)
                FallbackMode.WEEKDAY_WEEKEND -> if (idx == 0) listOf(t, s.fallback[5]) else listOf(s.fallback[0], t)
                FallbackMode.EACH -> s.fallback.toMutableList().also { it[idx] = t }
            }
            vm.setFallback(s.fallbackMode, entered)
        }
    }
}

@Composable
private fun LatestStep(vm: LockViewModel) {
    val latest by vm.latestPostpone.collectAsStateWithLifecycle()
    val time = rememberTimeFormatter(java.time.ZoneOffset.UTC)
    var editing by remember { mutableStateOf(false) }
    Headline(R.string.setup_latest_q)
    Body(R.string.setup_latest_sub)
    ListItem(
        modifier = Modifier.clickable { editing = true },
        headlineContent = { Text(stringResource(R.string.setup_latest_label)) },
        trailingContent = { Text(time(LocalDate.of(1970, 1, 1).atTime(latest).toInstant(java.time.ZoneOffset.UTC)), style = MaterialTheme.typography.titleMedium) },
    )
    if (editing) TimeDialog(latest, onDismiss = { editing = false }) { t -> editing = false; vm.setLatestPostpone(t) }
}

/** M3 time picker in a dialog (FR-UI-4: times use the TimePicker). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onSet: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state) },
        confirmButton = { TextButton(onClick = { onSet(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.set)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
