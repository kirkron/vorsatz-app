package de.kronhardt.vorsatz

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.platform.LocalDensity
import de.kronhardt.vorsatz.onboarding.CalendarPermissionScreen
import de.kronhardt.vorsatz.lock.AddAppsScreen
import de.kronhardt.vorsatz.lock.BlockedAppsScreen
import de.kronhardt.vorsatz.lock.LockSetupScreen
import de.kronhardt.vorsatz.lock.LockSetupStep
import de.kronhardt.vorsatz.lock.LockViewModel
import de.kronhardt.vorsatz.lock.SettingsScreen
import de.kronhardt.vorsatz.planning.SessionScreen
import de.kronhardt.vorsatz.planning.SessionViewModel
import de.kronhardt.vorsatz.planning.cardMinMinutes
import de.kronhardt.vorsatz.tasks.CompletionOutcome
import de.kronhardt.vorsatz.tasks.TaskEditorViewModel
import de.kronhardt.vorsatz.tasks.TaskEvent
import de.kronhardt.vorsatz.tasks.TaskFormat
import de.kronhardt.vorsatz.tasks.TaskTunnelScreen
import de.kronhardt.vorsatz.tasks.TasksScreen
import de.kronhardt.vorsatz.tasks.TasksViewModel
import de.kronhardt.vorsatz.today.CalendarsScreen
import de.kronhardt.vorsatz.today.TodayScreen
import de.kronhardt.vorsatz.today.TodayViewModel
import de.kronhardt.vorsatz.ui.theme.VorsatzTheme

/** "Plan now" from the block overlay (FR-LCK-2): start a session, then offer to continue to [returnPkg] (FR-PLN-12). */
data class PlanRequest(val returnPkg: String?, val tomorrow: Boolean = false, val breakdownBlock: Long? = null, val leftBlock: Long? = null, val at: Long = System.nanoTime())

class MainActivity : ComponentActivity() {
    private val planRequest = mutableStateOf<PlanRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readPlanRequest(intent)
        setContent {
            VorsatzTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    App(planRequest = planRequest.value, consumePlanRequest = { planRequest.value = null })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readPlanRequest(intent)
    }

    private fun readPlanRequest(i: Intent?) {
        // a planning block's check-in "Done" (FR-TSK-3): answer it, then open the breakdown
        i?.getLongExtra(EXTRA_BREAKDOWN_BLOCK, -1)?.takeIf { it > 0 }?.let { b ->
            planRequest.value = PlanRequest(null, breakdownBlock = b)
            i.removeExtra(EXTRA_BREAKDOWN_BLOCK)
            return
        }
        i?.getLongExtra(EXTRA_LEFT_BLOCK, -1)?.takeIf { it > 0 }?.let { b ->
            planRequest.value = PlanRequest(null, leftBlock = b)
            i.removeExtra(EXTRA_LEFT_BLOCK)
            return
        }
        if (i?.getBooleanExtra(EXTRA_PLAN, false) == true) {
            planRequest.value = PlanRequest(i.getStringExtra(EXTRA_RETURN_PKG), tomorrow = i.getBooleanExtra(EXTRA_TOMORROW, false))
            i.removeExtra(EXTRA_PLAN)       // not again after a configuration change
        }
    }

    companion object {
        const val EXTRA_PLAN = "de.kronhardt.vorsatz.PLAN"
        const val EXTRA_RETURN_PKG = "de.kronhardt.vorsatz.RETURN_PKG"
        /** From the evening reminder (FR-PLN-13): plan tomorrow. */
        const val EXTRA_TOMORROW = "de.kronhardt.vorsatz.TOMORROW"
        /** From a check-in notification: "Done" on a planning block (FR-TSK-3). */
        const val EXTRA_BREAKDOWN_BLOCK = "de.kronhardt.vorsatz.BREAKDOWN_BLOCK"
        /** D-112: "Other…" in the check-in's "How much is left?" notification. */
        const val EXTRA_LEFT_BLOCK = "de.kronhardt.vorsatz.LEFT_BLOCK"
    }
}

private enum class Tab { TODAY, TASKS, SETTINGS }
/** D-91: the quick-capture screen was shown on the first run. */
private const val KEY_CAPTURE_OFFERED = "capture_offered"

private enum class Overlay { NONE, CALENDARS, EDITOR, SESSION, BLOCKED_APPS, ADD_APPS, LOCK_SETUP, BREAKDOWN, CAPTURE_SETUP }

@Composable
private fun App(
    planRequest: PlanRequest?,
    consumePlanRequest: () -> Unit,
    todayVm: TodayViewModel = viewModel(),
    tasksVm: TasksViewModel = viewModel(),
    editorVm: TaskEditorViewModel = viewModel(),
    sessionVm: SessionViewModel = viewModel(),
    lockVm: LockViewModel = viewModel(),
    breakdownVm: de.kronhardt.vorsatz.tasks.BreakdownViewModel = viewModel(),
) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var editorSession by rememberSaveable { mutableLongStateOf(0L) }
    /** Where the task tunnel returns to: the session (prep task, FR-PLN-7) or the main tabs. */
    var editorFromSession by rememberSaveable { mutableStateOf(false) }
    val fontScale = LocalDensity.current.fontScale
    fun startSession(tomorrow: Boolean = false, focus: Long? = null) { sessionVm.start(cardMinMinutes(fontScale), tomorrow, focus); overlay = Overlay.SESSION }
    /** The app the block overlay intercepted; the end note offers to continue there (FR-PLN-12). */
    var returnPkg by rememberSaveable { mutableStateOf<String?>(null) }
    var setupStart by rememberSaveable { mutableStateOf(LockSetupStep.WHY) }
    var captureAfterSetup by rememberSaveable { mutableStateOf(false) }   // D-91: first run shows quick capture after the lock setup
    var settingsPage by rememberSaveable { mutableStateOf(de.kronhardt.vorsatz.lock.SettingsPage.HOME) }
    val context = LocalContext.current
    /** Where the breakdown returns to (the session's Yesterday card, or the main tabs). */
    var breakdownFromSession by rememberSaveable { mutableStateOf(false) }
    fun openBreakdown(taskId: Long, fromSession: Boolean) { breakdownVm.open(taskId); breakdownFromSession = fromSession; overlay = Overlay.BREAKDOWN }
    LaunchedEffect(planRequest) {
        val r = planRequest ?: return@LaunchedEffect
        consumePlanRequest()
        r.leftBlock?.let { b ->
            (context.applicationContext as VorsatzApp).let { app ->
                androidx.core.app.NotificationManagerCompat.from(app).cancel(de.kronhardt.vorsatz.monitor.CheckIns.notificationId(b))
            }
            tab = Tab.TODAY
            todayVm.askLeft(b)
            return@LaunchedEffect
        }
        r.breakdownBlock?.let { b ->
            val app = context.applicationContext as VorsatzApp
            app.checkIns.answer(b, de.kronhardt.vorsatz.data.BlockOutcome.DONE)
            app.database.planning().block(b)?.let { openBreakdown(it.taskId, fromSession = false) }
            return@LaunchedEffect
        }
        returnPkg = r.returnPkg
        if (r.tomorrow) androidx.core.app.NotificationManagerCompat.from(context).cancel(2001)   // the evening reminder
        startSession(r.tomorrow)
    }
    val snackbar = remember { SnackbarHostState() }

    LifecycleResumeEffect(Unit) {
        todayVm.refresh(); tasksVm.refreshDay()
        onPauseOrDispose { }
    }
    TaskSnackbars(tasksVm, snackbar)
    // D-107: after finishing a task, one skippable question the estimates learn from
    val taskQuestion by tasksVm.question.collectAsStateWithLifecycle()
    taskQuestion?.let { q ->
        de.kronhardt.vorsatz.tasks.FinishQuestionDialog(q, onTiming = tasksVm::answerTiming, onLength = tasksVm::answerLength, onDismiss = tasksVm::dismissQuestion,
            onLeft = tasksVm::answerLeft, onBreakdown = { id -> tasksVm.dismissQuestion(); openBreakdown(id, fromSession = false) })
    }
    val todayQuestion by todayVm.question.collectAsStateWithLifecycle()
    todayQuestion?.let { q ->
        de.kronhardt.vorsatz.tasks.FinishQuestionDialog(q, onTiming = todayVm::answerTiming, onLength = { _, _ -> }, onDismiss = todayVm::dismissQuestion,
            onLeft = todayVm::answerLeft, onBreakdown = { id -> todayVm.dismissQuestion(); openBreakdown(id, fromSession = false) })
    }
    // Today: completion snackbars with Undo, and breakdown requests (M7)
    val todaySnackbar = remember { SnackbarHostState() }
    LaunchedEffect(todayVm) {
        todayVm.events.collect { e ->
            when (e) {
                is TodayViewModel.Event.Breakdown -> openBreakdown(e.taskId, fromSession = false)
                is TodayViewModel.Event.Snack -> {
                    todaySnackbar.currentSnackbarData?.dismiss()
                    val r = todaySnackbar.showSnackbar(e.text, actionLabel = e.undo?.let { context.getString(R.string.undo) }, withDismissAction = true,
                        duration = if (e.undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) e.undo?.invoke()
                }
            }
        }
    }

    // D-132: a task just saved that today's (or a pre-planned tomorrow's) plan misses: ask at once
    val asked by todayVm.state.collectAsStateWithLifecycle()
    asked.ask?.let { d ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { todayVm.closeAsk() },
            title = { Text(stringResource(if (d.tomorrow) R.string.due_card_tomorrow else R.string.due_card_today, d.task.title)) },
            confirmButton = { androidx.compose.material3.Button(onClick = { todayVm.closeAsk(); startSession(tomorrow = d.tomorrow, focus = d.task.id) }) {
                Text(stringResource(if (d.tomorrow) R.string.due_card_add_tomorrow else R.string.due_card_plan_in)) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { todayVm.closeAsk(); todayVm.dismissDue(d) }) { Text(stringResource(R.string.due_card_not_now)) } },
        )
    }

    when (overlay) {
        Overlay.BREAKDOWN -> {
            de.kronhardt.vorsatz.tasks.BreakdownScreen(
                breakdownVm,
                onClose = { overlay = if (breakdownFromSession) Overlay.SESSION else Overlay.NONE },
                onSaved = { n ->
                    if (breakdownFromSession) sessionVm.afterBreakdown()   // D-94: the new steps can be suggested
                    overlay = if (breakdownFromSession) Overlay.SESSION else Overlay.NONE
                    todayVm.refresh(); tasksVm.refreshDay()
                },
            )
            return
        }
        Overlay.CALENDARS -> {
            BackHandler { overlay = Overlay.NONE }
            val state by todayVm.state.collectAsStateWithLifecycle()
            CalendarsScreen(state.calendars, onBack = { overlay = Overlay.NONE; todayVm.refresh() })
            return
        }
        Overlay.EDITOR -> {
            val state by editorVm.state.collectAsStateWithLifecycle()
            fun back() { if (editorFromSession) { sessionVm.loadForesight(); overlay = Overlay.SESSION } else overlay = Overlay.NONE }
            TaskTunnelScreen(
                vm = editorVm, state = state, today = tasksVm.today(),
                onClose = { back() },
                onSaved = { edited, id -> back(); if (!editorFromSession) { tasksVm.announceSaved(edited); todayVm.askAfterSave(id) } },
                onDelete = { id, title -> overlay = Overlay.NONE; tasksVm.delete(id, title) },
            )
            return
        }
        Overlay.SESSION -> {
            val s by sessionVm.ui.collectAsStateWithLifecycle()
            val app = context.applicationContext as VorsatzApp
            val target = returnPkg
            SessionScreen(
                s, sessionVm,
                returnLabel = target?.let { app.catalog.label(it) },
                onContinueTo = {
                    overlay = Overlay.NONE; returnPkg = null; todayVm.refresh()
                    target?.let { pkg -> app.catalog.launchIntent(pkg)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                },
                onClose = { overlay = Overlay.NONE; returnPkg = null; todayVm.refresh() },
                onNewTask = { prefill -> editorSession++; editorFromSession = true; editorVm.open("prep-$editorSession", prefill = prefill); overlay = Overlay.EDITOR },
                onBreakdown = { taskId -> openBreakdown(taskId, fromSession = true) },
            )
            return
        }
        Overlay.BLOCKED_APPS -> {
            BackHandler { overlay = Overlay.NONE }
            BlockedAppsScreen(lockVm, onBack = { overlay = Overlay.NONE }, onAdd = { overlay = Overlay.ADD_APPS })
            return
        }
        Overlay.ADD_APPS -> {
            BackHandler { overlay = Overlay.BLOCKED_APPS }
            AddAppsScreen(lockVm, onClose = { overlay = Overlay.BLOCKED_APPS })
            return
        }
        Overlay.LOCK_SETUP -> {
            LockSetupScreen(lockVm, setupStart, onClose = {
                overlay = if (captureAfterSetup) Overlay.CAPTURE_SETUP else Overlay.NONE
                captureAfterSetup = false
                lockVm.refreshStatus(); todayVm.refresh()
            })
            return
        }
        Overlay.CAPTURE_SETUP -> {
            de.kronhardt.vorsatz.onboarding.CaptureSetupScreen(onClose = { overlay = Overlay.NONE })
            return
        }
        Overlay.NONE -> {}
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.TODAY -> TodayTab(todayVm, todaySnackbar, de.kronhardt.vorsatz.today.TodayActions(
                    onPlan = { startSession() },
                    onPlanTomorrow = { startSession(tomorrow = true) },
                    onTurnOnBlocker = { setupStart = de.kronhardt.vorsatz.lock.blockerSetupStart(); overlay = Overlay.LOCK_SETUP },
                    onOpenTask = { id -> editorSession++; editorFromSession = false; editorVm.open("edit-$editorSession", editId = id); overlay = Overlay.EDITOR },
                    onOpenEvent = { id ->
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.content.ContentUris.withAppendedId(android.provider.CalendarContract.Events.CONTENT_URI, id))) }
                    },
                    onCheck = todayVm::check,
                    onUnlockEvent = { id, on -> todayVm.setEventUnlocked(id, on) },
                    onCalibrationAccept = todayVm::acceptCalibration,
                    onCalibrationDecline = todayVm::declineCalibration,
                    onEditBlock = { b, start, min -> todayVm.editBlock(b, start, min) },
                    onRemoveBlock = { b -> todayVm.removeBlock(b) },
                    onAnswer = todayVm::answer,
                    onSetUpLock = { setupStart = LockSetupStep.WHY; overlay = Overlay.LOCK_SETUP },
                    onDismissLockHint = todayVm::dismissLockHint,
                    onUncomplete = { t -> todayVm.uncomplete(t) },
                    onPlanIn = { d -> startSession(tomorrow = d.tomorrow, focus = d.task.id) },
                    onDismissDue = { d -> todayVm.dismissDue(d) },
                ), onFirstRun = {
                    // D-87: first start (calendar access just granted on the welcome screen): the lock setup follows, once
                    val prefs = context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
                    // D-91: then, once, the ways to capture a task quickly (after the lock setup, even if that was closed early)
                    val offerCapture = !prefs.getBoolean(KEY_CAPTURE_OFFERED, false)
                    if (offerCapture) prefs.edit().putBoolean(KEY_CAPTURE_OFFERED, true).apply()
                    if (!lockVm.setupDone && !prefs.getBoolean(TodayViewModel.KEY_SETUP_OFFERED, false)) {
                        prefs.edit().putBoolean(TodayViewModel.KEY_SETUP_OFFERED, true).apply()
                        setupStart = LockSetupStep.WHY; overlay = Overlay.LOCK_SETUP
                        captureAfterSetup = offerCapture
                    } else if (offerCapture) overlay = Overlay.CAPTURE_SETUP
                })
                Tab.SETTINGS -> SettingsScreen(lockVm, onBlockedApps = { overlay = Overlay.BLOCKED_APPS },
                    onSetup = { step -> setupStart = step; overlay = Overlay.LOCK_SETUP },
                    onReset = {
                        // D-60: start fresh (all in-memory state goes with the process)
                        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                        Runtime.getRuntime().exit(0)
                    },
                    onShowCalendars = { overlay = Overlay.CALENDARS },
                    onQuickCapture = { overlay = Overlay.CAPTURE_SETUP },
                    page = settingsPage, setPage = { settingsPage = it })
                Tab.TASKS -> {
                    val sections by tasksVm.sections.collectAsStateWithLifecycle()
                    TasksScreen(
                        sections = sections, today = tasksVm.today(), snackbar = snackbar,
                        onNew = { editorSession++; editorFromSession = false; editorVm.open("new-$editorSession"); overlay = Overlay.EDITOR },
                        onEdit = { id -> editorSession++; editorFromSession = false; editorVm.open("edit-$editorSession", editId = id); overlay = Overlay.EDITOR },
                        onComplete = tasksVm::complete,
                        onDelete = { t -> tasksVm.delete(t.id, t.title) },
                        onBreakdown = { id -> openBreakdown(id, fromSession = false) },
                        onPartly = tasksVm::partly,
                        onHelp = tasksVm::applyHelp,
                    )
                }
            }
        }
        NavigationBar {
            NavigationBarItem(
                selected = tab == Tab.TODAY, onClick = { tab = Tab.TODAY },
                icon = { Icon(painterResource(R.drawable.ic_today), contentDescription = null) }, label = { Text(stringResource(R.string.nav_today)) },
            )
            NavigationBarItem(
                selected = tab == Tab.TASKS, onClick = { tab = Tab.TASKS },
                icon = { Icon(painterResource(R.drawable.ic_list), contentDescription = null) }, label = { Text(stringResource(R.string.nav_tasks)) },
            )
            NavigationBarItem(
                selected = tab == Tab.SETTINGS, onClick = { tab = Tab.SETTINGS },
                icon = { Icon(painterResource(R.drawable.ic_settings), contentDescription = null) }, label = { Text(stringResource(R.string.nav_settings)) },
            )
        }
    }
}

/** Today tab: asks for READ_CALENDAR first (one onboarding step, FR-SET-1), then the agenda (M1). */
@Composable
private fun TodayTab(vm: TodayViewModel, snackbar: SnackbarHostState, actions: de.kronhardt.vorsatz.today.TodayActions, onFirstRun: () -> Unit) {
    val context = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    var hasCalendar by rememberSaveable { mutableStateOf(granted()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasCalendar = ok; denied = !ok
        if (ok) onFirstRun()
    }
    LifecycleResumeEffect(Unit) { hasCalendar = granted(); onPauseOrDispose { } }
    LaunchedEffect(hasCalendar) { if (hasCalendar) vm.start() }

    if (!hasCalendar) {
        CalendarPermissionScreen(
            denied = denied,
            onAllow = { request.launch(Manifest.permission.READ_CALENDAR) },
            onOpenSettings = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) },
        )
        return
    }
    val state by vm.state.collectAsStateWithLifecycle()
    TodayScreen(state, actions, snackbar)
}

/** Undo snackbars for task actions (D-30, FR-UI-9), incl. the adaptation notice (FR-TSK-9). */
@Composable
private fun TaskSnackbars(vm: TasksViewModel, snackbar: SnackbarHostState) {
    val c = LocalContext.current
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            val undoLabel = c.getString(R.string.undo)
            val (message, undo) = when (e) {
                is TaskEvent.Saved -> c.getString(if (e.edited) R.string.snack_updated else R.string.snack_saved) to null
                is TaskEvent.BlockDone -> {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(c.getString(R.string.snack_checked, e.title), actionLabel = undoLabel, duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) vm.undoBlock(e)
                    return@collect
                }
                is TaskEvent.Partly -> {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(c.getString(R.string.snack_partly, e.title), actionLabel = undoLabel, duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) vm.undoPartly(e)
                    return@collect
                }
                is TaskEvent.Deleted -> c.getString(R.string.snack_deleted, e.title) to e.undo
                is TaskEvent.Helped -> e.text to e.undo
                is TaskEvent.Completed -> when (val o = e.outcome) {
                    is CompletionOutcome.Done -> (o.lastPartOf?.let { c.getString(R.string.snack_completed_last_part, it) } ?: c.getString(R.string.snack_completed, o.title)) to o.undo
                    is CompletionOutcome.Rolled -> {
                        val text = o.adaptation?.let { a -> c.getString(R.string.adapt_snack, o.title, TaskFormat.adaptationChanges(c, a), TaskFormat.adaptationReasons(c, a)) }
                            ?: c.getString(R.string.snack_rolled, o.title, TaskFormat.relative(c, o.nextDue, vm.today()))
                        text to o.undo
                    }
                }
            }
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, actionLabel = if (undo != null) undoLabel else null, duration = if (undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed && undo != null) vm.undo(undo)
        }
    }
}
