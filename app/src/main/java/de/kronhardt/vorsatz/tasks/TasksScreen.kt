package de.kronhardt.vorsatz.tasks

import de.kronhardt.vorsatz.ui.a11yHeading
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.mutableStateOf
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
    sections: List<TaskList.Section>?,
    today: LocalDate,
    snackbar: SnackbarHostState,
    onNew: () -> Unit,
    onEdit: (Long) -> Unit,
    onComplete: (Long) -> Unit,
    onDelete: (TaskEntity) -> Unit,
    onBreakdown: (Long) -> Unit = {},
    onPartly: (Long) -> Unit = {},
    onHelp: (TaskEntity, Help) -> Unit = { _, _ -> },
) {
    val scroll = rememberTabScroll()
    // D-106: tapping a task opens its actions (edit, break down, done, delete)
    var menuFor by remember { mutableStateOf<TaskEntity?>(null) }
    var missingFor by remember { mutableStateOf<TaskEntity?>(null) }
    menuFor?.let { t ->
        TaskActionsSheet(t, today, onDismiss = { menuFor = null },
            onEdit = { onEdit(t.id) }, onBreakdown = { onBreakdown(t.id) }, onComplete = { onComplete(t.id) }, onDelete = { onDelete(t) }, onPartly = { onPartly(t.id) },
            onMissing = { missingFor = t })
    }
    // D-122: "What's missing?", opened from the task's actions
    missingFor?.let { t ->
        WhatsMissingSheet(t, afterNotToday = false, onDismiss = { missingFor = null },
            onHelp = { h -> missingFor = null; onHelp(t, h) }, onBreakdown = { missingFor = null; onBreakdown(t.id) })
    }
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
        val all = sections?.flatMap { it.tasks }.orEmpty()
        if (sections != null && all.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.tasks_empty), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(stringResource(R.string.tasks_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            sections?.forEach { sec ->
                item(key = "h${sec.bucket}") {
                    Text(stringResource(bucketLabel(sec.bucket)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 12.dp, bottom = 0.dp).a11yHeading())
                }
                items(sec.tasks, key = { it.id }) { t ->
                    SwipeTaskRow(t, today, onClick = { menuFor = t }, onComplete = { onComplete(t.id) }, onDelete = { onDelete(t) })
                }
            }
        }
    }
}

private fun bucketLabel(b: TaskList.Bucket): Int = when (b) {
    TaskList.Bucket.NO_DATE -> R.string.tasks_no_date
    TaskList.Bucket.TODAY -> R.string.tasks_today
    TaskList.Bucket.TOMORROW -> R.string.tasks_tomorrow
    TaskList.Bucket.THIS_WEEK -> R.string.tasks_this_week
    TaskList.Bucket.LATER -> R.string.tasks_later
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

    Box(Modifier.fillMaxWidth()) {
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
        val resting = TaskList.resting(t, today)
        Surface(
            modifier = Modifier.fillMaxWidth()
                // swipe actions are also offered to accessibility services (FR-UI-5), on the node TalkBack focuses (D-90)
                .semantics { customActions = listOf(CustomAccessibilityAction(completeLabel) { onComplete(); true }, CustomAccessibilityAction(deleteLabel) { onDelete(); true }) }
                .offset { IntOffset(offset.value.roundToInt(), 0) }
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
                },
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            color = if (resting) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(Modifier.heightIn(min = 64.dp).padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (resting) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    Text(TaskFormat.whenLine(c, t, today), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val tags = TaskFormat.tags(c, t, today)
                    if (tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        tags.forEach { (icon, text) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (icon != null) Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp).padding(end = 2.dp))
                                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                // the check sits where the planning card has [Add]; a resting recurring task shows it as done
                IconButton(onClick = onComplete) {
                    // D-108: a partly done task shows a half-filled circle
                    val partly = !resting && t.partlyDoneOn != null
                    Icon(painterResource(when { resting -> R.drawable.ic_check_circle; partly -> R.drawable.ic_partly; else -> R.drawable.ic_circle }),
                        contentDescription = stringResource(if (resting) R.string.complete_again else R.string.complete_task, t.title),
                        tint = if (resting || partly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
