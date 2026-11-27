package com.homa.sms.data

import android.content.Context
import java.io.File

object ConfigPaths {
    private const val FILE_NAME = "homa_rules.json"

    fun configFile(context: Context): File = File(context.filesDir, FILE_NAME)

    fun configPath(context: Context): String = configFile(context).absolutePath

    /**
     * Stable fingerprint of the current rules, used to detect edits so the
     * message mirror can be re-evaluated when the user changes the filter.
     * Null when the file cannot be read, in which case no rescan is attempted.
     */
    fun rulesFingerprint(context: Context): String? = try {
        val file = configFile(context)
        if (file.exists()) file.readText().hashCode().toString() else null
    } catch (_: Exception) {
        null
    }
}
