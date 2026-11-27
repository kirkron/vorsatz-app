package de.kronhardt.vorsatz.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import android.provider.CalendarContract.Calendars
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.calendar.AccountKind
import de.kronhardt.vorsatz.calendar.DeviceCalendar

/** M1 exit check (CONCEPT §9): every device calendar with its account type, incl. Exchange (§7). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarsScreen(calendars: List<DeviceCalendar>, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.calendars_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(
                    stringResource(R.string.calendars_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            calendars.groupBy { it.kind }.forEach { (kind, cals) ->
                item(key = "h_$kind") {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
                        Text(kindLabel(kind), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            pluralStringResource(R.plurals.calendars_count, cals.size, cals.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(cals, key = { it.id }) { CalendarRow(it) }
                item(key = "d_$kind") { HorizontalDivider(Modifier.padding(top = 8.dp)) }
            }
        }
    }
}

@Composable
private fun CalendarRow(c: DeviceCalendar) {
    val notes = buildList {
        if (c.isPrimary) add(stringResource(R.string.calendar_primary))
        if (!c.visible) add(stringResource(R.string.calendar_hidden))
        if (c.accessLevel < Calendars.CAL_ACCESS_CONTRIBUTOR) add(stringResource(R.string.calendar_read_only))
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(14.dp).background(Color(c.color).copy(alpha = 1f), CircleShape))
        Column(Modifier.weight(1f)) {
            Text(c.displayName, style = MaterialTheme.typography.bodyLarge)
            Text(
                (listOf(c.accountName) + notes).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun kindLabel(kind: AccountKind) = stringResource(
    when (kind) {
        AccountKind.GOOGLE -> R.string.account_google
        AccountKind.EXCHANGE -> R.string.account_exchange
        AccountKind.LOCAL -> R.string.account_local
        AccountKind.OTHER -> R.string.account_other
    },
)
