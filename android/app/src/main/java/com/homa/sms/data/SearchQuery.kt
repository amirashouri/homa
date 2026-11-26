package com.homa.sms.data

/**
 * Builds the SQL `LIKE` pattern used by conversation search.
 *
 * `%`, `_` and `\` in the user's query are escaped so a search for "50%" or
 * "a_b" matches literally. An empty query becomes `%` (match everything).
 * The DAO queries pair this with `ESCAPE '\'`.
 */
object SearchQuery {

    fun likePattern(raw: String): String {
        val query = raw.trim()
        if (query.isEmpty()) return "%"
        return "%${escape(query)}%"
    }

    /** Null for a blank query so callers can skip LIKE/EXISTS work entirely. */
    fun likePatternOrNull(raw: String): String? =
        raw.trim().takeIf { it.isNotEmpty() }?.let { "%${escape(it)}%" }

    private fun escape(query: String): String = query
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")
}
