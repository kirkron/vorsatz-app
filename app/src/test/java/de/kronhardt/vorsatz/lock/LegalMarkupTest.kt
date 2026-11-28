package de.kronhardt.vorsatz.lock

import de.kronhardt.vorsatz.lock.LegalMarkup.Bullet
import de.kronhardt.vorsatz.lock.LegalMarkup.Contact
import de.kronhardt.vorsatz.lock.LegalMarkup.Footer
import de.kronhardt.vorsatz.lock.LegalMarkup.Heading
import de.kronhardt.vorsatz.lock.LegalMarkup.Info
import de.kronhardt.vorsatz.lock.LegalMarkup.Note
import de.kronhardt.vorsatz.lock.LegalMarkup.Paragraph
import org.junit.Assert.assertEquals
import org.junit.Test

class LegalMarkupTest {
    @Test fun parsesAllBlockKindsAndGroupsCards() {
        val text = "@ Name\n @ Street 1\n@ mail@x.de\n\n! In short\n! No server.\n# 1. Who\nPlain text.\n• one\n• two\n> note\n~ Version: Nov"
        assertEquals(
            listOf(
                Contact(listOf("Name", "Street 1", "mail@x.de")), Info(listOf("In short", "No server.")), Heading("1. Who"),
                Paragraph("Plain text."), Bullet("one"), Bullet("two"), Note("note"), Footer("Version: Nov"),
            ),
            LegalMarkup.parse(text),
        )
    }

    @Test fun separatedCardsStaySeparate() =
        assertEquals(2, LegalMarkup.parse("! a\n# h\n! b").count { it is Info })
}
