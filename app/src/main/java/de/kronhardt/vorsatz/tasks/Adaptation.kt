package de.kronhardt.vorsatz.tasks

/**
 * Adaptive recurring tasks (FR-TSK-9, D-34). Pure Kotlin, unit-tested.
 * After ≥ 3 occurrences since the last adaptation, applied automatically (with notice + Undo in the UI).
 */
object Adaptation {

    data class OccurrenceFacts(val daysLate: Int, val plannedMin: Int?, val actualMin: Int?)

    data class TaskFacts(
        val recurrence: Recurrence,
        val estimateMin: Int?,
        val leadDays: Int,
        val baselineEstimateMin: Int?,
        val baselineIntervalDays: Int?,
    )

    sealed interface Change {
        data class EstimateRaised(val from: Int, val to: Int) : Change
        data class LeadRaised(val to: Int) : Change
        data class IntervalRaised(val to: Int) : Change
        data class LeadLowered(val to: Int) : Change
    }

    sealed interface Reason {
        data class TookLonger(val count: Int, val of: Int) : Reason
        data class Late(val count: Int, val of: Int) : Reason
        data object OnTimeStreak : Reason
    }

    data class Result(val changes: List<Change>, val reasons: List<Reason>, val updated: TaskFacts) {
        val adapted: Boolean get() = changes.isNotEmpty()
    }

    /**
     * [history]: all occurrences since the last adaptation, oldest first, including the one just completed.
     * Rules (FR-TSK-9 table):
     * - actual > planned + 10 % in ≥ 2 of the last 3 → estimate × 1.25 rounded up to 5 min, ≤ 2 × baseline
     * - ≥ 1 day late in ≥ 3 of the last 4 → lead +1 (≤ interval − 1; fixed: ≤ 6); at the limit: interval +1
     *   (after-completion only, ≤ 2 × baseline)
     * - on time in the last 4 → lead −1 (≥ 0). Estimate and interval are never lowered automatically.
     */
    fun evaluate(task: TaskFacts, history: List<OccurrenceFacts>): Result {
        val recent = history.takeLast(4)
        if (recent.size < 3) return Result(emptyList(), emptyList(), task)
        var t = task
        val changes = mutableListOf<Change>()
        val reasons = mutableListOf<Reason>()

        val last3 = recent.takeLast(3)
        val over = last3.count { it.actualMin != null && it.plannedMin != null && it.actualMin > it.plannedMin * 1.1 }
        val est = t.estimateMin
        val baseEst = t.baselineEstimateMin ?: est
        if (over >= 2 && est != null && baseEst != null) {
            val raised = minOf(baseEst * 2, ceil5(est * 1.25))
            if (raised > est) {
                changes += Change.EstimateRaised(est, raised); reasons += Reason.TookLonger(over, last3.size)
                t = t.copy(estimateMin = raised, baselineEstimateMin = baseEst)
            }
        }

        val late = recent.count { it.daysLate >= 1 }
        val maxLead = when (val r = t.recurrence) { is Recurrence.AfterCompletion -> r.days - 1; else -> 6 }
        if (late >= 3) {
            val r = t.recurrence
            val baseInterval = t.baselineIntervalDays ?: (r as? Recurrence.AfterCompletion)?.days
            when {
                t.leadDays < maxLead -> { t = t.copy(leadDays = t.leadDays + 1); changes += Change.LeadRaised(t.leadDays) }
                r is Recurrence.AfterCompletion && baseInterval != null && r.days < baseInterval * 2 -> {
                    t = t.copy(recurrence = Recurrence.AfterCompletion(r.days + 1), baselineIntervalDays = baseInterval)
                    changes += Change.IntervalRaised(r.days + 1)
                }
            }
            if (changes.any { it is Change.LeadRaised || it is Change.IntervalRaised }) reasons += Reason.Late(late, recent.size)
        } else if (recent.size >= 4 && recent.all { it.daysLate == 0 } && t.leadDays > 0) {
            t = t.copy(leadDays = t.leadDays - 1); changes += Change.LeadLowered(t.leadDays); reasons += Reason.OnTimeStreak
        }
        return Result(changes, reasons, t)
    }

    fun ceil5(x: Double): Int = (kotlin.math.ceil(x / 5.0) * 5).toInt()
}
