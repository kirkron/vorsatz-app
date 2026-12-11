package de.kronhardt.vorsatz.engine

import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * D-114: how many suggestions a planning session starts with, learned from what got done on earlier planned days.
 *
 * Four is the default (D-114 has the reasoning: diary studies find about four planned tasks a day, of which only part
 * gets done). Once there are [MIN_DAYS] planned days with answers, the count and a minutes budget follow what the user
 * actually finished, per hour of free time, so a packed day gets fewer suggestions. Pure and unit-tested; the planning
 * screen states the result (disclosure, §5.5), and Settings turns it off.
 */
object Pace {
    const val DEFAULT = 4
    const val MIN = 2
    const val MAX = 7
    const val MIN_DAYS = 5
    const val WINDOW_DAYS = 14
    /** Headroom on the learned minutes: a plan should be a little more than a typical day, not less. */
    const val BUDGET_HEADROOM = 1.25
    const val MIN_BUDGET_MIN = 60L

    /**
     * One earlier planned day. [freeMin] = free time in the day window when it was planned; [planned] = blocks Vorsatz
     * wrote that day; [answered] = of those, the ones answered; [done] = Done (1) and Partly (0.5) among the answered;
     * [doneMin] = minutes of those (actual time if given, else the block length; Partly counts half).
     */
    data class Day(val freeMin: Int, val planned: Int, val answered: Int, val done: Double, val doneMin: Double, val date: java.time.LocalDate? = null)

    /** [count] suggestions at most, together at most [budgetMin] minutes; learned from [days] planned days. */
    data class Result(val count: Int, val budgetMin: Long, val days: Int)

    /**
     * The learned pace for a day with [freeToday] free minutes, or null (keep [DEFAULT]) without enough data.
     * Days count only if at least half their blocks got an answer; unanswered blocks are assumed to have gone like the
     * answered ones of the same day (they say nothing either way).
     */
    fun learn(days: List<Day>, freeToday: Int): Result? {
        val usable = usable(days)
        if (usable.size < MIN_DAYS || freeToday <= 0) return null
        val perHour = perHour(usable)
        val share = share(usable)
        val count = (ceil(perHour * freeToday / 60.0 - 1e-9).toInt() + 1).coerceIn(MIN, MAX)
        val budget = maxOf(MIN_BUDGET_MIN, (share * freeToday * BUDGET_HEADROOM).roundToLong())
        return Result(count, budget, usable.size)
    }

    /** The days the rule uses: the last [WINDOW_DAYS] with enough free time and at least half the blocks answered. */
    fun usable(days: List<Day>): List<Day> = days.filter { it.freeMin >= 60 && it.planned > 0 && it.answered * 2 >= it.planned }.takeLast(WINDOW_DAYS)
    /** Done, counting unanswered blocks like the answered ones of the same day. */
    fun doneEst(d: Day): Double = d.done * d.planned / d.answered
    fun doneMinEst(d: Day): Double = d.doneMin * d.planned / d.answered
    /** Median tasks done per free hour of [usable] days. */
    fun perHour(usable: List<Day>): Double = median(usable.map { doneEst(it) / (it.freeMin / 60.0) })
    /** Median share of free time that went into done tasks. */
    fun share(usable: List<Day>): Double = median(usable.map { doneMinEst(it) / it.freeMin })

    private fun median(xs: List<Double>): Double {
        val s = xs.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }
}
