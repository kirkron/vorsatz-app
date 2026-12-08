package de.kronhardt.vorsatz.planning

import de.kronhardt.vorsatz.calendar.EventInstance
import de.kronhardt.vorsatz.calendar.EventState
import de.kronhardt.vorsatz.data.PlannedBlockEntity
import de.kronhardt.vorsatz.data.TaskEntity
import de.kronhardt.vorsatz.engine.BlockKind
import de.kronhardt.vorsatz.engine.EngineConfig
import de.kronhardt.vorsatz.engine.Interval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** M4: event format (§7.3), snapshot diff (FR-PLN-6), reconciler (§7.3), today-step rules (FR-PLN-4, D-33). */
class PlanningTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val day = LocalDate.of(2026, 11, 27)
    private fun at(hhmm: String): Instant = LocalDateTime.of(day, LocalTime.parse(hhmm)).atZone(zone).toInstant()
    private fun hm(i: Instant) = i.atZone(zone).toLocalTime().toString()
    private fun task(id: Long, est: Int? = 30, deadlineIn: Long? = null, plan: Boolean = false) =
        TaskEntity(id = id, title = "t$id", estimateMin = est, needsPlanning = plan, deadline = deadlineIn?.let { day.plusDays(it) },
            createdAt = day.minusDays(id).atStartOfDay().toInstant(ZoneOffset.UTC))
    private fun ctx(busy: List<Interval> = emptyList(), tasks: List<TaskEntity>, window: Interval? = Interval(at("08:00"), at("22:00"))) =
        PlanContext(day, window, busy, tasks, emptySet(), EngineConfig())

    // ---------- event format ----------
    @Test fun titles() {
        assertEquals("Clean bowls", BlockFormat.title("Clean bowls", BlockKind.FULL, "Plan: "))
        assertEquals("Planen: Steuer", BlockFormat.title("Steuer", BlockKind.PLAN, "Planen: "))
    }

    @Test fun descriptionStartsWithMarker() {
        assertEquals("[Vorsatz]", BlockFormat.description("  "))
        assertEquals("[Vorsatz]\nbring the receipts", BlockFormat.description("bring the receipts\n"))
    }

    // ---------- snapshot diff ----------
    private fun inst(id: Long, from: String, to: String, title: String = "e$id") =
        EventInstance("k$id", id, 1, title, at(from), at(to), false, false, false, 0)

    @Test fun snapshotDiffSeesAddMoveRenameDelete() {
        val base = listOf(inst(1, "09:00", "10:00"), inst(2, "12:00", "13:00"))
        val snap = SnapshotDiff.of(base)
        assertFalse(SnapshotDiff.changed(snap, base.reversed()))
        assertTrue(SnapshotDiff.changed(snap, base + inst(3, "15:00", "15:30")))
        assertTrue(SnapshotDiff.changed(snap, listOf(inst(1, "09:00", "10:00"), inst(2, "12:30", "13:30"))))
        assertTrue(SnapshotDiff.changed(snap, listOf(inst(1, "09:00", "10:00"), inst(2, "12:00", "13:00", "renamed"))))
        assertTrue(SnapshotDiff.changed(snap, base.take(1)))
    }

    // ---------- reconciler ----------
    private fun block(id: Long, eventId: Long, from: String, to: String) =
        PlannedBlockEntity(id = id, taskId = 1, sessionId = 1, kind = "FULL", calendarId = 1, eventId = eventId, title = "b", day = day, start = at(from), end = at(to))

    @Test fun reconcilerUnschedulesDeletedAndFollowsMovedEvents() {
        val blocks = listOf(block(1, 10, "09:00", "09:30"), block(2, 11, "10:00", "10:30"), block(3, 12, "11:00", "11:30"), block(4, 13, "12:00", "12:30"))
        val now = mapOf(
            10L to EventState(10, at("09:00"), at("09:30"), false),               // unchanged
            11L to EventState(11, at("10:00"), at("10:30"), true),                // deleted (flag)
            // 12 missing entirely                                                 // deleted (row gone)
            13L to EventState(13, at("16:00"), at("16:45"), false),               // moved and longer
        )
        val r = Reconciler.reconcile(blocks, now, zone).associateBy { it.id }
        assertEquals(setOf(2L, 3L, 4L), r.keys)
        assertFalse(r.getValue(2).scheduled); assertFalse(r.getValue(3).scheduled)
        assertTrue(r.getValue(4).scheduled); assertEquals("16:00", hm(r.getValue(4).start)); assertEquals("16:45", hm(r.getValue(4).end))
    }

    // ---------- today step ----------
    @Test fun acceptRejectAndUndoableSetAside() {
        val c = ctx(tasks = listOf(task(1, deadlineIn = 1), task(2, deadlineIn = 2)))
        val p0 = PlanOps.initial(c)
        assertEquals(listOf(1L, 2L), p0.proposals.map { it.taskId })
        val p1 = PlanOps.accept(p0, p0.proposals[0].id)!!
        assertEquals(listOf(1L), p1.accepted.map { it.taskId })
        val p2 = PlanOps.reject(p1, p1.proposals[0].id)!!
        assertEquals(listOf(2L), p2.setAside); assertTrue(p2.proposals.isEmpty())
        val p3 = PlanOps.bringBack(c, p2, 2)!!
        assertTrue(p3.setAside.isEmpty()); assertEquals(listOf(2L), p3.proposals.map { it.taskId })
    }

    @Test fun moreSkipsTasksInPlayAndSetAside() {
        val tasks = (1L..6L).map { task(it, est = 15) }
        val c = ctx(tasks = tasks)
        val p0 = PlanOps.initial(c)                                       // 4 suggestions
        val p1 = PlanOps.reject(p0, p0.proposals[0].id)!!
        val p2 = PlanOps.more(c, p1)!!
        val new = p2.proposals.last().taskId
        assertTrue(new !in p1.taskIdsInPlay && new !in p1.setAside)
        val p3 = PlanOps.more(c, p2)!!
        assertNull(PlanOps.more(c, p3))                                   // all six used or set aside
    }

    // D-110: "Suggestion" puts the next one where the user is looking, if it fits there; otherwise where it goes anyway
    @Test fun moreSuggestionGoesIntoTheVisiblePart() {
        val c = ctx(tasks = listOf(task(1), task(2)))
        val p0 = PlanOps.initial(c).let { p -> p.copy(proposals = p.proposals.filter { it.taskId == 1L }) }
        val view = Interval(at("15:00"), at("17:00"))
        val p1 = PlanOps.more(c, p0, view)!!
        assertEquals(at("15:00"), p1.proposals.last().start)
        val tiny = Interval(at("15:00"), at("15:20"))                    // no card fits in 20 minutes
        assertEquals(PlanOps.more(c, p0)!!.proposals.last().start, PlanOps.more(c, p0, tiny)!!.proposals.last().start)
    }

    @Test fun nothingFitsWhenTheDayIsFull() {
        val c = ctx(busy = listOf(Interval(at("08:00"), at("22:00"))), tasks = listOf(task(1, deadlineIn = 1)))
        val p = PlanOps.initial(c)
        assertTrue(p.proposals.isEmpty()); assertEquals(listOf(1L), p.nofit)
        assertNull(PlanOps.minimal(c, 1))
    }

    // D-94: a long task without a deadline no longer goes missing silently
    @Test fun longTaskWithoutDeadlineIsReportedAndCanGetAShorterBlock() {
        val c = ctx(busy = listOf(Interval(at("10:00"), at("22:00"))), tasks = listOf(task(1, est = 120), task(2, est = 30)))
        val p = PlanOps.initial(c)                                        // 08:00–09:55 free (buffer): less than 2 h
        assertEquals(listOf(1L), p.nofit)
        assertEquals(listOf(2L), p.proposals.map { it.taskId })
        val free = PlanOps.longestFree(c, p)
        val shorter = PlanOps.placeShorter(c, p, 1)!!
        val block = shorter.accepted.single { it.taskId == 1L }
        assertTrue(block.durationMin in PlanOps.MIN_BLOCK_MIN..free && block.durationMin % 5 == 0L)
        assertTrue(1L !in shorter.nofit)
    }

    @Test fun noShorterBlockWithoutFreeTime() {
        val c = ctx(busy = listOf(Interval(at("08:00"), at("22:00"))), tasks = listOf(task(1, est = 120)))
        assertNull(PlanOps.placeShorter(c, PlanOps.initial(c), 1))
    }

    @Test fun minimalPlacesThePickedTaskAsAnAddedBlock() {
        val c = ctx(busy = listOf(Interval(at("08:00"), at("09:00"))), tasks = listOf(task(1), task(2, est = 20)))
        val p = PlanOps.minimal(c, 2)!!
        assertEquals("09:05", hm(p.accepted.single().start)); assertEquals(20L, p.accepted.single().durationMin)
        assertTrue(p.proposals.isEmpty())
    }

    @Test fun addedBlockResizeStopsBeforeTheNextAppointment() {
        val c = ctx(busy = listOf(Interval(at("10:00"), at("11:00"))), tasks = listOf(task(1, est = 30)))
        val p = PlanOps.accept(PlanOps.initial(c).let { it }, 1)!!          // 08:00–08:30
        assertEquals(115L, PlanOps.maxDuration(c, p, 1))                    // until 09:55 (buffer)
        assertEquals(115L, PlanOps.resizeAccepted(c, p, 1, 300).accepted.single().durationMin)
        assertEquals(10L, PlanOps.resizeAccepted(c, p, 1, 3).accepted.single().durationMin)
        assertEquals(45L, PlanOps.resizeAccepted(c, p, 1, 44).accepted.single().durationMin)   // 5-min steps
    }

    @Test fun movingAnAddedBlockSnapsAroundEventsAndSuggestions() {
        val c = ctx(busy = listOf(Interval(at("10:00"), at("11:00"))), tasks = listOf(task(1, est = 30, deadlineIn = 1), task(2, est = 15)))
        val p0 = PlanOps.initial(c)                                          // t1 08:00, t2 08:45 (card 40 min)
        val p1 = PlanOps.accept(p0, p0.proposals.first { it.taskId == 1L }.id)!!
        val moved = PlanOps.moveAccepted(c, p1, p1.accepted.single().id, at("10:20"))!!
        // nearest free start around the event: 11:05 (45 min away) beats 09:25 (55 min away)
        assertEquals("11:05", hm(moved.accepted.single().start))
        assertNotNull(moved.proposals.single())                              // not in the way: the suggestion stays
        assertEquals("08:45", hm(moved.proposals.single().start))
    }

    @Test fun movingAnAddedBlockOntoASuggestionMakesItSwap() {
        // D-84: suggestions make room for a moved block, first by taking the block's old place
        val c = ctx(tasks = listOf(task(1, est = 30, deadlineIn = 1), task(2, est = 15)))
        val p0 = PlanOps.initial(c)                                          // t1 08:00, t2 08:45 (card 08:45–09:25)
        val p1 = PlanOps.accept(p0, p0.proposals.first { it.taskId == 1L }.id)!!
        val moved = PlanOps.moveAccepted(c, p1, p1.accepted.single().id, at("08:45"))!!
        assertEquals("08:45", hm(moved.accepted.single().start))
        assertEquals("08:00", hm(moved.proposals.single().start))
    }

    @Test fun unacceptReturnsTheBlockAsASuggestion() {
        val c = ctx(tasks = listOf(task(1)))
        val p0 = PlanOps.initial(c)
        val p1 = PlanOps.accept(p0, p0.proposals.single().id)!!
        val p2 = PlanOps.unaccept(c, p1, p1.accepted.single().id)!!
        assertTrue(p2.accepted.isEmpty()); assertEquals(p0.proposals.single().start, p2.proposals.single().start)
    }

    @Test fun noWindowMeansNoSuggestions() {
        val c = ctx(tasks = listOf(task(1)), window = null)
        assertTrue(PlanOps.initial(c).proposals.isEmpty())
        assertNull(PlanOps.more(c, TodayPlan()))
    }

    // ---------- look-ahead quiz (D-72) ----------
    @Test fun quizAsksOnlyUnambiguousEventsAndChangesAfterAWrongAnswer() {
        val weekly = inst(1, "09:00", "10:00", "Team meeting")
        val days = listOf(
            1 to listOf(inst(2, "10:00", "11:00", "Dentist")),
            7 to listOf(weekly, inst(3, "12:00", "13:00", "Exam board")),
            14 to listOf(inst(4, "09:00", "10:00", "team meeting")),            // same title on two days: ambiguous
            28 to emptyList(),
        )
        val c = ForesightQuiz.candidates(days)
        assertEquals(setOf("Dentist" to 1, "Exam board" to 7), c.map { it.title to it.offsetDays }.toSet())
        val r = kotlin.random.Random(1)
        val first = ForesightQuiz.next(c, null, r)!!
        repeat(10) { assertTrue(ForesightQuiz.next(c, first, r)!!.key != first.key) }   // a different one after a wrong answer
        assertEquals(first, ForesightQuiz.next(listOf(first), first, r))                  // only one: ask it again
        assertNull(ForesightQuiz.next(emptyList(), null, r))
    }

    // ---------- committed blocks (D-73) ----------
    @Test fun committedBlocksAreEditableAndOnlyChangesAreWritten() {
        val committed = PlanItem(1, 9, BlockKind.FULL, at("10:00"), 30, false,
            PlanItem.Committed(blockId = 5, eventId = 50, title = "Report", origStart = at("10:00"), origDurationMin = 30))
        val c = ctx(tasks = listOf(task(1, est = 30, deadlineIn = 1)))
        val p0 = PlanOps.initial(c, listOf(committed))
        assertEquals(listOf(committed), p0.accepted)
        assertTrue(p0.proposals.none { it.interval.overlaps(committed.interval) })      // suggestions avoid it
        assertFalse(p0.hasWrites)
        val moved = PlanOps.moveAccepted(c, p0, 1, at("14:00"))!!
        assertEquals(listOf(1L), moved.changedBlocks.map { it.id }); assertTrue(moved.hasWrites)
        val back = PlanOps.moveAccepted(c, moved, 1, at("10:00"))!!
        assertFalse(back.hasWrites)                                                       // moved back: nothing to write
        val removed = PlanOps.unaccept(c, p0, 1)!!
        assertEquals(listOf(5L), removed.removed.map { it.committed!!.blockId }); assertTrue(removed.accepted.isEmpty())
        assertTrue(removed.hasWrites)
    }

    // ---------- whole-day planning and "too much" (D-74) ----------
    @Test fun blocksCanBeMovedIntoTheNightButSuggestionsStayInTheDayWindow() {
        val full = Interval(at("00:00"), day.plusDays(1).atStartOfDay(zone).toInstant())
        val c = ctx(tasks = listOf(task(1, est = 30))).copy(planWindow = full)
        val p0 = PlanOps.initial(c)
        assertTrue(!p0.proposals.single().start.isBefore(at("08:00")))
        val p1 = PlanOps.accept(p0, p0.proposals.single().id)!!
        assertEquals("23:00", hm(PlanOps.moveAccepted(c, p1, p1.accepted.single().id, at("23:00"))!!.accepted.single().start))
    }

    @Test fun tooFullBelowAnHourFree() {
        val c = ctx(busy = listOf(Interval(at("08:00"), at("20:30"))), tasks = listOf(task(1, est = 30)))
        // 20:35–22:00 free = 85 min
        assertEquals(85L, PlanOps.freeMinutes(c, TodayPlan()))
        assertFalse(PlanOps.tooFull(c, TodayPlan()))
        val block = PlanItem(1, 1, BlockKind.FULL, at("20:40"), 60, false)
        assertTrue(PlanOps.tooFull(c, TodayPlan(accepted = listOf(block))))
        assertFalse(PlanOps.tooFull(c.copy(window = null), TodayPlan(accepted = listOf(block))))   // nothing left to judge
    }
}
