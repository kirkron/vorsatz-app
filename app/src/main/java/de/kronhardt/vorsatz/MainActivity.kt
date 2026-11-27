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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.kronhardt.vorsatz.onboarding.CalendarPermissionScreen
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

private enum class Screen { TODAY, CALENDARS }

@Composable
private fun App(vm: TodayViewModel = viewModel()) {
    val context = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    var hasCalendar by rememberSaveable { mutableStateOf(granted()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var screen by rememberSaveable { mutableStateOf(Screen.TODAY) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasCalendar = ok; denied = !ok
    }

    // Re-check on every resume: the user may grant/revoke in system settings; also refreshes "today".
    LifecycleResumeEffect(Unit) {
        hasCalendar = granted()
        vm.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(hasCalendar) { if (hasCalendar) vm.start() }

    if (!hasCalendar) {
        CalendarPermissionScreen(
            denied = denied,
            onAllow = { request.launch(Manifest.permission.READ_CALENDAR) },
            onOpenSettings = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            },
        )
        return
    }
    val state by vm.state.collectAsStateWithLifecycle()
    when (screen) {
        Screen.TODAY -> TodayScreen(state, onShowCalendars = { screen = Screen.CALENDARS })
        Screen.CALENDARS -> {
            BackHandler { screen = Screen.TODAY }
            CalendarsScreen(state.calendars, onBack = { screen = Screen.TODAY })
        }
    }
}
