package com.homa.sms.ui.common

enum class LinkKind { URL, EMAIL, PHONE }

/** A clickable span found in a message body. [end] is exclusive. */
data class MessageLink(
    val kind: LinkKind,
    val text: String,
    val start: Int,
    val end: Int,
)

/**
 * Finds URLs, email addresses and phone numbers in message text. Overlaps are
 * resolved in that priority order so a phone number inside a URL is not split.
 */
object MessageLinks {

    private val urlRegex = Regex(
        """(?i)\b(?:https?://|www\.)[^\s<>"']+""",
    )
    private val emailRegex = Regex(
        """(?i)\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}\b""",
    )
    private val phoneRegex = Regex(
        """(?<!\d)(?:\+?\d[\d()\s-]{5,}\d)(?!\d)""",
    )

    fun find(body: String): List<MessageLink> {
        if (body.isBlank()) return emptyList()
        // Cheap bail-out for ordinary Persian text; regex work is only needed
        // when a URL, email or phone number could exist.
        if (body.none { it.isDigit() || it == '@' || it == 'h' || it == 'H' || it == 'w' || it == 'W' }) {
            return emptyList()
        }

        val candidates = buildList {
            urlRegex.findAll(body).forEach { match ->
                val url = match.value.trimEnd('.', ',', '!', '?', ';', ':', ')', ']', '}')
                if (url.length > 3) {
                    add(
                        MessageLink(
                            kind = LinkKind.URL,
                            text = url,
                            start = match.range.first,
                            end = match.range.first + url.length,
                        )
                    )
                }
            }
            emailRegex.findAll(body).forEach { match ->
                add(
                    MessageLink(
                        kind = LinkKind.EMAIL,
                        text = match.value,
                        start = match.range.first,
                        end = match.range.last + 1,
                    )
                )
            }
            phoneRegex.findAll(body).forEach { match ->
                if (match.value.count(Char::isDigit) >= 7) {
                    add(
                        MessageLink(
                            kind = LinkKind.PHONE,
                            text = match.value,
                            start = match.range.first,
                            end = match.range.last + 1,
                        )
                    )
                }
            }
        }

        val result = mutableListOf<MessageLink>()
        var lastEnd = 0
        candidates
            .sortedWith(compareBy({ it.start }, { priority(it.kind) }))
            .forEach { candidate ->
                if (candidate.start >= lastEnd) {
                    result += candidate
                    lastEnd = candidate.end
                }
            }
        return result
    }

    private fun priority(kind: LinkKind): Int = when (kind) {
        LinkKind.URL -> 0
        LinkKind.EMAIL -> 1
        LinkKind.PHONE -> 2
    }
}
