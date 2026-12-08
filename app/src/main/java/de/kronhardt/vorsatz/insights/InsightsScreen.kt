package de.kronhardt.vorsatz.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp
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
        estimates = EstimateView(InsightsRules.bins(samples), samples.size, CheckInRules.ratio(samples), app.calibration.applied),
        recurring = rec.map { t ->
            RecurringView(t.title, InsightsRules.marks(occ[t.id].orEmpty().sortedBy { it.id }.map { Triple(it.daysLate, it.plannedMin, it.actualMin) }),
                InsightsRules.changes(t.estimateMin, t.baselineEstimateMin, t.intervalDays, t.baselineIntervalDays, t.leadDays))
        },
        evening = EveningView(starts, app.trigger.eveningReminderTime(), starts.size >= 3),
        lower = tasks.filter { it.rejectedCount > 0 || it.unplannedStreak > 0 }
            .map { LowerView(it.title, it.rejectedCount, minOf(it.unplannedStreak, 3)) },
    )
}

/**
 * D-115: "What Vorsatz plans with". Every visit starts with the explainer and its affirmation (ethics §5.5: no
 * outcome policing); only then the numbers, each with the rule that uses it.
 */
@Composable
fun InsightsPage() {
    var affirmed by remember { mutableStateOf(false) }      // not saved: every visit asks again (D-115)
    if (!affirmed) Gate { affirmed = true } else Data()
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
private fun Data() {
    val app = LocalContext.current.applicationContext as VorsatzApp
    val data by produceState<Insights?>(null) { value = loadInsights(app) }
    val d = data ?: run { Column(Modifier.fillMaxSize().padding(32.dp)) { CircularProgressIndicator() }; return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PaceSection(d.pace) }
        item { HorizontalDivider() }
        item { EstimateSection(d.estimates) }
        item { HorizontalDivider() }
        item { RecurringSection(d.recurring) }
        item { HorizontalDivider() }
        item { EveningSection(d.evening) }
        item { HorizontalDivider() }
        item { LowerSection(d.lower) }
    }
}

@Composable
private fun Heading(id: Int) = Text(stringResource(id), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun num(x: Double) = String.format(Locale.getDefault(), "%.1f", x)

// ---------------------------------------------------------------- D-114

@Composable
private fun PaceSection(p: PaceView) {
    val c = LocalContext.current
    var minutes by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(R.string.ins_pace_title)
        SingleChoiceSegmentedButtonRow {
            SegmentedButton(selected = !minutes, onClick = { minutes = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text(stringResource(R.string.ins_tasks)) }
            SegmentedButton(selected = minutes, onClick = { minutes = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text(stringResource(R.string.ins_minutes)) }
        }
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
        Note(stringResource(R.string.ins_pace_note))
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
private fun EstimateSection(e: EstimateView) {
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
        Note(stringResource(R.string.ins_est_note))
    }
}

// ---------------------------------------------------------------- FR-TSK-9

@Composable
private fun RecurringSection(list: List<RecurringView>) {
    val c = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(R.string.ins_rec_title)
        if (list.isEmpty()) Text(stringResource(R.string.ins_rec_none))
        else {
            Note(stringResource(R.string.ins_rec_legend))
            list.forEach { r ->
                val marks = r.marks.joinToString(" ") { when (it) {
                    RecurringView.Mark.ON_TIME -> "○"; RecurringView.Mark.LATE -> "●"; RecurringView.Mark.LONGER -> "◆"; RecurringView.Mark.LATE_AND_LONGER -> "●◆" } }
                val change = if (r.changes.isEmpty()) stringResource(R.string.ins_rec_unchanged) else r.changes.map { ch -> when (ch) {
                    is RecurringView.Change.Estimate -> stringResource(R.string.ins_rec_estimate, TaskFormat.duration(c, ch.to), TaskFormat.duration(c, ch.from))
                    is RecurringView.Change.Interval -> stringResource(R.string.ins_rec_interval, ch.to, ch.from)
                    is RecurringView.Change.Lead -> pluralStringResource(R.plurals.ins_rec_lead, ch.days, ch.days)
                } }.joinToString(" · ")
                Column {
                    Text(r.title, style = MaterialTheme.typography.bodyLarge)
                    Text(listOfNotNull(marks.ifEmpty { null }, "→ $change").joinToString("   "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Note(stringResource(R.string.ins_rec_note))
    }
}

// ---------------------------------------------------------------- FR-PLN-13

@Composable
private fun EveningSection(e: EveningView) {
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
                label(tm, (if (h == 24) LocalTime.MIDNIGHT else t).format(fmt), Offset(x(t), line + 8.dp.toPx()), small, center = true)
            }
            e.starts.forEach { drawCircle(cs.primary, 5.dp.toPx(), Offset(x(it), line)) }
            val m = x(e.reminder)
            val tri = Path().apply { moveTo(m, line - 8.dp.toPx()); lineTo(m - 6.dp.toPx(), line - 18.dp.toPx()); lineTo(m + 6.dp.toPx(), line - 18.dp.toPx()); close() }
            drawPath(tri, cs.secondary)
            drawPath(tri, cs.secondary, style = Stroke(1.dp.toPx()))
            label(tm, markerLabel, Offset(m, 0f), small, center = true)
        }
        Text(caption)
    }
}

// ---------------------------------------------------------------- §8.5

@Composable
private fun LowerSection(list: List<LowerView>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Heading(R.string.ins_low_title)
        if (list.isEmpty()) Text(stringResource(R.string.ins_low_none))
        list.forEach { l ->
            val why = listOfNotNull(
                l.notToday.takeIf { it > 0 }?.let { stringResource(R.string.ins_low_not_today, it) },
                l.withoutBlock.takeIf { it > 0 }?.let { stringResource(R.string.ins_low_without, it) },
            ).joinToString(" · ")
            Column {
                Text(l.title, style = MaterialTheme.typography.bodyLarge)
                Text(why, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Note(stringResource(R.string.ins_low_note))
    }
}
