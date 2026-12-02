package de.kronhardt.vorsatz.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.data.TaskEntity
import de.kronhardt.vorsatz.monitor.Timing
import de.kronhardt.vorsatz.ui.a11yHeading
import java.time.LocalDate

/**
 * D-107: what finishing a task asks, so estimates and the planning learn from it. A task done in its planned block:
 * "compared to the plan?" (like the check-in, D-96). Done without a block: "How long did it take?". Always skippable.
 */
sealed interface FinishQuestion {
    data class Timing(val blockId: Long, val title: String) : FinishQuestion
    data class Length(val taskId: Long, val title: String) : FinishQuestion
}

private val LENGTHS = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120)

@Composable
fun FinishQuestionDialog(q: FinishQuestion, onTiming: (Long, Timing) -> Unit, onLength: (Long, Int) -> Unit, onDismiss: () -> Unit) {
    val c = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(when (q) {
                is FinishQuestion.Timing -> stringResource(R.string.checkin_timing_title, q.title)
                is FinishQuestion.Length -> stringResource(R.string.finish_length_title, q.title)
            })
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(if (q is FinishQuestion.Timing) R.string.finish_timing_sub else R.string.finish_length_sub),
                    style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (q) {
                        is FinishQuestion.Timing -> listOf(
                            Timing.SHORTER to R.string.timing_shorter, Timing.AS_PLANNED to R.string.timing_as_planned, Timing.LONGER to R.string.timing_longer,
                        ).forEach { (t, label) ->
                            FilledTonalButton(onClick = { onTiming(q.blockId, t) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(label)) }
                        }
                        is FinishQuestion.Length -> LENGTHS.forEach { m ->
                            SuggestionChip(onClick = { onLength(q.taskId, m) }, label = { Text(TaskFormat.duration(c, m)) }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.skip)) } },
    )
}

/** D-106: tapping a task in the list: everything one can do with it, in one place. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskActionsSheet(
    t: TaskEntity, today: LocalDate, onDismiss: () -> Unit,
    onEdit: () -> Unit, onBreakdown: () -> Unit, onComplete: () -> Unit, onDelete: () -> Unit,
) {
    val c = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp)) {
                Text(t.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.a11yHeading())
                Text(TaskFormat.whenLine(c, t, today), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ActionRow(R.drawable.ic_edit, stringResource(R.string.tunnel_edit)) { onDismiss(); onEdit() }
            // a recurring task comes back as a whole; breaking it down is for one-off tasks
            if (t.recurrence() == Recurrence.None) ActionRow(R.drawable.ic_account_tree, stringResource(R.string.breakdown_title)) { onDismiss(); onBreakdown() }
            ActionRow(R.drawable.ic_check, stringResource(R.string.swipe_complete)) { onDismiss(); onComplete() }
            ActionRow(R.drawable.ic_delete, stringResource(R.string.delete)) { onDismiss(); onDelete() }
        }
    }
}

@Composable
private fun ActionRow(icon: Int, label: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
    )
}
