package de.kronhardt.vorsatz.monitor

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import de.kronhardt.vorsatz.MainActivity
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.VorsatzApp
import de.kronhardt.vorsatz.calendar.EventWriter
import de.kronhardt.vorsatz.data.BlockOutcome
import de.kronhardt.vorsatz.data.PlannedBlockEntity
import de.kronhardt.vorsatz.data.VorsatzDatabase
import de.kronhardt.vorsatz.tasks.TaskRepository
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Silent check-ins after planned blocks (FR-MON-1/2, M7): an alarm at the end of every written block; before asking,
 * the block is reconciled with the calendar (§7.3: deleted → no check-in, moved → ask at the new end).
 */
class CheckIns(private val context: Context, private val db: VorsatzDatabase, private val tasks: TaskRepository, private val writer: EventWriter) {
    private val dao get() = db.planning()
    private val alarms: AlarmManager get() = context.getSystemService(AlarmManager::class.java)

    fun schedule(b: PlannedBlockEntity) {
        val pi = dueIntent(b.id)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, b.end.toEpochMilli(), pi)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, b.end.toEpochMilli(), pi)
    }

    fun cancel(blockId: Long) {
        alarms.cancel(dueIntent(blockId))
        NotificationManagerCompat.from(context).cancel(notificationId(blockId))
    }

    /** After boot or an update: re-arm open check-ins; ones that ended while the phone was off are asked now. */
    suspend fun rescheduleAll() {
        val now = Instant.now()
        dao.unanswered(now.minus(Duration.ofHours(CheckInRules.EXPIRE_HOURS))).forEach { b -> if (b.end.isAfter(now)) schedule(b) else due(b.id) }
    }

    /** The block's end time has come. */
    suspend fun due(blockId: Long) {
        val b = dao.block(blockId) ?: return
        if (!b.scheduled || b.outcome != BlockOutcome.NONE) return
        val e = writer.lookup(listOf(b.eventId))[b.eventId]
        if (e == null || e.deleted) { dao.updateBlock(b.copy(scheduled = false)); return }       // deleted in the calendar
        if (e.start != b.start || e.end != b.end) {
            val moved = b.copy(start = e.start, end = e.end, day = e.start.atZone(ZoneId.systemDefault()).toLocalDate())
            dao.updateBlock(moved)
            if (e.end.isAfter(Instant.now())) { schedule(moved); return }
        }
        if (Instant.now().isAfter(b.end.plus(Duration.ofHours(CheckInRules.EXPIRE_HOURS)))) return
        show(b)
    }

    private fun show(b: PlannedBlockEntity) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            // silent: low importance, no sound, no vibration (FR-MON-1, D-23)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.channel_checkins), NotificationManager.IMPORTANCE_LOW))
        }
        val planning = b.kind == "PLAN"
        fun answer(o: BlockOutcome) = PendingIntent.getBroadcast(
            context, (b.id * 10 + o.ordinal).toInt(),
            Intent(context, CheckInReceiver::class.java).setAction(ACTION_ANSWER).putExtra(EXTRA_BLOCK, b.id).putExtra(EXTRA_OUTCOME, o.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // a planning block's "Done" opens the breakdown (FR-TSK-3), so it goes to the app
        val doneAction = if (planning) PendingIntent.getActivity(
            context, (b.id * 10 + 9).toInt(),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_BREAKDOWN_BLOCK, b.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        ) else answer(BlockOutcome.DONE)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.checkin_title, b.title))
            .setSilent(true)
            .setTimeoutAfter(Duration.ofHours(CheckInRules.EXPIRE_HOURS).toMillis())
            .addAction(0, context.getString(R.string.outcome_done), doneAction)
            .addAction(0, context.getString(R.string.outcome_partly), answer(BlockOutcome.PARTIAL))
            .addAction(0, context.getString(R.string.outcome_not_done), answer(BlockOutcome.NOT_DONE))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(notificationId(b.id), n) }
    }

    /**
     * Records an answer (or a changed one) and applies its effect on the task (FR-MON-2). Returns the effects, so a
     * UI can open the breakdown (FR-TSK-3). [actualMin] = optional "took about" minutes.
     */
    suspend fun answer(blockId: Long, outcome: BlockOutcome, actualMin: Int? = null): List<TaskEffect> {
        val b = dao.block(blockId) ?: return emptyList()
        NotificationManagerCompat.from(context).cancel(notificationId(blockId))
        val effects = CheckInRules.effects(b.outcome, outcome, planning = b.kind == "PLAN")
        for (e in effects) when (e) {
            TaskEffect.COMPLETE -> runCatching { tasks.complete(b.taskId, actualMin ?: b.actualMin) }
            TaskEffect.REOPEN -> tasks.reopen(b.taskId)
            TaskEffect.CARRY_OVER -> tasks.carry(b.taskId, +1)
            TaskEffect.UNCARRY -> tasks.carry(b.taskId, -1)
            TaskEffect.BREAKDOWN -> {}           // the UI opens the breakdown tunnel
        }
        // D-108: Partly marks the task as partly done (also from the notification); taking it back removes the mark
        if (outcome == BlockOutcome.PARTIAL) tasks.markPartly(b.taskId, b.day)
        else if (b.outcome == BlockOutcome.PARTIAL && outcome != BlockOutcome.DONE && tasks.get(b.taskId)?.partlyDoneOn == b.day) tasks.markPartly(b.taskId, null)
        dao.updateBlock(b.copy(outcome = outcome, outcomeAt = if (outcome == BlockOutcome.NONE) null else Instant.now(), actualMin = actualMin ?: b.actualMin))
        return effects
    }

    suspend fun setActual(blockId: Long, minutes: Int?) {
        val b = dao.block(blockId) ?: return
        dao.updateBlock(b.copy(actualMin = minutes))
        if (b.outcome == BlockOutcome.DONE) runCatching { tasks.setLastActual(b.taskId, minutes) }   // recurring: FR-TSK-9
    }

    /** D-96: "compared to the plan?" as approximate minutes of the block. */
    suspend fun setTiming(blockId: Long, timing: Timing) {
        val b = dao.block(blockId) ?: return
        NotificationManagerCompat.from(context).cancel(notificationId(blockId))
        setActual(blockId, timing.minutes(Duration.between(b.start, b.end).toMinutes().toInt()))
    }

    /**
     * D-96: after Done or Partly in the notification, the same notification asks the second question
     * [Shorter] [About right] [Longer]. Unanswered, the block counts as planned (as before).
     */
    suspend fun askTiming(blockId: Long) {
        val b = dao.block(blockId) ?: return
        if (b.kind == "PLAN" || b.outcome != BlockOutcome.DONE) return      // D-112: Partly asks what's left instead
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        fun timing(t: Timing) = PendingIntent.getBroadcast(
            context, (b.id * 10 + 5 + t.ordinal).toInt(),
            Intent(context, CheckInReceiver::class.java).setAction(ACTION_TIMING).putExtra(EXTRA_BLOCK, b.id).putExtra(EXTRA_TIMING, t.name),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.checkin_timing_title, b.title))
            .setSilent(true)
            .setTimeoutAfter(Duration.ofHours(CheckInRules.EXPIRE_HOURS).toMillis())
            .addAction(0, context.getString(R.string.timing_shorter), timing(Timing.SHORTER))
            .addAction(0, context.getString(R.string.timing_as_planned), timing(Timing.AS_PLANNED))
            .addAction(0, context.getString(R.string.timing_longer), timing(Timing.LONGER))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(notificationId(b.id), n) }
    }

    /**
     * D-112: after "Partly" in the notification, the same notification asks "How much is left?":
     * [15 min] [As much again] (the block's length) [Other…] (opens the app with the full question).
     */
    suspend fun askLeft(blockId: Long) {
        val b = dao.block(blockId) ?: return
        if (b.kind == "PLAN" || b.outcome != BlockOutcome.PARTIAL) return
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val blockMin = Duration.between(b.start, b.end).toMinutes().toInt().coerceAtLeast(5)
        fun left(min: Int, slot: Int) = PendingIntent.getBroadcast(
            context, (b.id * 10 + 8 - slot).toInt(),
            Intent(context, CheckInReceiver::class.java).setAction(ACTION_LEFT).putExtra(EXTRA_BLOCK, b.id).putExtra(EXTRA_MINUTES, min),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val other = PendingIntent.getActivity(
            context, (b.id * 10 + 4).toInt(),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_LEFT_BLOCK, b.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.left_title, b.title))
            .setSilent(true)
            .setTimeoutAfter(Duration.ofHours(CheckInRules.EXPIRE_HOURS).toMillis())
            .addAction(0, de.kronhardt.vorsatz.tasks.TaskFormat.duration(context, 15), left(15, 0))
            .addAction(0, context.getString(R.string.left_as_much_again), left(blockMin, 1))
            .addAction(0, context.getString(R.string.left_other), other)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(notificationId(b.id), n) }
    }

    /** D-112: an answer to "How much is left?" from the notification. */
    suspend fun setLeft(blockId: Long, minutes: Int) {
        val b = dao.block(blockId) ?: return
        NotificationManagerCompat.from(context).cancel(notificationId(blockId))
        tasks.setLeft(b.taskId, minutes)
    }

    private fun dueIntent(blockId: Long) = PendingIntent.getBroadcast(
        context, blockId.toInt(),
        Intent(context, CheckInReceiver::class.java).setAction(ACTION_DUE).putExtra(EXTRA_BLOCK, blockId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val CHANNEL = "checkins"
        const val ACTION_DUE = "de.kronhardt.vorsatz.CHECKIN_DUE"
        const val ACTION_ANSWER = "de.kronhardt.vorsatz.CHECKIN_ANSWER"
        const val ACTION_TIMING = "de.kronhardt.vorsatz.CHECKIN_TIMING"
        const val EXTRA_TIMING = "timing"
        const val ACTION_LEFT = "de.kronhardt.vorsatz.CHECKIN_LEFT"
        const val EXTRA_MINUTES = "minutes"
        const val EXTRA_BLOCK = "block"
        const val EXTRA_OUTCOME = "outcome"
        fun notificationId(blockId: Long) = 10_000 + blockId.toInt()
    }
}

/** Check-in alarm and the notification's answers (not exported: only our own PendingIntents reach it). */
class CheckInReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as VorsatzApp
        val id = intent.getLongExtra(CheckIns.EXTRA_BLOCK, -1).takeIf { it > 0 } ?: return
        val pending = goAsync()
        app.appScope.launch {
            try {
                when (intent.action) {
                    CheckIns.ACTION_DUE -> app.checkIns.due(id)
                    CheckIns.ACTION_ANSWER -> intent.getStringExtra(CheckIns.EXTRA_OUTCOME)
                        ?.let { runCatching { BlockOutcome.valueOf(it) }.getOrNull() }
                        ?.let { o ->
                            app.checkIns.answer(id, o)
                            // D-112: Done asks "compared to the plan?", Partly "How much is left?", Not done nothing
                            if (o == BlockOutcome.DONE) app.checkIns.askTiming(id) else if (o == BlockOutcome.PARTIAL) app.checkIns.askLeft(id)
                        }
                    CheckIns.ACTION_LEFT -> intent.getIntExtra(CheckIns.EXTRA_MINUTES, -1).takeIf { it > 0 }?.let { app.checkIns.setLeft(id, it) }
                    CheckIns.ACTION_TIMING -> intent.getStringExtra(CheckIns.EXTRA_TIMING)
                        ?.let { runCatching { Timing.valueOf(it) }.getOrNull() }
                        ?.let { app.checkIns.setTiming(id, it) }
                }
            } finally { pending.finish() }
        }
    }
}

/** The calibration factor and the "not now" memory (FR-MON-3). Applied only after the user accepts. */
class Calibration(context: Context, private val db: VorsatzDatabase) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val applied: Double get() = prefs.getFloat(K_APPLIED, 1f).toDouble()

    data class Offer(val ratio: Double, val samples: Int)

    suspend fun offer(): Offer? {
        val samples = samples()
        val r = CheckInRules.ratio(samples)
        val declined = prefs.getInt(K_DECLINED, -1).takeIf { it >= 0 }
        return if (CheckInRules.shouldOffer(r, applied, samples.size, declined)) Offer(r!!, samples.size) else null
    }

    /** What calibration learns from: Done blocks with an estimate, and one-off tasks done without a block (D-107). */
    suspend fun samples(): List<CheckInRules.Sample> {
        return db.planning().answeredWithEstimate().map {
            CheckInRules.Sample(it.estimateMin!!, it.actualMin ?: Duration.between(it.start, it.end).toMinutes().toInt())
        } + db.tasks().doneWithActual().map { CheckInRules.Sample(it.estimateMin!!, it.actualMin!!) }   // D-107
    }

    fun accept(o: Offer) { prefs.edit().putFloat(K_APPLIED, o.ratio.toFloat()).apply() }
    fun decline(o: Offer) { prefs.edit().putInt(K_DECLINED, o.samples).apply() }
    fun reset() { prefs.edit().remove(K_APPLIED).remove(K_DECLINED).apply() }

    private companion object {
        const val K_APPLIED = "calibration"
        const val K_DECLINED = "calibration_declined_at"
    }
}

/** D-114: the learned number of suggestions (on by default; Settings turns it off), from earlier planned days. */
class Pacing(context: Context, private val db: VorsatzDatabase) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var enabled: Boolean
        get() = prefs.getBoolean(K_ON, true)
        set(v) { prefs.edit().putBoolean(K_ON, v).apply() }

    suspend fun learn(day: java.time.LocalDate, freeToday: Int): de.kronhardt.vorsatz.engine.Pace.Result? {
        if (!enabled) return null
        return de.kronhardt.vorsatz.engine.Pace.learn(days(day), freeToday)
    }

    /** D-115: today's free time, if a planning session for today recorded it. */
    suspend fun freeToday(day: java.time.LocalDate): Int? = db.planning().freeMinutes(day, day.plusDays(1)).firstOrNull()?.freeMin

    /** Earlier planned days (before [day], last 28 days), oldest first. */
    suspend fun days(day: java.time.LocalDate): List<de.kronhardt.vorsatz.engine.Pace.Day> {
        val from = day.minusDays(28)
        val free = db.planning().freeMinutes(from, day)
        val blocks = db.planning().scheduledFrom(from).filter { it.day < day }.groupBy { it.day }
        val days = free.sortedBy { it.forDate }.map { f ->
            val bs = blocks[f.forDate].orEmpty()
            fun len(b: de.kronhardt.vorsatz.data.PlannedBlockEntity) = (b.actualMin ?: Duration.between(b.start, b.end).toMinutes().toInt()).toDouble()
            de.kronhardt.vorsatz.engine.Pace.Day(
                freeMin = f.freeMin, planned = bs.size, answered = bs.count { it.outcome != BlockOutcome.NONE },
                done = bs.sumOf { when (it.outcome) { BlockOutcome.DONE -> 1.0; BlockOutcome.PARTIAL -> 0.5; else -> 0.0 } },
                doneMin = bs.sumOf { when (it.outcome) { BlockOutcome.DONE -> len(it); BlockOutcome.PARTIAL -> len(it) / 2; else -> 0.0 } },
                date = f.forDate,
            )
        }
        return days
    }

    private companion object { const val K_ON = "pace_learning" }
}
