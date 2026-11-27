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
import de.kronhardt.vorsatz.onboarding.CalendarPermissionScreen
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VorsatzTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { App() }
            }
        }
    }
}

private enum class Tab { TODAY, TASKS }
private enum class Overlay { NONE, CALENDARS, EDITOR }

@Composable
private fun App(
    todayVm: TodayViewModel = viewModel(),
    tasksVm: TasksViewModel = viewModel(),
    editorVm: TaskEditorViewModel = viewModel(),
) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    var editorSession by rememberSaveable { mutableLongStateOf(0L) }
    val snackbar = remember { SnackbarHostState() }

    LifecycleResumeEffect(Unit) {
        todayVm.refresh(); tasksVm.refreshDay()
        onPauseOrDispose { }
    }
    TaskSnackbars(tasksVm, snackbar)

    when (overlay) {
        Overlay.CALENDARS -> {
            BackHandler { overlay = Overlay.NONE }
            val state by todayVm.state.collectAsStateWithLifecycle()
            CalendarsScreen(state.calendars, onBack = { overlay = Overlay.NONE })
            return
        }
        Overlay.EDITOR -> {
            val state by editorVm.state.collectAsStateWithLifecycle()
            TaskTunnelScreen(
                vm = editorVm, state = state, today = tasksVm.today(),
                onClose = { overlay = Overlay.NONE },
                onSaved = { edited -> overlay = Overlay.NONE; tasksVm.announceSaved(edited) },
                onDelete = { id, title -> overlay = Overlay.NONE; tasksVm.delete(id, title) },
            )
            return
        }
        Overlay.NONE -> {}
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.TODAY -> TodayTab(todayVm, onShowCalendars = { overlay = Overlay.CALENDARS })
                Tab.TASKS -> {
                    val groups by tasksVm.groups.collectAsStateWithLifecycle()
                    TasksScreen(
                        groups = groups, today = tasksVm.today(), snackbar = snackbar,
                        onNew = { editorSession++; editorVm.open("new-$editorSession"); overlay = Overlay.EDITOR },
                        onEdit = { id -> editorSession++; editorVm.open("edit-$editorSession", editId = id); overlay = Overlay.EDITOR },
                        onComplete = tasksVm::complete,
                        onDelete = { t -> tasksVm.delete(t.id, t.title) },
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
        }
    }
}

/** Today tab: asks for READ_CALENDAR first (one onboarding step, FR-SET-1), then the agenda (M1). */
@Composable
private fun TodayTab(vm: TodayViewModel, onShowCalendars: () -> Unit) {
    val context = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    var hasCalendar by rememberSaveable { mutableStateOf(granted()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> hasCalendar = ok; denied = !ok }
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
    TodayScreen(state, onShowCalendars = onShowCalendars)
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
                is TaskEvent.Deleted -> c.getString(R.string.snack_deleted, e.title) to e.undo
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
