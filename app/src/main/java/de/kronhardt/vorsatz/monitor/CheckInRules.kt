package de.kronhardt.vorsatz.monitor

import de.kronhardt.vorsatz.data.BlockOutcome

/** What an answer to a check-in does to the task (FR-MON-2, FR-TSK-3). */
enum class TaskEffect { COMPLETE, REOPEN, CARRY_OVER, UNCARRY, BREAKDOWN }

/**
 * Check-in rules (FR-MON-1…3), pure and unit-tested. Every answer can be changed later (FR-PLN-2), so an effect is
 * computed from the previous answer to the new one: whatever the old answer did is reverted first.
 */
/**
 * D-96: the second check-in question, "compared to the plan?". Stored as approximate actual minutes, so the global
 * calibration (FR-MON-3) and recurring-task adaptation (FR-TSK-9) learn from it without exact times.
 */
enum class Timing(val factor: Double) {
    SHORTER(0.75), AS_PLANNED(1.0), LONGER(1.5);

    /** Approximate actual minutes for a block of [plannedMin], in 5-minute steps, at least 5. */
    fun minutes(plannedMin: Int): Int = maxOf(5, (Math.round(plannedMin * factor / 5.0) * 5).toInt())

    companion object {
        /** Which answer [actualMin] stands for (also for exact minutes from older versions); null = not answered. */
        fun of(plannedMin: Int, actualMin: Int?): Timing? = when {
            actualMin == null || plannedMin <= 0 -> null
            actualMin < plannedMin * 0.9 -> SHORTER
            actualMin > plannedMin * 1.1 -> LONGER
            else -> AS_PLANNED
        }
    }
}

object CheckInRules {

    /**
     * Effects of changing a block's answer from [before] to [after]. [planning] = a "Plan: …" block, whose Done
     * leads to the breakdown instead of completing the task (FR-TSK-3).
     */
    fun effects(before: BlockOutcome, after: BlockOutcome, planning: Boolean): List<TaskEffect> {
        if (before == after) return emptyList()
        val out = mutableListOf<TaskEffect>()
        // undo the old answer
        when (before) {
            BlockOutcome.DONE -> if (!planning) out += TaskEffect.REOPEN
            BlockOutcome.PARTIAL, BlockOutcome.NOT_DONE -> out += TaskEffect.UNCARRY
            BlockOutcome.NONE -> {}
        }
        // apply the new one
        when (after) {
            BlockOutcome.DONE -> out += if (planning) TaskEffect.BREAKDOWN else TaskEffect.COMPLETE
            BlockOutcome.PARTIAL, BlockOutcome.NOT_DONE -> out += TaskEffect.CARRY_OVER
            BlockOutcome.NONE -> {}
        }
        // changing between Partly and Not done keeps the one carry-over
        if (TaskEffect.UNCARRY in out && TaskEffect.CARRY_OVER in out) { out -= TaskEffect.UNCARRY; out -= TaskEffect.CARRY_OVER }
        return out
    }

    /** One data point for calibration: what was estimated, and what it took (actual minutes or the block length). */
    data class Sample(val estimateMin: Int, val tookMin: Int)

    /**
     * FR-MON-3: after at least [MIN_SAMPLES] answered blocks, the median ratio of actual to estimated time. Null with
     * fewer samples. Only Done/Partly answers with a known estimate count.
     */
    fun ratio(samples: List<Sample>): Double? {
        val r = samples.filter { it.estimateMin > 0 && it.tookMin > 0 }.map { it.tookMin.toDouble() / it.estimateMin }.sorted()
        if (r.size < MIN_SAMPLES) return null
        return if (r.size % 2 == 1) r[r.size / 2] else (r[r.size / 2 - 1] + r[r.size / 2]) / 2
    }

    /**
     * Whether to offer the ratio: it differs from what is applied by at least 10 %, and the user hasn't declined at
     * this amount of data already (asked again only after [MIN_SAMPLES] more samples, never nagging).
     */
    fun shouldOffer(ratio: Double?, applied: Double, samples: Int, declinedAtSamples: Int?): Boolean {
        if (ratio == null) return false
        if (kotlin.math.abs(ratio - applied) < 0.1) return false
        return declinedAtSamples == null || samples >= declinedAtSamples + MIN_SAMPLES
    }

    /** "your 30 min tends to be 40 min": the example uses 30 min, rounded to 5. */
    fun example(ratio: Double): Pair<Int, Int> = 30 to (Math.round(30 * ratio / 5.0) * 5).toInt()

    const val MIN_SAMPLES = 10

    /** Check-ins auto-expire after 12 h (FR-MON-1); unanswered ones show in the next Yesterday card. */
    const val EXPIRE_HOURS = 12L
}
