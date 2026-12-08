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
        if (preset == "pace") {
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
                            mode = de.kronhardt.vorsatz.data.SessionMode.NORMAL, freeMin = 840))
                        repeat(4) { i ->
                            val s = d.atTime(9 + 2 * i, 0).atZone(zone).toInstant()
                            db.insertBlock(de.kronhardt.vorsatz.data.PlannedBlockEntity(taskId = ids[i], sessionId = null, kind = "FULL", calendarId = 0,
                                eventId = -(ago * 10 + i), title = "old", day = d, start = s, end = s.plusSeconds(1800), scheduled = true,
                                outcome = if (i == 0) de.kronhardt.vorsatz.data.BlockOutcome.DONE else de.kronhardt.vorsatz.data.BlockOutcome.NOT_DONE))
                        }
                    }
                    pending.resultData = "pace seeded"
                } catch (t: Throwable) {
                    pending.resultData = "failed: $t"
                } finally { pending.finish() }
            }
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
