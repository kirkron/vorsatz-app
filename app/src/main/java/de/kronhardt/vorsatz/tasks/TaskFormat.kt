package de.kronhardt.vorsatz.tasks

import android.content.Context
import de.kronhardt.vorsatz.R
import de.kronhardt.vorsatz.data.TaskEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Localized text for task data. Plain functions on Context so ViewModels' events and composables share them. */
object TaskFormat {

    fun duration(c: Context, min: Int): String {
        val r = c.resources
        return when {
            min < 60 -> r.getQuantityString(R.plurals.minutes, min, min)
            min % 60 == 0 -> r.getQuantityString(R.plurals.hours, min / 60, min / 60)
            else -> c.getString(R.string.hours_minutes, min / 60, min % 60)
        }
    }

    /** "today", "tomorrow", "in 3 days", "2 days ago"; beyond two weeks the short date. */
    fun relative(c: Context, date: LocalDate, today: LocalDate): String {
        val d = ChronoUnit.DAYS.between(today, date).toInt()
        val r = c.resources
        return when {
            d == 0 -> c.getString(R.string.rel_today)
            d == 1 -> c.getString(R.string.rel_tomorrow)
            d == -1 -> c.getString(R.string.rel_yesterday)
            d in 2..14 -> r.getQuantityString(R.plurals.rel_in_days, d, d)
            d in -14..-2 -> r.getQuantityString(R.plurals.rel_days_ago, -d, -d)
            else -> date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
        }
    }

    fun fullDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))

    fun weekday(day: java.time.DayOfWeek): String = day.getDisplayName(TextStyle.FULL, Locale.getDefault())

    fun fixedRule(c: Context, rule: FixedRule): String = when (rule) {
        FixedRule.Daily -> c.getString(R.string.repeat_daily)
        FixedRule.Weekdays -> c.getString(R.string.repeat_weekdays)
        is FixedRule.Weekly -> c.getString(R.string.repeat_weekly, weekday(rule.day))
        is FixedRule.EveryTwoWeeks -> c.getString(R.string.repeat_biweekly, weekday(rule.day))
        is FixedRule.Monthly -> c.getString(R.string.repeat_monthly, rule.dayOfMonth)
    }

    fun recurrence(c: Context, r: Recurrence): String = when (r) {
        Recurrence.None -> c.getString(R.string.repeat_none)
        is Recurrence.Fixed -> fixedRule(c, r.rule)
        is Recurrence.AfterCompletion -> c.resources.getQuantityString(R.plurals.repeat_after, r.days, r.days)
    }

    /** The grey line under a task in the list (FR-TSK-8; mirrors the prototype's taskMeta). */
    fun meta(c: Context, t: TaskEntity, today: LocalDate): String = buildList {
        add(when {
            t.needsPlanning -> c.getString(R.string.meta_needs_planning)
            t.estimateMin != null -> duration(c, t.estimateMin)
            else -> c.getString(R.string.meta_no_estimate)
        })
        t.deadline?.let { add(c.getString(R.string.meta_due, relative(c, it, today))) }
        val rec = t.recurrence()
        if (rec != Recurrence.None) {
            add(recurrence(c, rec).replaceFirstChar { it.lowercase(Locale.getDefault()) })
            t.nextDueDate?.let { add(c.getString(R.string.meta_next, relative(c, it, today))) }
            if (t.leadDays > 0) add(c.getString(R.string.meta_early, c.resources.getQuantityString(R.plurals.days, t.leadDays, t.leadDays)))
        }
        if (t.carriedOverCount > 0) add(c.getString(R.string.meta_carried))
    }.joinToString(" · ")

    /** Card line 2 (D-68): how long · when ("30 min · due tomorrow", "Done until Tue"). */
    fun whenLine(c: Context, t: TaskEntity, today: LocalDate): String = buildList {
        add(when {
            t.needsPlanning -> c.getString(R.string.meta_plan_block)
            t.leftMin != null -> c.getString(R.string.left_meta, duration(c, t.leftMin))     // D-108
            t.estimateMin != null -> duration(c, t.estimateMin)
            else -> c.getString(R.string.meta_no_estimate)
        })
        when {
            TaskList.resting(t, today) -> add(c.getString(R.string.meta_done_until, relative(c, t.nextDueDate!!, today)))
            t.deadline != null -> add(c.getString(R.string.meta_due, relative(c, t.deadline, today)))
            t.recurrence() != Recurrence.None && t.nextDueDate != null -> add(c.getString(R.string.meta_due, relative(c, t.nextDueDate, today)))
        }
    }.joinToString(" · ")

    /** Card line 3 as tags with an optional icon (D-68): needs planning (hierarchy icon), repeat rule (repeat icon), … */
    fun tags(c: Context, t: TaskEntity, today: LocalDate = LocalDate.now()): List<Pair<Int?, String>> = buildList {
        // D-108: partly done, with the day ("Partly done yesterday")
        t.partlyDoneOn?.let { add(R.drawable.ic_partly to c.getString(R.string.partly_on, relative(c, it, today).replaceFirstChar { ch -> ch.lowercase(Locale.getDefault()) }).replaceFirstChar { ch -> ch.uppercase(Locale.getDefault()) }) }
        if (t.needsPlanning) add(R.drawable.ic_account_tree to c.getString(R.string.meta_needs_planning).replaceFirstChar { it.uppercase() })
        val rec = t.recurrence()
        if (rec != Recurrence.None) add(R.drawable.ic_repeat to recurrence(c, rec))
        if (t.leadDays > 0) add(null to c.getString(R.string.meta_early, c.resources.getQuantityString(R.plurals.days, t.leadDays, t.leadDays)))
        if (t.carriedOverCount > 0 && t.partlyDoneOn == null) add(null to c.getString(R.string.meta_carried))   // D-108: says it already
        Helps.lines(c, t).forEach { add(null to it) }                                                             // D-122
    }

    /** Card line 3 (D-68): the task's types as tags (needs planning, repeat rule, carried over, early). */
    fun tagLine(c: Context, t: TaskEntity): String = buildList {
        if (t.needsPlanning) add(c.getString(R.string.meta_needs_planning))
        val rec = t.recurrence()
        if (rec != Recurrence.None) add(recurrence(c, rec))
        if (t.leadDays > 0) add(c.getString(R.string.meta_early, c.resources.getQuantityString(R.plurals.days, t.leadDays, t.leadDays)))
        if (t.carriedOverCount > 0) add(c.getString(R.string.meta_carried))
    }.joinToString(" · ").replaceFirstChar { it.uppercase() }

    fun adaptationChanges(c: Context, r: Adaptation.Result): String = joinAnd(c, r.changes.map {
        when (it) {
            is Adaptation.Change.EstimateRaised -> c.getString(R.string.adapt_estimate, it.to, it.from)
            is Adaptation.Change.LeadRaised -> c.resources.getQuantityString(R.plurals.adapt_lead, it.to, it.to)
            is Adaptation.Change.LeadLowered -> if (it.to == 0) c.getString(R.string.adapt_lead_none) else c.resources.getQuantityString(R.plurals.adapt_lead, it.to, it.to)
            is Adaptation.Change.IntervalRaised -> c.resources.getQuantityString(R.plurals.adapt_interval, it.to, it.to)
        }
    })

    fun adaptationReasons(c: Context, r: Adaptation.Result): String = joinAnd(c, r.reasons.map {
        when (it) {
            is Adaptation.Reason.TookLonger -> c.getString(R.string.adapt_reason_longer, it.count, it.of)
            is Adaptation.Reason.Late -> c.getString(R.string.adapt_reason_late, it.count, it.of)
            Adaptation.Reason.OnTimeStreak -> c.getString(R.string.adapt_reason_on_time)
        }
    })

    private fun joinAnd(c: Context, parts: List<String>): String = when (parts.size) {
        0 -> ""
        1 -> parts[0]
        else -> parts.dropLast(1).joinToString(", ") + " " + c.getString(R.string.list_and) + " " + parts.last()
    }
}
