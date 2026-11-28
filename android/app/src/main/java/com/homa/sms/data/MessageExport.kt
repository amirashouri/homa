package com.homa.sms.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Builds a UTF-8 CSV backup of the local message mirror (7.6.9). Pure so it can
 * be unit-tested; the UI writes the returned text through SAF.
 */
object MessageExport {

    private const val BOM = "\uFEFF"

    fun toCsv(
        messages: List<MessageEntity>,
        displayName: (String) -> String? = { null },
    ): String {
        val timestampFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val out = StringBuilder(BOM)
        out.append("date,direction,address,name,body,spam,read\n")
        val sorted = messages.sortedBy { it.timestamp }
        for (message in sorted) {
            out.append(escape(timestampFormat.format(Date(message.timestamp)))).append(',')
            out.append(if (message.incoming) "in" else "out").append(',')
            out.append(escape(message.address)).append(',')
            out.append(escape(displayName(message.address).orEmpty())).append(',')
            out.append(escape(message.body)).append(',')
            out.append(if (message.isSpam) "1" else "0").append(',')
            out.append(if (message.read) "1" else "0").append('\n')
        }
        return out.toString()
    }

    fun suggestedFileName(now: Long = System.currentTimeMillis()): String {
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
        return "homa-messages-$day.csv"
    }

    private fun escape(value: String): String {
        val safe = neutralizeFormula(value)
        if (safe.none { it == ',' || it == '"' || it == '\n' || it == '\r' }) return safe
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }

    /**
     * A spam SMS is attacker-controlled text. Spreadsheet apps execute cells
     * that begin with `=`, `+`, `-` or `@` (for example `=HYPERLINK(...)`), so
     * prefix those with an apostrophe, which Excel and LibreOffice treat as
     * "literal text" and do not display.
     */
    private fun neutralizeFormula(value: String): String =
        if (value.isNotEmpty() && value[0] in "=+-@") "'$value" else value
}
