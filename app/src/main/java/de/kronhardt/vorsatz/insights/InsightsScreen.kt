package de.kronhardt.vorsatz.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.data.BlockOutcome
import de.kronhardt.vorsatz.data.RecurrenceKind
import de.kronhardt.vorsatz.engine.Pace
import de.kronhardt.vorsatz.monitor.CheckInRules
import de.kronhardt.vorsatz.tasks.TaskFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/** D-115: everything the screen shows, read from what the rules already use. */
suspend fun loadInsights(app: VorsatzApp): Insights = withContext(Dispatchers.IO) {
    val today = LocalDate.now()
    val pace = InsightsRules.pace(app.pacing.enabled, app.pacing.days(today), app.pacing.freeToday(today))
    val samples = app.calibration.samples()
    val tasks = app.database.tasks().observeOpen().first()
    val rec = tasks.filter { it.recurrenceKind != RecurrenceKind.NONE }
    val occ = if (rec.isEmpty()) emptyMap() else app.database.tasks().occurrencesOf(rec.map { it.id }).groupBy { it.taskId }
    val starts = app.trigger.eveningStarts().takeLast(7)
    Insights(
        pace = pace,
        grid = loadGrid(app, today),
        estimates = EstimateView(InsightsRules.bins(samples), samples.size, CheckInRules.ratio(samples), app.calibration.applied),
        recurring = rec.map { t ->
            RecurringView(t.title, InsightsRules.marks(occ[t.id].orEmpty().sortedBy { it.id }.map { Triple(it.daysLate, it.plannedMin, it.actualMin) }, n = 8),
                InsightsRules.changes(t.estimateMin, t.baselineEstimateMin, t.intervalDays, t.baselineIntervalDays, t.leadDays))
        },
        evening = EveningView(starts, app.trigger.eveningReminderTime(), starts.size >= 3),
        lower = tasks.filter { it.rejectedCount > 0 || it.unplannedStreak > 0 }
            .map { LowerView(it.title, it.rejectedCount, minOf(it.unplannedStreak, 3)) }
            .sortedByDescending { it.notToday + it.withoutBlock },
    )
}

/** D-116: the grid's days: answered blocks, completions without a block, and the days the suggestion count uses. */
private suspend fun loadGrid(app: VorsatzApp, today: LocalDate): DayGrid {
    val from = today.minusWeeks(GRID_WEEKS.toLong()).with(java.time.DayOfWeek.MONDAY)
    val zone = java.time.ZoneId.systemDefault()
    val blocks = app.database.planning().scheduledFrom(from).filter { it.outcome == BlockOutcome.DONE || it.outcome == BlockOutcome.PARTIAL }.map {
        InsightsRules.BlockFact(it.taskId, it.day, it.outcome == BlockOutcome.PARTIAL,
            (it.actualMin ?: java.time.Duration.between(it.start, it.end).toMinutes().toInt()).toDouble())
    }
    val occ = app.database.tasks().allOccurrences().filter { !it.completedOn.isBefore(from) }
        .map { InsightsRules.Completion(it.taskId, it.completedOn, (it.actualMin ?: it.plannedMin ?: 0).toDouble()) }
    val oneOff = app.database.tasks().done().mapNotNull { t ->
        val d = t.lastCompletedAt?.atZone(zone)?.toLocalDate()?.takeIf { !it.isBefore(from) } ?: return@mapNotNull null
        InsightsRules.Completion(t.id, d, (t.actualMin ?: t.estimateMin ?: 0).toDouble())
    }
    val learns = Pace.usable(app.pacing.days(today)).mapNotNull { it.date }.toSet()
    return DayGrid(today, InsightsRules.doneByDay(blocks, occ + oneOff), learns)
}

/** D-116: at most this many weeks back; the grid shows as many as fit the screen. */
private const val GRID_WEEKS = 26

/**
 * D-115: "What Vorsatz plans with". Every visit starts with the explainer and its affirmation (ethics §5.5: no
 * outcome policing); only then the numbers, each with the rule that uses it.
 */
@Composable
fun InsightsPage(onResetEvening: () -> Unit, onResetCalibration: () -> Unit) {
    var affirmed by remember { mutableStateOf(false) }      // not saved: every visit asks again (D-115)
    if (!affirmed) Gate { affirmed = true } else Data(onResetEvening, onResetCalibration)
}

@Composable
private fun Gate(onOk: () -> Unit) {
    var why by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(stringResource(R.string.gate_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }) }
        item { Text(stringResource(R.string.gate_1)) }
        item { Text(stringResource(R.string.gate_2), style = MaterialTheme.typography.titleMedium) }
        item { Text(stringResource(R.string.gate_3)) }
        item { Button(onClick = onOk, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.gate_ok)) } }
        item { TextButton(onClick = { why = !why }) { Text(stringResource(R.string.gate_why)) } }
        if (why) {
            listOf(R.string.gate_why_1, R.string.gate_why_2, R.string.gate_why_3, R.string.gate_why_4).forEach { item { Text(stringResource(it)) } }
            item { Text(stringResource(R.string.gate_sources_title), style = MaterialTheme.typography.titleSmall) }
            item { Text(stringResource(R.string.gate_sources), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun Data(onResetEvening: () -> Unit, onResetCalibration: () -> Unit) {
    val app = LocalContext.current.applicationContext as VorsatzApp
    var reload by remember { mutableIntStateOf(0) }
    val data by produceState<Insights?>(null, reload) { value = loadInsights(app) }
    val d = data ?: run { Column(Modifier.fillMaxSize().padding(32.dp)) { CircularProgressIndicator() }; return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PaceSection(d.pace, d.grid) }
        item { HorizontalDivider() }
        item { EstimateSection(d.estimates) { onResetCalibration(); reload++ } }
        item { HorizontalDivider() }
        item { RecurringSection(d.recurring) }
        item { HorizontalDivider() }
        item { EveningSection(d.evening) { onResetEvening(); reload++ } }
        item { HorizontalDivider() }
        item { LowerSection(d.lower) }
    }
}

@Composable
private fun Heading(id: Int) = Text(stringResource(id), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** D-116: the rule in words, folded away until asked for. */
@Composable
private fun HowItWorks(vararg texts: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = !open }, contentPadding = PaddingValues(horizontal = 0.dp)) {
        Text(stringResource(R.string.ins_how))
        Icon(painterResource(if (open) R.drawable.ic_remove else R.drawable.ic_add), null, Modifier.padding(start = 4.dp).size(16.dp))
    }
    if (open) texts.forEach { Note(it) }
}

private fun num(x: Double) = String.format(Locale.getDefault(), "%.1f", x)

// ---------------------------------------------------------------- D-114

@Composable
private fun PaceSection(p: PaceView, grid: DayGrid) {
    val c = LocalContext.current
    var minutes by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(R.string.ins_pace_title)
        SingleChoiceSegmentedButtonRow {
            SegmentedButton(selected = !minutes, onClick = { minutes = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text(stringResource(R.string.ins_tasks)) }
            SegmentedButton(selected = minutes, onClick = { minutes = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text(stringResource(R.string.ins_minutes)) }
        }
        DoneGrid(grid, minutes)
        val freeToday = p.todayFreeMin
        val exampleFree = freeToday ?: (8 * 60)
        val captions = buildList {
            if (!p.enabled) add(stringResource(R.string.ins_pace_off))
            if (p.perHour == null || p.share == null) add(stringResource(R.string.ins_pace_few))
            else if (!minutes) {
                add(stringResource(R.string.ins_pace_rate, num(p.perHour)))
                val n = (ceil(p.perHour * exampleFree / 60.0 - 1e-9).toInt() + 1).coerceIn(Pace.MIN, Pace.MAX)
                add(if (freeToday != null) stringResource(R.string.ins_pace_today, TaskFormat.duration(c, freeToday), n) else stringResource(R.string.ins_pace_example, n))
            } else {
                val budget = maxOf(Pace.MIN_BUDGET_MIN, (p.share * exampleFree * Pace.BUDGET_HEADROOM).roundToInt().toLong()).toInt()
                val pct = (p.share * 100).roundToInt()
                add(if (freeToday != null) stringResource(R.string.ins_share_today, pct, TaskFormat.duration(c, budget)) else stringResource(R.string.ins_share_example, pct, TaskFormat.duration(c, budget)))
            }
        }
        val slope = if (minutes) p.share?.times(60) else p.perHour      // per free hour, in tasks or minutes
        Chart(Modifier.fillMaxWidth().height(200.dp).semantics { contentDescription = captions.joinToString(" ") },
            xLabel = stringResource(R.string.ins_axis_free), yLabel = stringResource(if (minutes) R.string.ins_axis_done_min else R.string.ins_axis_done),
            xMax = maxOf(8.0, p.points.maxOfOrNull { it.freeH } ?: 0.0, (freeToday ?: 0) / 60.0).let { ceil(it / 2) * 2 },
            yMax = maxOf(if (minutes) 60.0 else 4.0, p.points.maxOfOrNull { if (minutes) it.doneMin else it.done } ?: 0.0).let { if (minutes) ceil(it / 60) * 60 else ceil(it) },
            points = p.points.map { it.freeH to if (minutes) it.doneMin else it.done },
            slope = slope, marker = freeToday?.let { it / 60.0 } , markerLabel = stringResource(R.string.ins_today))
        captions.forEach { Text(it) }
        HowItWorks(stringResource(R.string.ins_grid_note), stringResource(R.string.ins_pace_note))
    }
}

/** Scatter of [points] with an optional line through 0 with [slope], and a dashed vertical [marker]. */
@Composable
private fun Chart(modifier: Modifier, xLabel: String, yLabel: String, xMax: Double, yMax: Double, points: List<Pair<Double, Double>>,
                  slope: Double?, marker: Double?, markerLabel: String) {
    val tm = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val small = MaterialTheme.typography.labelSmall.copy(color = cs.onSurfaceVariant)
    Canvas(modifier) {
        val left = 40.dp.toPx(); val bottom = size.height - 28.dp.toPx(); val top = 8.dp.toPx(); val right = size.width - 8.dp.toPx()
        fun x(v: Double) = (left + (right - left) * (v / xMax)).toFloat()
        fun y(v: Double) = (bottom - (bottom - top) * (v / yMax)).toFloat()
        axes(left, top, right, bottom, cs.outlineVariant)
        for (i in 0..xMax.toInt() step 2) label(tm, "$i", Offset(x(i.toDouble()), bottom + 4.dp.toPx()), small, center = true)
        listOf(0.0, yMax / 2, yMax).forEach { v -> label(tm, if (v % 1.0 == 0.0) v.toInt().toString() else num(v), Offset(left - 6.dp.toPx(), y(v) - 7.dp.toPx()), small, end = true) }
        label(tm, xLabel, Offset(right, bottom + 14.dp.toPx()), small, end = true)
        label(tm, yLabel, Offset(left + 4.dp.toPx(), top), small)
        slope?.let { s ->
            val xe = minOf(xMax, if (s > 0) yMax / s else xMax)
            drawLine(cs.secondary, Offset(x(0.0), y(0.0)), Offset(x(xe), y(s * xe)), strokeWidth = 2.dp.toPx())
        }
        marker?.let { m ->
            drawLine(cs.onSurfaceVariant, Offset(x(m), top), Offset(x(m), bottom), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            label(tm, markerLabel, Offset(x(m) + 4.dp.toPx(), top + 14.dp.toPx()), small)
        }
        points.forEach { (px, py) -> drawCircle(cs.primary, 5.dp.toPx(), Offset(x(px), y(minOf(py, yMax)))) }
    }
}

private fun DrawScope.axes(left: Float, top: Float, right: Float, bottom: Float, color: Color) {
    drawLine(color, Offset(left, top), Offset(left, bottom), strokeWidth = 1.dp.toPx())
    drawLine(color, Offset(left, bottom), Offset(right, bottom), strokeWidth = 1.dp.toPx())
}

private fun DrawScope.label(tm: androidx.compose.ui.text.TextMeasurer, text: String, at: Offset, style: TextStyle, center: Boolean = false, end: Boolean = false) {
    val r = tm.measure(text, style)
    val dx = when { center -> r.size.width / 2f; end -> r.size.width.toFloat(); else -> 0f }
    drawText(r, topLeft = Offset(at.x - dx, at.y))
}

// ---------------------------------------------------------------- FR-MON-3

@Composable
private fun EstimateSection(e: EstimateView, onReset: () -> Unit) {
    val labels = listOf("<¾", "¾–1", "1–1¼", "1¼–1½", "1½–2", "2+")
    val captions = buildList {
        if (e.median != null) add(stringResource(R.string.ins_est_median, num(e.median)))
        else add(stringResource(R.string.ins_est_few, e.samples))
        add(if (e.applied == 1.0) stringResource(R.string.ins_est_none) else stringResource(R.string.ins_est_applied, num(e.applied)))
    }
    val tm = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val small = MaterialTheme.typography.labelSmall.copy(color = cs.onSurfaceVariant)
    val axis = stringResource(R.string.ins_est_axis)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(R.string.ins_est_title)
        Canvas(Modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = captions.joinToString(" ") }) {
            val left = 8.dp.toPx(); val bottom = size.height - 36.dp.toPx(); val top = 16.dp.toPx(); val right = size.width - 8.dp.toPx()
            val n = e.bins.size; val w = (right - left) / n; val max = maxOf(1, e.bins.maxOrNull() ?: 0)
            drawLine(cs.outlineVariant, Offset(left, bottom), Offset(right, bottom), strokeWidth = 1.dp.toPx())
            e.bins.forEachIndexed { i, v ->
                val h = (bottom - top) * v / max
                if (v > 0) drawRect(cs.primary, Offset(left + i * w + w * 0.15f, bottom - h), Size(w * 0.7f, h))
                if (v > 0) label(tm, "$v", Offset(left + i * w + w / 2, bottom - h - 14.dp.toPx()), small, center = true)
                label(tm, labels[i], Offset(left + i * w + w / 2, bottom + 4.dp.toPx()), small, center = true)
            }
            // where 1× ("as estimated") is: between bins 1 and 2
            val one = left + 2 * w
            drawLine(cs.onSurfaceVariant, Offset(one, top), Offset(one, bottom), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
            label(tm, axis, Offset(right, bottom + 18.dp.toPx()), small, end = true)
        }
        captions.forEach { Text(it) }
        if (e.applied != 1.0) OutlinedButton(onClick = onReset) { Text(stringResource(R.string.settings_calibration_reset)) }
        HowItWorks(stringResource(R.string.ins_est_note))
    }
}

// ---------------------------------------------------------------- FR-TSK-9 (D-116: squares)

@Composable
private fun RecurringSection(list: List<RecurringView>) {
    val c = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(R.string.ins_rec_title)
        if (list.isEmpty()) Text(stringResource(R.string.ins_rec_none))
        else {
            Note(stringResource(R.string.ins_rec_recent))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(RecurringView.Mark.ON_TIME to R.string.ins_rec_on_time, RecurringView.Mark.LATE to R.string.ins_rec_late,
                    RecurringView.Mark.LONGER to R.string.ins_rec_longer).forEach { (m, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Marks(listOf(m)); Text(stringResource(label), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
            list.forEach { r ->
                val change = r.changes.map { ch -> when (ch) {
                    is RecurringView.Change.Estimate -> stringResource(R.string.ins_rec_estimate, TaskFormat.duration(c, ch.to), TaskFormat.duration(c, ch.from))
                    is RecurringView.Change.Interval -> stringResource(R.string.ins_rec_interval, ch.to, ch.from)
                    is RecurringView.Change.Lead -> pluralStringResource(R.plurals.ins_rec_lead, ch.days, ch.days)
                } }.joinToString(" · ")
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(r.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (r.marks.isEmpty()) Text(stringResource(R.string.ins_rec_never), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else Marks(r.marks)
                    }
                    if (change.isNotEmpty()) Text("→ $change", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        HowItWorks(stringResource(R.string.ins_rec_note))
    }
}

/** D-116: one square per time; full = on time, pale = late, a dot = took longer. */
@Composable
private fun Marks(marks: List<RecurringView.Mark>) {
    val cs = MaterialTheme.colorScheme
    val onTime = stringResource(R.string.ins_rec_on_time); val late = stringResource(R.string.ins_rec_late); val longer = stringResource(R.string.ins_rec_longer)
    val desc = marks.joinToString(", ") { when (it) {
        RecurringView.Mark.ON_TIME -> onTime; RecurringView.Mark.LATE -> late
        RecurringView.Mark.LONGER -> longer; RecurringView.Mark.LATE_AND_LONGER -> "$late, $longer"
    } }
    Canvas(Modifier.size(width = (marks.size * 15 - 3).dp, height = 12.dp).semantics { contentDescription = desc }) {
        val cell = 12.dp.toPx(); val gap = 3.dp.toPx()
        marks.forEachIndexed { i, m ->
            val late = m == RecurringView.Mark.LATE || m == RecurringView.Mark.LATE_AND_LONGER
            val longer = m == RecurringView.Mark.LONGER || m == RecurringView.Mark.LATE_AND_LONGER
            val o = Offset(i * (cell + gap), 0f)
            drawRoundRect(if (late) cs.primary.copy(alpha = 0.3f) else cs.primary, o, Size(cell, cell), CornerRadius(2.dp.toPx()))
            if (longer) drawCircle(if (late) cs.primary else cs.onPrimary, 2.dp.toPx(), o + Offset(cell / 2, cell / 2))
        }
    }
}

// ---------------------------------------------------------------- FR-PLN-13

@Composable
private fun EveningSection(e: EveningView, onReset: () -> Unit) {
    val fmt = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val caption = if (e.learned) stringResource(R.string.ins_eve_learned, e.reminder.format(fmt), e.starts.size)
                  else stringResource(R.string.ins_eve_default, e.reminder.format(fmt))
    val tm = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val small = MaterialTheme.typography.labelSmall.copy(color = cs.onSurfaceVariant)
    val markerLabel = stringResource(R.string.ins_eve_marker)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(R.string.ins_eve_title)
        if (e.starts.isNotEmpty()) Canvas(Modifier.fillMaxWidth().height(72.dp).semantics { contentDescription = caption }) {
            val left = 16.dp.toPx(); val right = size.width - 16.dp.toPx(); val line = 36.dp.toPx()
            val from = 17 * 60; val to = 24 * 60
            fun x(t: LocalTime) = left + (right - left) * ((t.toSecondOfDay() / 60).coerceIn(from, to) - from) / (to - from).toFloat()
            drawLine(cs.outlineVariant, Offset(left, line), Offset(right, line), strokeWidth = 1.dp.toPx())
            for (h in 18..24 step 2) {
                val t = if (h == 24) LocalTime.MAX else LocalTime.of(h, 0)
                label(tm, (if (h == 24) LocalTime.MIDNIGHT else t).format(fmt), Offset(if (h == 24) right + 16.dp.toPx() else x(t), line + 8.dp.toPx()), small,
                    center = h != 24, end = h == 24)
            }
            e.starts.forEach { drawCircle(cs.primary, 5.dp.toPx(), Offset(x(it), line)) }
            val m = x(e.reminder)
            val tri = Path().apply { moveTo(m, line - 8.dp.toPx()); lineTo(m - 6.dp.toPx(), line - 18.dp.toPx()); lineTo(m + 6.dp.toPx(), line - 18.dp.toPx()); close() }
            drawPath(tri, cs.secondary)
            drawPath(tri, cs.secondary, style = Stroke(1.dp.toPx()))
            label(tm, markerLabel, Offset(m, 0f), small, center = true)
        }
        Text(caption)
        if (e.learned) OutlinedButton(onClick = onReset) { Text(stringResource(R.string.settings_evening_reset)) }
    }
}

// ---------------------------------------------------------------- §8.5 (D-116: chips)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LowerSection(list: List<LowerView>) {
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(R.string.ins_low_title)
        if (list.isEmpty()) Text(stringResource(R.string.ins_low_none))
        else {
            Note(stringResource(R.string.ins_low_hint))
            val max = list.maxOf { it.notToday + it.withoutBlock }.toDouble()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                list.forEach { l ->
                    val level = InsightsRules.level((l.notToday + l.withoutBlock).toDouble(), max)
                    FilterChip(
                        selected = picked == l.title, onClick = { picked = if (picked == l.title) null else l.title },
                        label = { Text(l.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = cs.secondaryContainer.copy(alpha = SHADES[level]), labelColor = cs.onSecondaryContainer,
                            selectedContainerColor = cs.secondary, selectedLabelColor = cs.onSecondary,
                        ),
                        border = null,
                    )
                }
            }
            list.firstOrNull { it.title == picked }?.let { l ->
                val why = listOfNotNull(
                    l.notToday.takeIf { it > 0 }?.let { stringResource(R.string.ins_low_not_today, it) },
                    l.withoutBlock.takeIf { it > 0 }?.let { stringResource(R.string.ins_low_without, it) },
                ).joinToString(" · ")
                Text("${l.title}: $why")
            }
        }
        HowItWorks(stringResource(R.string.ins_low_note))
    }
}

/** D-116: alpha for shade levels 0–4 (0 = nothing; chips start visible at 1). */
private val SHADES = listOf(0.15f, 0.3f, 0.5f, 0.75f, 1f)

// ---------------------------------------------------------------- D-116 grid

/**
 * GitHub-style grid of what got done per day: weeks as columns (as many as fit), Monday on top. Darker = more,
 * relative to the shown days; empty days stay plain (never "missed"); a dot marks the days the suggestion count
 * learns from; a tap shows the day's number. No totals, no streaks (§5.5, D-116).
 */
@Composable
private fun DoneGrid(g: DayGrid, minutes: Boolean) {
    val c = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val tm = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelSmall.copy(color = cs.onSurfaceVariant)
    val locale = Locale.getDefault()
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val labelW = 28.dp; val cell = 13.dp; val gap = 3.dp
        val weeks = (((maxWidth - labelW) / (cell + gap)).toInt()).coerceIn(4, GRID_WEEKS)
        val firstMonday = g.today.with(java.time.DayOfWeek.MONDAY).minusWeeks((weeks - 1).toLong())
        val value = { d: LocalDate -> g.days[d]?.let { if (minutes) it.minutes else it.tasks } ?: 0.0 }
        val shown = (0 until weeks * 7).map { firstMonday.plusDays(it.toLong()) }.filter { !it.isAfter(g.today) }
        val max = shown.maxOfOrNull(value) ?: 0.0
        val desc = stringResource(R.string.ins_grid_desc, weeks)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(
                Modifier.fillMaxWidth().height(16.dp + (cell + gap) * 7).semantics { contentDescription = desc }
                    .pointerInput(weeks, g) {
                        detectTapGestures { pos ->
                            val col = ((pos.x - labelW.toPx()) / (cell + gap).toPx()).toInt()
                            val row = ((pos.y - 16.dp.toPx()) / (cell + gap).toPx()).toInt()
                            if (pos.x >= labelW.toPx() && col in 0 until weeks && row in 0..6) {
                                val d = firstMonday.plusWeeks(col.toLong()).plusDays(row.toLong())
                                picked = if (d.isAfter(g.today) || d == picked) null else d
                            }
                        }
                    },
            ) {
                val l = labelW.toPx(); val top = 16.dp.toPx(); val cp = cell.toPx(); val step = (cell + gap).toPx(); val r = CornerRadius(2.dp.toPx())
                listOf(0, 2, 4).forEach { row ->
                    label(tm, java.time.DayOfWeek.of(row + 1).getDisplayName(java.time.format.TextStyle.SHORT, locale),
                        Offset(0f, top + row * step - 1.dp.toPx()), small)
                }
                // a month's name above the week its 1st falls in (the last one right-aligned, so it isn't cut off)
                val starts = (0 until weeks).filter { col -> (0..6).any { firstMonday.plusWeeks(col.toLong()).plusDays(it.toLong()).dayOfMonth == 1 } }
                starts.forEach { col ->
                    val first = firstMonday.plusWeeks(col.toLong()).plusDays(6).withDayOfMonth(1)
                    val name = first.month.getDisplayName(java.time.format.TextStyle.SHORT, locale)
                    if (col == weeks - 1) label(tm, name, Offset(l + col * step + cp, 0f), small, end = true)
                    else label(tm, name, Offset(l + col * step, 0f), small)
                }
                for (col in 0 until weeks) {
                    val monday = firstMonday.plusWeeks(col.toLong())
                    for (row in 0..6) {
                        val d = monday.plusDays(row.toLong())
                        if (d.isAfter(g.today)) continue
                        val lv = InsightsRules.level(value(d), max)
                        val o = Offset(l + col * step, top + row * step)
                        drawRoundRect(if (lv == 0) cs.surfaceVariant else cs.primary.copy(alpha = SHADES[lv]), o, Size(cp, cp), r)
                        if (d in g.learns) drawCircle(if (lv >= 3) cs.onPrimary else cs.onSurfaceVariant, 1.8.dp.toPx(), o + Offset(cp / 2, cp / 2))
                        if (d == g.today) drawRoundRect(cs.onSurface, o, Size(cp, cp), r, style = Stroke(1.5.dp.toPx()))
                        if (d == picked) drawRoundRect(cs.secondary, o - Offset(1.dp.toPx(), 1.dp.toPx()), Size(cp + 2.dp.toPx(), cp + 2.dp.toPx()), r, style = Stroke(2.dp.toPx()))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.ins_grid_less), style = small)
                (0..4).forEach { lv ->
                    Canvas(Modifier.size(11.dp)) { drawRoundRect(if (lv == 0) cs.surfaceVariant else cs.primary.copy(alpha = SHADES[lv]), cornerRadius = CornerRadius(2.dp.toPx())) }
                }
                Text(stringResource(R.string.ins_grid_more), style = small)
                Canvas(Modifier.padding(start = 12.dp).size(11.dp)) {
                    drawRoundRect(cs.surfaceVariant, cornerRadius = CornerRadius(2.dp.toPx())); drawCircle(cs.onSurfaceVariant, 1.8.dp.toPx())
                }
                Text(stringResource(R.string.ins_grid_learns), style = small)
            }
            val day = picked
            if (day == null) Note(stringResource(R.string.ins_grid_hint))
            else {
                val date = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
                val v = value(day)
                var line = if (minutes) stringResource(R.string.ins_grid_day_min, date, TaskFormat.duration(c, v.roundToInt()))
                    else pluralStringResource(R.plurals.ins_grid_day_tasks, if (v == 1.0) 1 else 2, date, if (v % 1.0 == 0.0) v.toInt().toString() else num(v))
                if (day in g.learns) line = stringResource(R.string.ins_grid_day_learns, line)
                Text(line)
            }
        }
    }
}
