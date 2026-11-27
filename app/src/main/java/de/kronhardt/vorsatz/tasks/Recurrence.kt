package de.kronhardt.vorsatz.tasks

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Task recurrence (FR-TSK-2, D-17). Pure Kotlin, unit-tested.
 * - [Fixed]: a schedule, stored as a small subset of iCal RRULE.
 * - [AfterCompletion]: due N days after the task was actually done, so missed repetitions never pile up.
 */
sealed interface Recurrence {
    data object None : Recurrence
    data class AfterCompletion(val days: Int) : Recurrence {
        init { require(days in 1..365) }
    }
    data class Fixed(val rule: FixedRule) : Recurrence
}

/** The schedules offered by the task tunnel (FR-TSK-7 step "how often?"). */
sealed interface FixedRule {
    data object Daily : FixedRule
    data object Weekdays : FixedRule
    data class Weekly(val day: DayOfWeek) : FixedRule
    data class EveryTwoWeeks(val day: DayOfWeek) : FixedRule
    data class Monthly(val dayOfMonth: Int) : FixedRule {
        init { require(dayOfMonth in 1..31) }
    }

    fun toRRule(): String = when (this) {
        Daily -> "FREQ=DAILY"
        Weekdays -> "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
        is Weekly -> "FREQ=WEEKLY;BYDAY=${day.code()}"
        is EveryTwoWeeks -> "FREQ=WEEKLY;INTERVAL=2;BYDAY=${day.code()}"
        is Monthly -> "FREQ=MONTHLY;BYMONTHDAY=$dayOfMonth"
    }

    companion object {
        /** Parses only the subset produced by [toRRule]; anything else is rejected (returns null). */
        fun fromRRule(rrule: String): FixedRule? {
            val parts = rrule.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            val byDay = parts["BYDAY"]
            return when (parts["FREQ"]) {
                "DAILY" -> Daily.takeIf { parts.keys == setOf("FREQ") }
                "WEEKLY" -> when {
                    byDay == "MO,TU,WE,TH,FR" && parts["INTERVAL"] == null -> Weekdays
                    byDay != null && !byDay.contains(',') -> dayFromCode(byDay)?.let { d ->
                        when (parts["INTERVAL"]) { null, "1" -> Weekly(d); "2" -> EveryTwoWeeks(d); else -> null }
                    }
                    else -> null
                }
                "MONTHLY" -> parts["BYMONTHDAY"]?.toIntOrNull()?.takeIf { it in 1..31 }?.let { Monthly(it) }
                else -> null
            }
        }

        private val CODES = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
        private fun DayOfWeek.code() = CODES[value - 1]
        private fun dayFromCode(c: String) = CODES.indexOf(c).takeIf { it >= 0 }?.let { DayOfWeek.of(it + 1) }
    }
}

object Schedule {

    /** First due date of a new recurring task created on [today]. */
    fun firstDue(r: Recurrence, today: LocalDate): LocalDate? = when (r) {
        Recurrence.None -> null
        is Recurrence.AfterCompletion -> today                // due right away; then N days after each completion
        is Recurrence.Fixed -> firstOnOrAfter(r.rule, today, anchor = today)
    }

    /**
     * Next due date after completing an occurrence that was due on [due] on [completedOn].
     * AfterCompletion: completedOn + N (D-17). Fixed: the first scheduled date strictly after both
     * [due] and [completedOn], so a late completion skips missed dates instead of stacking them.
     */
    fun nextDue(r: Recurrence, due: LocalDate, completedOn: LocalDate): LocalDate? = when (r) {
        Recurrence.None -> null
        is Recurrence.AfterCompletion -> completedOn.plusDays(r.days.toLong())
        is Recurrence.Fixed -> firstOnOrAfter(r.rule, maxOf(due, completedOn).plusDays(1), anchor = due)
    }

    /** First date ≥ [from] matching [rule]. [anchor] fixes the week parity for EveryTwoWeeks. */
    fun firstOnOrAfter(rule: FixedRule, from: LocalDate, anchor: LocalDate): LocalDate = when (rule) {
        FixedRule.Daily -> from
        FixedRule.Weekdays -> generateSequence(from) { it.plusDays(1) }.first { it.dayOfWeek.value <= 5 }
        is FixedRule.Weekly -> from.with(TemporalAdjusters.nextOrSame(rule.day))
        is FixedRule.EveryTwoWeeks -> {
            val first = anchor.with(TemporalAdjusters.nextOrSame(rule.day))
            if (!from.isAfter(first)) first
            else first.plusWeeks(((ChronoUnit.DAYS.between(first, from) + 13) / 14) * 2)
        }
        is FixedRule.Monthly -> {
            val thisMonth = from.withDayOfMonth(minOf(rule.dayOfMonth, from.lengthOfMonth()))
            if (!thisMonth.isBefore(from)) thisMonth
            else from.plusMonths(1).let { it.withDayOfMonth(minOf(rule.dayOfMonth, it.lengthOfMonth())) }
        }
    }
}
