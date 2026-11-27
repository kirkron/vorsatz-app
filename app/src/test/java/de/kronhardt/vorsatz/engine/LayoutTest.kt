package de.kronhardt.vorsatz.engine

import de.kronhardt.vorsatz.engine.Layout.Card
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Drag snapping (D-32), suggestions making room (D-41), side-by-side layout (D-40). */
class LayoutTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val day = LocalDate.of(2026, 11, 27)
    private fun at(hhmm: String): Instant = LocalDateTime.of(day, LocalTime.parse(hhmm)).atZone(zone).toInstant()
    private fun hm(i: Instant) = i.atZone(zone).toLocalTime().toString()
    private fun iv(a: String, b: String) = Interval(at(a), at(b))
    private val window = iv("08:00", "22:00")

    // ---------- drag snapping ----------
    @Test fun dropOnFreeTimeStaysSnappedToFiveMinutes() =
        assertEquals("10:15", hm(Layout.nearestFree(30, at("10:13"), emptyList(), window, 5)!!))

    @Test fun dropIntoAnEventSnapsToNearestFreeStart() {
        // lecture 09:00–10:30; a 15-min block dropped at 09:20 -> nearest valid start is 08:40 (ends 08:55, 5 min buffer)
        assertEquals("08:40", hm(Layout.nearestFree(15, at("09:20"), listOf(iv("09:00", "10:30")), window, 5)!!))
        // dropped at 10:10 -> after the lecture: 10:35
        assertEquals("10:35", hm(Layout.nearestFree(15, at("10:10"), listOf(iv("09:00", "10:30")), window, 5)!!))
    }

    @Test fun dropWithNoRoomSpringsBack() =
        assertNull(Layout.nearestFree(30, at("12:00"), listOf(iv("08:00", "22:00")), window, 5))

    @Test fun dropNeverLeavesTheWindow() =
        assertEquals("21:30", hm(Layout.nearestFree(30, at("21:50"), emptyList(), window, 5)!!))

    // ---------- suggestions make room (D-41) ----------
    private val visual = 40L

    @Test fun droppingOntoAnotherSuggestionSwaps() {
        val cards = listOf(Card(1, at("08:00"), 15), Card(2, at("10:00"), 30))
        val r = Layout.drop(cards, draggedId = 1, want = at("10:00"), fixed = emptyList(), window = window, bufferMin = 5, visualMinMin = visual)!!
        assertEquals(listOf("1@10:00", "2@08:00"), r.map { "${it.id}@${hm(it.start)}" })
    }

    @Test fun displacedSuggestionGoesToNearestFreeWhenSwapDoesNotFit() {
        // card 2 (60 min) can't go to card 1's old 08:00 slot because an event starts at 08:30
        val fixed = listOf(iv("08:30", "09:30"))
        val cards = listOf(Card(1, at("08:00"), 15), Card(2, at("11:00"), 60))
        val r = Layout.drop(cards, 1, at("11:00"), fixed, window, 5, visual)!!
        assertEquals("11:00", hm(r[0].start))
        // card 2 must clear card 1's footprint 11:00–11:40 + 5 buffer -> nearest to its old 11:00 is 11:45
        assertEquals("11:45", hm(r[1].start))
    }

    @Test fun eventsAndAddedBlocksNeverMove() {
        val fixed = listOf(iv("10:00", "11:00"))                            // an event or an added block
        val cards = listOf(Card(1, at("08:00"), 30))
        val r = Layout.drop(cards, 1, at("10:15"), fixed, window, 5, visual)!!
        // snapped around the fixed block: 09:25–09:55 is nearer to 10:15 than 11:05
        assertEquals("09:25", hm(r.single().start))
    }

    @Test fun dropIsRefusedWhenADisplacedSuggestionHasNowhereToGo() {
        val small = Interval(at("08:00"), at("09:40"))
        val cards = listOf(Card(1, at("08:00"), 15), Card(2, at("08:50"), 15))
        // card 1 -> 08:30 (footprint 08:30–09:10). Card 2 can't swap to 08:00 (40 min + buffer runs past 08:30)
        // and can't go after 09:15 (window ends 09:40) -> refused, nothing moves
        assertNull(Layout.drop(cards, 1, at("08:30"), emptyList(), small, 5, visual))
    }

    @Test fun unaffectedSuggestionsStayPut() {
        val cards = listOf(Card(1, at("08:00"), 15), Card(2, at("12:00"), 15), Card(3, at("16:00"), 15))
        val r = Layout.drop(cards, 1, at("09:00"), emptyList(), window, 5, visual)!!
        assertEquals(listOf("09:00", "12:00", "16:00"), r.map { hm(it.start) })
    }

    // ---------- side by side (D-40) ----------
    @Test fun twoOverlappingShareTwoColumns() =
        assertEquals(listOf(Layout.Lane(0, 2), Layout.Lane(1, 2)), Layout.lanes(listOf(iv("09:00", "10:00"), iv("09:30", "10:30"))))

    @Test fun threeOverlappingFromTheSameCalendar() =
        assertEquals(listOf(Layout.Lane(0, 3), Layout.Lane(1, 3), Layout.Lane(2, 3)),
            Layout.lanes(listOf(iv("09:00", "11:00"), iv("09:30", "10:30"), iv("10:00", "10:45"))))

    @Test fun chainedOverlapsFormOneClusterButReuseColumns() {
        // A overlaps B, B overlaps C, A doesn't overlap C -> C reuses A's column; cluster has 2 columns
        val r = Layout.lanes(listOf(iv("09:00", "10:00"), iv("09:30", "11:00"), iv("10:30", "11:30")))
        assertEquals(listOf(Layout.Lane(0, 2), Layout.Lane(1, 2), Layout.Lane(0, 2)), r)
    }

    @Test fun touchingEntriesKeepFullWidth() =
        assertEquals(listOf(Layout.Lane(0, 1), Layout.Lane(0, 1)), Layout.lanes(listOf(iv("09:00", "10:00"), iv("10:00", "11:00"))))

    @Test fun separateClustersAreIndependent() {
        val r = Layout.lanes(listOf(iv("09:00", "10:00"), iv("09:30", "10:30"), iv("14:00", "15:00")))
        assertEquals(Layout.Lane(0, 1), r[2])
    }
}
