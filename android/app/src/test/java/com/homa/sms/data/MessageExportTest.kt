package com.homa.sms.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageExportTest {

    private fun message(
        id: Long,
        address: String,
        body: String,
        timestamp: Long,
        incoming: Boolean = true,
        spam: Boolean = false,
        read: Boolean = false,
    ) = MessageEntity(
        id = id,
        threadId = 1,
        address = address,
        body = body,
        timestamp = timestamp,
        isSpam = spam,
        incoming = incoming,
        read = read,
    )

    @Test
    fun `csv starts with a BOM and header then rows in time order`() {
        val csv = MessageExport.toCsv(
            listOf(
                message(2, "0912", "second", 2_000),
                message(1, "0912", "first, with comma", 1_000, spam = true),
            )
        )
        val lines = csv.removePrefix("\uFEFF").trimEnd().lines()
        assertEquals("date,direction,address,name,body,spam,read", lines[0])
        assertTrue(lines[1].contains("\"first, with comma\""))
        assertTrue(lines[1].endsWith(",1,0"))
        assertTrue(lines[2].endsWith(",0,0"))
        assertTrue(csv.startsWith("\uFEFF"))
    }

    @Test
    fun `quotes are doubled and newlines are quoted`() {
        val csv = MessageExport.toCsv(
            listOf(message(1, "0912", "say \"hi\"\nnext line", 1_000))
        )
        assertTrue(csv.contains("\"say \"\"hi\"\"\nnext line\""))
    }

    @Test
    fun `suggested file name is dated`() {
        val name = MessageExport.suggestedFileName(0L)
        assertTrue(name.startsWith("homa-messages-"))
        assertTrue(name.endsWith(".csv"))
    }

    @Test
    fun `formula leading cells are neutralized`() {
        val csv = MessageExport.toCsv(
            listOf(message(1, "+98912", "=HYPERLINK(\"http://evil\")", 1_000))
        )
        val line = csv.trimEnd().lines()[1]
        // Apostrophe prefix stops Excel from executing the cell.
        assertTrue(line.contains("'+98912"))
        assertTrue(line.contains("\"'=HYPERLINK(\"\"http://evil\"\")\"") || line.contains("'=HYPERLINK"))
    }

    @Test
    fun `display name is written when provided`() {
        val csv = MessageExport.toCsv(
            listOf(message(1, "0912", "hi", 1_000)),
            displayName = { if (it == "0912") "Ali" else null },
        )
        val line = csv.trimEnd().lines()[1]
        assertTrue(line.contains(",Ali,"))
    }
}
