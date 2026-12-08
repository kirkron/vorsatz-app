package de.kronhardt.vorsatz.insights

import de.kronhardt.vorsatz.engine.Pace
import de.kronhardt.vorsatz.monitor.CheckInRules
import java.time.LocalTime

/**
 * D-115: what Vorsatz uses to plan, for the statistics screen. Pure and unit-tested; every number here is an input
 * or a result of a rule that already exists (D-114, FR-MON-3, FR-TSK-9, FR-PLN-13, §8.5). Nothing is a score.
 */
data class Insights(
    val pace: PaceView,
    val estimates: EstimateView,
    val recurring: List<RecurringView>,
    val evening: EveningView,
    val lower: List<LowerView>,
)

/** D-114: one dot per used day, the learned rates, and today's free time if planned already. */
data class PaceView(
    val enabled: Boolean,
    val points: List<Point>,
    /** Tasks per free hour, and share of free time done; null with fewer than [Pace.MIN_DAYS] days. */
    val perHour: Double?,
    val share: Double?,
    val todayFreeMin: Int?,
    val today: Pace.Result?,
) {
    /** One day: free hours, tasks done, minutes done (unanswered blocks counted like the answered ones). */
    data class Point(val freeH: Double, val done: Double, val doneMin: Double)
    val daysNeeded: Int get() = (Pace.MIN_DAYS - points.size).coerceAtLeast(0)
}

/** FR-MON-3: how often things took about ½×, ¾×, 1×, … the estimate. */
data class EstimateView(val bins: List<Int>, val samples: Int, val median: Double?, val applied: Double) {
    val samplesNeeded: Int get() = (CheckInRules.MIN_SAMPLES - samples).coerceAtLeast(0)
}

/** FR-TSK-9: a recurring task, its last occurrences, and how its settings differ from what was set. */
data class RecurringView(val title: String, val marks: List<Mark>, val changes: List<Change>) {
    enum class Mark { ON_TIME, LATE, LONGER, LATE_AND_LONGER }
    sealed interface Change {
        data class Estimate(val from: Int, val to: Int) : Change
        data class Interval(val from: Int, val to: Int) : Change
        data class Lead(val days: Int) : Change
    }
}

/** FR-PLN-13: when evening planning started lately, and the reminder time it gives. */
data class EveningView(val starts: List<LocalTime>, val reminder: LocalTime, val learned: Boolean)

/** §8.5: a task that ranks lower, and why. */
data class LowerView(val title: String, val notToday: Int, val withoutBlock: Int)

object InsightsRules {
    /** Bin edges for taken ÷ estimated: < 0.75, 0.75–1, 1–1.25, 1.25–1.5, 1.5–2, ≥ 2. */
    val EDGES = listOf(0.75, 1.0, 1.25, 1.5, 2.0)

    fun bins(samples: List<CheckInRules.Sample>): List<Int> {
        val out = IntArray(EDGES.size + 1)
        samples.filter { it.estimateMin > 0 && it.tookMin > 0 }.forEach { s ->
            val r = s.tookMin.toDouble() / s.estimateMin
            out[EDGES.indexOfFirst { r < it - 1e-9 }.let { if (it < 0) EDGES.size else it }]++
        }
        return out.toList()
    }

    fun pace(enabled: Boolean, days: List<Pace.Day>, todayFreeMin: Int?): PaceView {
        val used = Pace.usable(days)
        val enough = used.size >= Pace.MIN_DAYS
        return PaceView(
            enabled = enabled,
            points = used.map { PaceView.Point(it.freeMin / 60.0, Pace.doneEst(it), Pace.doneMinEst(it)) },
            perHour = if (enough) Pace.perHour(used) else null,
            share = if (enough) Pace.share(used) else null,
            todayFreeMin = todayFreeMin,
            today = todayFreeMin?.let { Pace.learn(days, it) },
        )
    }

    /** [planned] / [actual] in minutes per occurrence, oldest first; the last 4 are shown. */
    fun marks(occ: List<Triple<Int, Int?, Int?>>): List<RecurringView.Mark> = occ.takeLast(4).map { (late, planned, actual) ->
        val longer = planned != null && actual != null && actual > planned * 1.1
        when {
            late >= 1 && longer -> RecurringView.Mark.LATE_AND_LONGER
            late >= 1 -> RecurringView.Mark.LATE
            longer -> RecurringView.Mark.LONGER
            else -> RecurringView.Mark.ON_TIME
        }
    }

    fun changes(estimate: Int?, baselineEstimate: Int?, interval: Int?, baselineInterval: Int?, leadDays: Int): List<RecurringView.Change> = buildList {
        if (estimate != null && baselineEstimate != null && estimate != baselineEstimate) add(RecurringView.Change.Estimate(baselineEstimate, estimate))
        if (interval != null && baselineInterval != null && interval != baselineInterval) add(RecurringView.Change.Interval(baselineInterval, interval))
        if (leadDays > 0) add(RecurringView.Change.Lead(leadDays))
    }
}
