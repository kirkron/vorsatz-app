package de.kronhardt.vorsatz.capture

/**
 * Turns shared text into a task title + notes (FR-TSK-4, D-52). Pure, unit-tested.
 *
 * The shared **text** wins: some apps put the share-sheet title (e.g. "Teilen über") into EXTRA_SUBJECT,
 * so the subject becomes the title only when the text is empty or nothing but links (e.g. an article
 * shared with its headline as subject). Otherwise a meaningful subject goes into the notes.
 */
object SharePrefill {
    const val TITLE_MAX = 80
    private val URL = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    data class Result(val title: String, val notes: String)

    fun of(subjectExtra: String?, textExtra: String?): Result {
        val subject = subjectExtra?.trim().orEmpty()
        val text = textExtra?.trim().orEmpty()
        val withoutLinks = URL.replace(text, " ").lines().map { it.trim() }.filter { it.isNotEmpty() }
        val hasLink = URL.containsMatchIn(text)

        val title: String
        val notesParts = mutableListOf<String>()
        if (withoutLinks.isNotEmpty()) {
            title = withoutLinks.first()
            if (subject.isNotEmpty() && !text.contains(subject)) notesParts += subject
            if (text.length > TITLE_MAX || text.lines().size > 1 || hasLink) notesParts += text
        } else {
            title = subject.ifEmpty { URL.find(text)?.value?.let(::shortLink).orEmpty() }
            if (text.isNotEmpty()) notesParts += text
        }
        return Result(title.take(TITLE_MAX).trim(), notesParts.joinToString("\n\n"))
    }

    /** "https://www.example.org/a/b?x" -> "example.org/a/b" as a readable fallback title. */
    internal fun shortLink(url: String): String =
        url.substringAfter("://").removePrefix("www.").substringBefore('?').substringBefore('#').trimEnd('/')
}
