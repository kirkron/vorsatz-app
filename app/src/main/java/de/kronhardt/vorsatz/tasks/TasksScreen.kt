package de.kronhardt.vorsatz.tasks

import de.kronhardt.vorsatz.ui.TabTopBar
import de.kronhardt.vorsatz.ui.rememberTabScroll
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.data.TaskEntity
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

/** Task list (FR-TSK-8): groups, check button, swipe right = complete, swipe left = delete, Undo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    groups: TaskGroups.Groups?,
    today: LocalDate,
    snackbar: SnackbarHostState,
    onNew: () -> Unit,
    onEdit: (Long) -> Unit,
    onComplete: (Long) -> Unit,
    onDelete: (TaskEntity) -> Unit,
) {
    val scroll = rememberTabScroll()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { TabTopBar(stringResource(R.string.tasks_title), scroll) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            // The extended FAB's animated label isn't exposed to accessibility (uiautomator showed it as NAF),
            // so the button gets an explicit label (FR-UI-5).
            val label = stringResource(R.string.new_task)
            ExtendedFloatingActionButton(
                onClick = onNew,
                icon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
                text = { Text(label) },
                modifier = Modifier.semantics { contentDescription = label },
            )
        },
    ) { padding ->
        val all = groups?.let { it.due + it.planning + it.other }.orEmpty()
        if (groups != null && all.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.tasks_empty), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Text(stringResource(R.string.tasks_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            }
            if (groups != null) listOf(
                R.string.tasks_group_due to groups.due,
                R.string.tasks_group_planning to groups.planning,
                R.string.tasks_group_other to groups.other,
            ).filter { it.second.isNotEmpty() }.forEach { (label, list) ->
                item(key = "h$label") {
                    Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp))
                }
                items(list, key = { it.id }) { t ->
                    SwipeTaskRow(t, today, onClick = { onEdit(t.id) }, onComplete = { onComplete(t.id) }, onDelete = { onDelete(t) })
                }
            }
        }
    }
}

@Composable
private fun SwipeTaskRow(t: TaskEntity, today: LocalDate, onClick: () -> Unit, onComplete: () -> Unit, onDelete: () -> Unit) {
    val c = LocalContext.current
    val density = LocalDensity.current
    val threshold = with(density) { 96.dp.toPx() }
    val offset = remember(t.id) { Animatable(0f) }
    var drag by remember(t.id) { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val completeLabel = stringResource(R.string.swipe_complete)
    val deleteLabel = stringResource(R.string.swipe_delete)

    Box(
        Modifier.fillMaxWidth()
            // swipe actions are also offered to accessibility services (FR-UI-5)
            .semantics { customActions = listOf(CustomAccessibilityAction(completeLabel) { onComplete(); true }, CustomAccessibilityAction(deleteLabel) { onDelete(); true }) },
    ) {
        // reveal behind the row: primary container (complete) or error container (delete) — STYLEGUIDE §3.2
        val toRight = drag > 0
        if (drag != 0f) Row(
            Modifier.matchParentSize()
                .background(if (toRight) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer)
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (toRight) Arrangement.Start else Arrangement.End,
        ) {
            val color = if (toRight) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
            Icon(painterResource(if (toRight) R.drawable.ic_check else R.drawable.ic_delete), contentDescription = null, tint = color)
            Text(if (toRight) completeLabel else deleteLabel, color = color, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 8.dp))
        }
        Row(
            Modifier.fillMaxWidth()
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .background(MaterialTheme.colorScheme.surface)
                .pointerInput(t.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val v = offset.value
                            scope.launch {
                                when {
                                    v > threshold -> onComplete()
                                    v < -threshold -> onDelete()
                                }
                                offset.animateTo(0f); drag = 0f
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f); drag = 0f } },
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            scope.launch { offset.snapTo(offset.value + dx) }
                            drag = offset.value + dx
                        },
                    )
                }
                .clickable(onClick = onClick)
                .heightIn(min = 64.dp)
                .padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onComplete) {
                Icon(painterResource(if (t.recurrence() != Recurrence.None) R.drawable.ic_repeat else R.drawable.ic_circle),
                    contentDescription = stringResource(R.string.complete_task, t.title), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(t.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(TaskFormat.meta(c, t, today), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
