package de.kronhardt.vorsatz.lock

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Why a lock engaged (FR-LCK-1). FALLBACK = no alarm that morning (FR-TRG-3), which allows postponing (FR-TRG-4). */
enum class LockReason { ALARM, FALLBACK }

/** The lock states of FR-LCK-1. Every non-unlocked state belongs to one local [day]. */
sealed interface LockState {
    data object Unlocked : LockState
    data class Locked(val reason: LockReason, val since: Instant, val day: LocalDate) : LockState
    data class Postponed(val reason: LockReason, val until: Instant, val day: LocalDate) : LockState
    data class TempUnlocked(val reason: LockReason, val until: Instant, val day: LocalDate) : LockState
}

/**
 * The lock state machine (FR-LCK-1, -5, -6, FR-TRG-4). Pure and unit-tested. Time-limited states are resolved
 * lazily: [effective] turns an expired postpone or emergency window back into a lock, and a lock from an earlier
 * day into Unlocked (the next day's trigger locks again, M6).
 */
object LockMachine {

    fun effective(s: LockState, now: Instant, zone: ZoneId): LockState {
        val today = now.atZone(zone).toLocalDate()
        return when (s) {
            LockState.Unlocked -> s
            is LockState.Locked -> if (s.day.isBefore(today)) LockState.Unlocked else s
            is LockState.Postponed -> when {
                s.day.isBefore(today) -> LockState.Unlocked
                !now.isBefore(s.until) -> LockState.Locked(s.reason, s.until, s.day)
                else -> s
            }
            is LockState.TempUnlocked -> when {
                s.day.isBefore(today) -> LockState.Unlocked
                !now.isBefore(s.until) -> LockState.Locked(s.reason, s.until, s.day)
                else -> s
            }
        }
    }

    /** Whether blocked apps are blocked right now. */
    fun isBlocking(s: LockState, now: Instant, zone: ZoneId): Boolean = effective(s, now, zone) is LockState.Locked

    /** Engage a lock for today. An existing lock, postpone or emergency window of today is kept as it is. */
    fun lock(s: LockState, reason: LockReason, now: Instant, zone: ZoneId): LockState =
        when (val e = effective(s, now, zone)) {
            LockState.Unlocked -> LockState.Locked(reason, now, now.atZone(zone).toLocalDate())
            else -> e
        }

    /** Emergency access (FR-LCK-5): always available and unlimited; a running window restarts from now. */
    fun emergency(s: LockState, minutes: Long, now: Instant, zone: ZoneId): LockState? = when (val e = effective(s, now, zone)) {
        is LockState.Locked -> LockState.TempUnlocked(e.reason, now.plus(Duration.ofMinutes(minutes)), e.day)
        is LockState.TempUnlocked -> e.copy(until = now.plus(Duration.ofMinutes(minutes)))
        else -> null
    }

    /** Postponing (FR-TRG-4): only for a fallback lock, and only before the latest time. */
    fun canPostpone(s: LockState, now: Instant, latest: Instant, zone: ZoneId): Boolean {
        val e = effective(s, now, zone)
        return e is LockState.Locked && e.reason == LockReason.FALLBACK && now.isBefore(latest)
    }

    fun postpone(s: LockState, minutes: Long, now: Instant, latest: Instant, zone: ZoneId): LockState? {
        if (!canPostpone(s, now, latest, zone)) return null
        val e = effective(s, now, zone) as LockState.Locked
        return LockState.Postponed(e.reason, minOf(now.plus(Duration.ofMinutes(minutes)), latest), e.day)
    }

    /**
     * A completed session for [day] releases that day's lock (FR-LCK-6). Planning tomorrow in the evening doesn't
     * release today's lock.
     */
    fun sessionComplete(s: LockState, day: LocalDate): LockState = when (s) {
        LockState.Unlocked -> s
        is LockState.Locked -> if (day == s.day) LockState.Unlocked else s
        is LockState.Postponed -> if (day == s.day) LockState.Unlocked else s
        is LockState.TempUnlocked -> if (day == s.day) LockState.Unlocked else s
    }

    // ---- persistence: one line, stable across versions ----

    fun encode(s: LockState): String = when (s) {
        LockState.Unlocked -> "U"
        is LockState.Locked -> "L|${s.reason}|${s.since.toEpochMilli()}|${s.day}"
        is LockState.Postponed -> "P|${s.reason}|${s.until.toEpochMilli()}|${s.day}"
        is LockState.TempUnlocked -> "T|${s.reason}|${s.until.toEpochMilli()}|${s.day}"
    }

    fun decode(v: String?): LockState = runCatching {
        if (v == null || v == "U") return LockState.Unlocked
        val p = v.split('|')
        val reason = LockReason.valueOf(p[1]); val at = Instant.ofEpochMilli(p[2].toLong()); val day = LocalDate.parse(p[3])
        when (p[0]) {
            "L" -> LockState.Locked(reason, at, day)
            "P" -> LockState.Postponed(reason, at, day)
            "T" -> LockState.TempUnlocked(reason, at, day)
            else -> LockState.Unlocked
        }
    }.getOrDefault(LockState.Unlocked)
}
