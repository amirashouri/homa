package com.homa.sms.data

import android.content.Context

/** Recent conversation searches, stored locally (no network, no sync). */
class SearchHistory(context: Context) {

    private val prefs = context.getSharedPreferences("homa_search", Context.MODE_PRIVATE)

    fun recent(): List<String> =
        prefs.getString(KEY, null)
            ?.split(SEPARATOR)
            ?.filter { it.isNotBlank() }
            .orEmpty()

    fun add(query: String): List<String> {
        val updated = merge(recent(), query)
        prefs.edit().putString(KEY, updated.joinToString(SEPARATOR)).apply()
        return updated
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    companion object {
        private const val KEY = "recent_queries"
        private const val SEPARATOR = "\u001F"
        const val MAX = 8

        /** Newest first, trimmed, case-insensitively de-duplicated. */
        fun merge(existing: List<String>, query: String, max: Int = MAX): List<String> {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return existing.take(max)
            return (listOf(trimmed) + existing.filterNot { it.equals(trimmed, ignoreCase = true) })
                .take(max)
        }
    }
}
