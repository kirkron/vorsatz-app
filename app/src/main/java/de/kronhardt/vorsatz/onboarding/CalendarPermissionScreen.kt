package de.kronhardt.vorsatz.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.ui.BrandMark

/**
 * First run: one onboarding step (FR-SET-1) asking for READ_CALENDAR with a plain-language "why".
 * The full onboarding tunnel follows in later milestones; this step will become one of its screens.
 */
@Composable
fun CalendarPermissionScreen(denied: Boolean, onAllow: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(32.dp))
        BrandMark(size = 96)                                    // brand surface allowed on welcome (STYLEGUIDE §3.2 rule 4)
        Text(stringResource(R.string.welcome_headline), style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.calendar_permission_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.calendar_permission_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        if (denied) {
            Text(stringResource(R.string.calendar_permission_denied), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_app_settings)) }
        }
        Button(onClick = onAllow, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.calendar_permission_allow)) }
    }
}
