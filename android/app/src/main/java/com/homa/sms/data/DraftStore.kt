package com.homa.sms.data

import android.content.Context

/** Stores per-recipient composer drafts locally. */
object DraftStore {

    private const val PREFS = "homa_drafts"
    private const val KEY_PREFIX = "draft:"

    fun load(context: Context, address: String): String {
        if (address.isBlank()) return ""
        return prefs(context).getString(KEY_PREFIX + address, "").orEmpty()
    }

    fun save(context: Context, address: String, body: String) {
        if (address.isBlank()) return
        val editor = prefs(context).edit()
        if (body.isEmpty()) {
            editor.remove(KEY_PREFIX + address)
        } else {
            editor.putString(KEY_PREFIX + address, body)
        }
        editor.apply()
    }

    fun clear(context: Context, address: String) = save(context, address, "")

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
