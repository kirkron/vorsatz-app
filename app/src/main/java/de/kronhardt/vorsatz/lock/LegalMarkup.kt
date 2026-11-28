package de.kronhardt.vorsatz.lock

/**
 * A tiny line-based markup for the legal pages (D-77), so impressum and privacy policy read as structured documents
 * while their text stays in string resources (EN + DE). One block per line:
 *
 * - `# text`  heading
 * - `• text`  bullet
 * - `> text`  note (muted box)
 * - `! text`  info card line; consecutive lines form one card, the first is its title
 * - `@ text`  contact card line; consecutive lines form one card, the first is its title
 * - `~ text`  footer (version / "Stand")
 * - anything else: a paragraph; blank lines are ignored
 */
object LegalMarkup {
    sealed interface Block
    data class Heading(val text: String) : Block
    data class Paragraph(val text: String) : Block
    data class Bullet(val text: String) : Block
    data class Note(val text: String) : Block
    data class Info(val lines: List<String>) : Block
    data class Contact(val lines: List<String>) : Block
    data class Footer(val text: String) : Block

    fun parse(text: String): List<Block> {
        val out = mutableListOf<Block>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val body = line.drop(1).trim()
            val prev = out.lastOrNull()
            when (line[0]) {
                '#' -> out += Heading(body)
                '•' -> out += Bullet(body)
                '>' -> out += Note(body)
                '~' -> out += Footer(body)
                '!' -> if (prev is Info) out[out.lastIndex] = Info(prev.lines + body) else out += Info(listOf(body))
                '@' -> if (prev is Contact) out[out.lastIndex] = Contact(prev.lines + body) else out += Contact(listOf(body))
                else -> out += Paragraph(line)
            }
        }
        return out
    }
}
