package de.kronhardt.vorsatz.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.tasks.RepeatKind
import de.kronhardt.vorsatz.tasks.TaskDraft
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Debug builds only (src/debug): seeds test tasks without typing them through the tunnel, for tools/e2e.
 * Guarded by the DUMP permission, which adb's shell has and ordinary apps can't get.
 *
 *   adb shell am broadcast -n de.kronhardt.vorsatz/.debug.SeedReceiver --es preset m4
 *   adb shell am broadcast -n de.kronhardt.vorsatz/.debug.SeedReceiver --es block com.android.chrome --ez lock true
 *   adb shell am broadcast -n de.kronhardt.vorsatz/.debug.SeedReceiver --es fallback 15:42 [--ez preplanned_today true]
 */
class SeedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as VorsatzApp
        val today = LocalDate.now()
        val preset = intent.getStringExtra("preset") ?: "m4"
        // M7: a task whose block ends ~70 s from now (check-in), and a "Plan: …" block from yesterday (Yesterday card)
        if (preset == "m7") {
            val pending = goAsync()
            app.appScope.launch {
                try {
                    val zone = java.time.ZoneId.systemDefault()
                    val cals = de.kronhardt.vorsatz.calendar.CalendarRepository(context.contentResolver).calendars()
                    val cal = de.kronhardt.vorsatz.calendar.WriteTarget.candidates(context, cals).first()
                    val writer = de.kronhardt.vorsatz.calendar.EventWriter(context.contentResolver)
                    val report = app.tasks.save(TaskDraft(title = "E2E_Report", needsPlanning = false, estimateMin = 30, repeat = RepeatKind.NONE), null)
                    val thesis = app.tasks.save(TaskDraft(title = "E2E_Thesis", needsPlanning = true, repeat = RepeatKind.NONE), null)
                    val end = java.time.Instant.now().plusSeconds(70)
                    val start = end.minusSeconds(30 * 60)
                    val e1 = writer.insert(cal.id, de.kronhardt.vorsatz.calendar.NewEvent("E2E_Report", "[Vorsatz]", start, end), zone, 15)
                    val b1 = de.kronhardt.vorsatz.data.PlannedBlockEntity(taskId = report, sessionId = null, kind = "FULL", calendarId = cal.id,
                        eventId = e1, title = "E2E_Report", day = today, start = start, end = end, estimateMin = 30)
                    val id1 = app.database.planning().insertBlock(b1)
                    app.checkIns.schedule(b1.copy(id = id1))
                    val y = today.minusDays(1)
                    val ys = y.atTime(10, 0).atZone(zone).toInstant(); val ye = ys.plusSeconds(30 * 60)
                    val e2 = writer.insert(cal.id, de.kronhardt.vorsatz.calendar.NewEvent("Plan: E2E_Thesis", "[Vorsatz]", ys, ye), zone, 15)
                    app.database.planning().insertBlock(de.kronhardt.vorsatz.data.PlannedBlockEntity(taskId = thesis, sessionId = null, kind = "PLAN",
                        calendarId = cal.id, eventId = e2, title = "Plan: E2E_Thesis", day = y, start = ys, end = ye))
                    pending.resultData = "m7 seeded, check-in at $end"
                } catch (t: Throwable) {
                    pending.resultData = "failed: $t"
                } finally { pending.finish() }
            }
            return
        }
        // D-114: demo tasks, plus six earlier planned days (2–7 days ago) with 4 blocks each, 1 done: a slow pace
        if (preset == "pace" || preset == "insights") {
            val pending = goAsync()
            app.appScope.launch {
                try {
                    val zone = java.time.ZoneId.systemDefault()
                    val ids = listOf(
                        TaskDraft(title = "Write seminar feedback", needsPlanning = false, estimateMin = 60, repeat = RepeatKind.NONE),
                        TaskDraft(title = "Reply to landlord", needsPlanning = false, estimateMin = 15, repeat = RepeatKind.NONE),
                        TaskDraft(title = "Order printer ink", needsPlanning = false, estimateMin = 5, repeat = RepeatKind.NONE),
                        TaskDraft(title = "Sort receipts", needsPlanning = false, estimateMin = 30, repeat = RepeatKind.NONE),
                        TaskDraft(title = "Call the bank", needsPlanning = false, estimateMin = 15, repeat = RepeatKind.NONE),
                        TaskDraft(title = "Clean the bike", needsPlanning = false, estimateMin = 30, repeat = RepeatKind.NONE),
                    ).map { app.tasks.save(it, editId = null) }
                    val db = app.database.planning()
                    for (ago in 2L..7L) {
                        val d = today.minusDays(ago)
                        db.insertSession(de.kronhardt.vorsatz.data.PlanningSessionEntity(forDate = d, startedAt = d.atTime(8, 0).atZone(zone).toInstant(),
                            mode = de.kronhardt.vorsatz.data.SessionMode.NORMAL, freeMin = if (preset == "insights") listOf(840, 540, 720, 360, 660, 480)[ago.toInt() - 2] else 840))
                        repeat(4) { i ->
                            val s = d.atTime(9 + 2 * i, 0).atZone(zone).toInstant()
                            db.insertBlock(de.kronhardt.vorsatz.data.PlannedBlockEntity(taskId = ids[i], sessionId = null, kind = "FULL", calendarId = 0,
                                eventId = -(ago * 10 + i), title = "old", day = d, start = s, end = s.plusSeconds(1800), scheduled = true,
                                outcome = if (i == 0 || (preset == "insights" && i <= (ago % 3).toInt())) de.kronhardt.vorsatz.data.BlockOutcome.DONE else de.kronhardt.vorsatz.data.BlockOutcome.NOT_DONE))
                        }
                    }
                    // D-115: something for every section of the statistics screen
                    if (preset == "insights") {
                        val tasks = app.database.tasks()
                        listOf(15, 25, 30, 30, 35, 40, 40, 45, 60, 20, 30, 50).forEachIndexed { i, took ->
                            val id = app.tasks.save(TaskDraft(title = "done $i", needsPlanning = false, estimateMin = 30, repeat = RepeatKind.NONE), null)
                            tasks.get(id)?.let { tasks.update(it.copy(status = de.kronhardt.vorsatz.data.TaskStatus.DONE, actualMin = took,
                                lastCompletedAt = java.time.Instant.now().minus(java.time.Duration.ofDays(i.toLong())))) }
                        }
                        // D-118: one completed long ago, for the keep-for limit
                        val old = app.tasks.save(TaskDraft(title = "Old finished task", needsPlanning = false, estimateMin = 30, repeat = RepeatKind.NONE), null)
                        tasks.get(old)?.let { tasks.update(it.copy(status = de.kronhardt.vorsatz.data.TaskStatus.DONE,
                            lastCompletedAt = java.time.Instant.now().minus(java.time.Duration.ofDays(40)))) }
                        val plants = app.tasks.save(TaskDraft(title = "Water the plants", needsPlanning = false, estimateMin = 45, repeat = RepeatKind.AFTER, afterDays = 3), null)
                        tasks.get(plants)?.let { tasks.update(it.copy(baselineEstimateMin = 35, leadDays = 1)) }
                        listOf(Triple(0, 35, 35), Triple(1, 35, 45), Triple(2, 35, 40), Triple(1, 45, 45)).forEachIndexed { i, (late, planned, actual) ->
                            tasks.insertOccurrence(de.kronhardt.vorsatz.data.OccurrenceEntity(taskId = plants, dueDate = today.minusDays(12L - 3 * i),
                                completedOn = today.minusDays(12L - 3 * i - late), daysLate = late, plannedMin = planned, actualMin = actual))
                        }
                        tasks.get(ids[5])?.let { tasks.update(it.copy(unplannedStreak = 2)) }
                        listOf("20:10", "21:05", "20:40", "19:55", "20:30").forEach { app.trigger.recordEveningStart(java.time.LocalTime.parse(it)) }
                    }
                    pending.resultData = "pace seeded"
                } catch (t: Throwable) {
                    pending.resultData = "failed: $t"
                } finally { pending.finish() }
            }
            return
        }
        // D-122: a task set aside twice in the last two weeks (the next "Not today" asks what's missing)
        if (preset == "missing") {
            val pending = goAsync()
            app.appScope.launch {
                try {
                    val zone = java.time.ZoneId.systemDefault()
                    val id = app.tasks.save(TaskDraft(title = "Fix the shelf", needsPlanning = false, estimateMin = 60, repeat = RepeatKind.NONE), null)
                    val db = app.database.planning()
                    for (ago in listOf(5L, 2L)) {
                        val at = today.minusDays(ago).atTime(8, 0).atZone(zone).toInstant()
                        val sid = db.insertSession(de.kronhardt.vorsatz.data.PlanningSessionEntity(forDate = today.minusDays(ago), startedAt = at,
                            mode = de.kronhardt.vorsatz.data.SessionMode.NORMAL))
                        db.log(de.kronhardt.vorsatz.data.SuggestionLogEntity(sessionId = sid, taskId = id,
                            action = de.kronhardt.vorsatz.data.SuggestionAction.REJECTED, at = at.plusSeconds(60)))
                    }
                    pending.resultData = "missing seeded"
                } catch (t: Throwable) {
                    pending.resultData = "failed: $t"
                } finally { pending.finish() }
            }
            return
        }
        // D-125..D-130: a task done today without a block, a task due today on an already planned day, one due next week,
        // and a recurring task that still had an old deadline
        if (preset == "deadlines") {
            val pending = goAsync()
            app.appScope.launch {
                try {
                    val zone = java.time.ZoneId.systemDefault()
                    val done = app.tasks.save(TaskDraft(title = "E2E_DoneUnplanned", needsPlanning = false, estimateMin = 10, repeat = RepeatKind.NONE), null)
                    app.tasks.complete(done, unplanned = true)
                    app.tasks.save(TaskDraft(title = "E2E_DueToday", needsPlanning = false, estimateMin = 15, deadline = today, repeat = RepeatKind.NONE), null)
                    app.tasks.save(TaskDraft(title = "E2E_DueNextWeek", needsPlanning = false, estimateMin = 20, deadline = today.plusDays(6), repeat = RepeatKind.NONE), null)
                    val now = java.time.Instant.now()
                    app.database.planning().insertSession(de.kronhardt.vorsatz.data.PlanningSessionEntity(forDate = today, startedAt = now.minusSeconds(600),
                        mode = de.kronhardt.vorsatz.data.SessionMode.NORMAL, completedAt = now.minusSeconds(300), durationSec = 300))
                    pending.resultData = "deadlines seeded"
                } catch (t: Throwable) {
                    pending.resultData = "failed: $t"
                } finally { pending.finish() }
            }
            return
        }
        // D-122: run the free-time check now (instead of waiting for the half hour)
        if (preset == "nudge_check") {
            val pending = goAsync()
            app.appScope.launch { try { app.nudge.check(); pending.resultData = "checked" } finally { pending.finish() } }
            return
        }
        // M6: fallback time (HH:mm, same every day, any clock app) and/or "today was planned last night"
        if (intent.hasExtra("fallback") || intent.getBooleanExtra("preplanned_today", false)) {
            if (app.lock.setupDate == null) app.lock.setupDate = today
            intent.getStringExtra("fallback")?.let { t ->
                app.trigger.clockChosen = true
                app.trigger.settings = de.kronhardt.vorsatz.trigger.TriggerSettings(
                    clockPackage = null, fallbackMode = de.kronhardt.vorsatz.trigger.FallbackMode.SAME,
                    fallback = List(7) { java.time.LocalTime.parse(t) },
                )
            }
            if (intent.getBooleanExtra("preplanned_today", false)) app.trigger.markPreplanned(today)
            app.trigger.reschedule()
            resultData = "trigger ${app.trigger.scheduled}"
            return
        }
        // M5: block the given packages (comma separated) and/or engage a lock as on a day without an alarm
        intent.getStringExtra("block")?.let { list ->
            val pending = goAsync()
            app.appScope.launch {
                try {
                    val apps = list.split(',').mapNotNull { app.catalog.describe(it.trim()) }
                    app.blocklist.add(apps) { "USER" }
                    if (app.lock.setupDate == null) app.lock.setupDate = today
                    if (intent.getBooleanExtra("lock", false)) app.lock.lock(de.kronhardt.vorsatz.lock.LockReason.FALLBACK)
                    pending.resultData = "blocked ${apps.size}"
                } finally { pending.finish() }
            }
            return
        }
        val drafts = when (preset) {
            "m4" -> listOf(
                TaskDraft(title = "E2E_Seminar", needsPlanning = false, estimateMin = 45, deadline = today.plusDays(1), repeat = RepeatKind.NONE),
                TaskDraft(title = "E2E_Ink", needsPlanning = false, estimateMin = 15, deadline = today.plusDays(2), repeat = RepeatKind.NONE),
                TaskDraft(title = "E2E_Landlord", needsPlanning = false, estimateMin = 15, repeat = RepeatKind.NONE),
            )
            // realistic tasks for README screenshots (tools/e2e/screenshots.py)
            "demo" -> listOf(
                TaskDraft(title = "Write seminar feedback", needsPlanning = false, estimateMin = 60, deadline = today.plusDays(3), repeat = RepeatKind.NONE),
                TaskDraft(title = "Tax return 2025", needsPlanning = true, deadline = today.plusDays(20), repeat = RepeatKind.NONE),
                TaskDraft(title = "Reply to landlord", needsPlanning = false, estimateMin = 15, repeat = RepeatKind.NONE),
                TaskDraft(title = "Water the plants", needsPlanning = false, estimateMin = 10, repeat = RepeatKind.AFTER, afterDays = 3),
                TaskDraft(title = "Order printer ink", needsPlanning = false, estimateMin = 5, deadline = today.plusDays(5), repeat = RepeatKind.NONE),
                TaskDraft(title = "Prepare lecture slides", needsPlanning = true, deadline = today.plusDays(9), repeat = RepeatKind.NONE),
            )
            // the same, in German (the German social preview, screenshots.py with SHOT_LANG=de)
            "demo-de" -> listOf(
                TaskDraft(title = "Seminar-Feedback schreiben", needsPlanning = false, estimateMin = 60, deadline = today.plusDays(3), repeat = RepeatKind.NONE),
                TaskDraft(title = "Steuererklärung 2025", needsPlanning = true, deadline = today.plusDays(20), repeat = RepeatKind.NONE),
                TaskDraft(title = "Vermieter antworten", needsPlanning = false, estimateMin = 15, repeat = RepeatKind.NONE),
                TaskDraft(title = "Pflanzen gießen", needsPlanning = false, estimateMin = 10, repeat = RepeatKind.AFTER, afterDays = 3),
                TaskDraft(title = "Druckertinte bestellen", needsPlanning = false, estimateMin = 5, deadline = today.plusDays(5), repeat = RepeatKind.NONE),
                TaskDraft(title = "Vorlesungsfolien vorbereiten", needsPlanning = true, deadline = today.plusDays(9), repeat = RepeatKind.NONE),
            )
            else -> emptyList()
        }
        val pending = goAsync()
        app.appScope.launch {
            try {
                drafts.forEach { app.tasks.save(it, editId = null) }
                Log.i("VorsatzSeed", "seeded ${drafts.size} tasks")
                pending.resultData = "seeded ${drafts.size}"
            } finally {
                pending.finish()
            }
        }
    }
}
