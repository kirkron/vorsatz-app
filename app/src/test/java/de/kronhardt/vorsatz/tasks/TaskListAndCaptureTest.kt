package de.kronhardt.vorsatz.tasks

import de.kronhardt.vorsatz.capture.SharePrefill
import de.kronhardt.vorsatz.data.RecurrenceKind
import de.kronhardt.vorsatz.data.TaskEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TaskListAndCaptureTest {
    private val today = LocalDate.of(2026, 11, 27)
    private var n = 0L
    private fun task(title: String, f: TaskEntity.() -> TaskEntity = { this }) =
        TaskEntity(id = ++n, title = title, createdAt = Instant.ofEpochSecond(n)).f()

    @Test fun groupsDuePlanningOther() {
        val g = TaskGroups.of(listOf(
            task("deadline soon") { copy(deadline = today.plusDays(3)) },
            task("deadline later") { copy(deadline = today.plusDays(20)) },
            task("needs planning") { copy(needsPlanning = true) },
            task("dog bowls due") { copy(recurrenceKind = RecurrenceKind.AFTER_COMPLETION, intervalDays = 3, nextDueDate = today) },
            task("dog bowls next") { copy(recurrenceKind = RecurrenceKind.AFTER_COMPLETION, intervalDays = 3, nextDueDate = today.plusDays(3)) },
            task("early via lead") { copy(recurrenceKind = RecurrenceKind.AFTER_COMPLETION, intervalDays = 3, nextDueDate = today.plusDays(1), leadDays = 1) },
        ), today)
        assertEquals(listOf("dog bowls due", "early via lead", "deadline soon"), g.due.map { it.title })
        assertEquals(listOf("needs planning"), g.planning.map { it.title })
        assertEquals(listOf("dog bowls next", "deadline later"), g.other.map { it.title })
    }

    @Test fun adaptationCodecRoundTrip() {
        val r = Adaptation.Result(
            listOf(Adaptation.Change.EstimateRaised(15, 20), Adaptation.Change.LeadRaised(1)),
            listOf(Adaptation.Reason.TookLonger(2, 3), Adaptation.Reason.Late(3, 4)),
            Adaptation.TaskFacts(Recurrence.None, null, 0, null, null),
        )
        val decoded = AdaptationCodec.decode(AdaptationCodec.encode(today, r))
        assertNotNull(decoded)
        val (on, back) = decoded!!
        assertEquals(today, on)
        assertEquals(r.changes, back.changes)
        assertEquals(r.reasons, back.reasons)
    }

    // --- sharing (FR-TSK-4, D-52) ---
    private fun share(subject: String?, text: String?) = SharePrefill.of(subject, text)

    @Test fun shortSharedTextBecomesTitle() {
        val r = share(null, "  Look into bike repair shops ")
        assertEquals("Look into bike repair shops", r.title); assertEquals("", r.notes)
    }

    @Test fun shareSheetTitleInSubjectDoesNotWin() {
        // the bug reported on the nubia: subject "Teilen über", the real content is in the text
        val r = share("Teilen über", "Zahnarzttermin verschieben")
        assertEquals("Zahnarzttermin verschieben", r.title)
        assertEquals("Teilen über", r.notes)
    }

    @Test fun longOrMultilineTextGoesToNotes() {
        val text = "Recipe for lentil soup\n200 g lentils\n1 onion"
        val r = share(null, text)
        assertEquals("Recipe for lentil soup", r.title); assertEquals(text, r.notes)
    }

    @Test fun linkWithHeadlineSubjectUsesSubject() {
        val r = share("Sleep and ADHD – a review", "https://example.org/a")
        assertEquals("Sleep and ADHD – a review", r.title); assertEquals("https://example.org/a", r.notes)
    }

    @Test fun bareLinkGetsReadableTitleAndKeepsLink() {
        val r = share(null, "https://www.example.org/articles/sleep?utm=x")
        assertEquals("example.org/articles/sleep", r.title)
        assertEquals("https://www.example.org/articles/sleep?utm=x", r.notes)
    }

    @Test fun textWithLinkKeepsLinkInNotes() {
        val r = share(null, "Read this before Friday https://example.org/x")
        assertEquals("Read this before Friday", r.title)
        assertEquals("Read this before Friday https://example.org/x", r.notes)
    }

    @Test fun imageOnlyShareHasEmptyTitle() {
        val r = share(null, null)
        assertEquals("", r.title); assertEquals("", r.notes)
    }

    @Test fun titleIsCappedAt80() = assertTrue(share(null, "x".repeat(200)).title.length == 80)
}
