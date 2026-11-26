package com.homa.sms.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ContactEntry(
    val name: String,
    val number: String,
)

/** Type-ahead contact lookup backed by the local provider. Never networked. */
object ContactPicker {

    suspend fun search(
        context: Context,
        query: String,
        limit: Int = 30,
    ): List<ContactEntry> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext emptyList()
        }
        val trimmed = query.trim()
        val selection = if (trimmed.isEmpty()) {
            null
        } else {
            "(${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR " +
                "${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?)"
        }
        val selectionArgs = if (trimmed.isEmpty()) {
            null
        } else {
            arrayOf("%$trimmed%", "%$trimmed%")
        }

        val result = LinkedHashMap<String, ContactEntry>()
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                ),
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC",
            )?.use { cursor ->
                val nameIndex =
                    cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex =
                    cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && result.size < limit) {
                    val number = cursor.getString(numberIndex)?.trim().orEmpty()
                    if (number.isEmpty()) continue
                    val key = normalize(number)
                    if (key.isEmpty() || result.containsKey(key)) continue
                    result[key] = ContactEntry(
                        name = cursor.getString(nameIndex)?.trim().orEmpty().ifEmpty { number },
                        number = number,
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        result.values.toList()
    }

    fun sameNumber(first: String, second: String): Boolean =
        normalize(first) == normalize(second)

    fun normalizeForCompare(number: String): String = normalize(number)

    private fun normalize(number: String): String =
        number.filter { it.isDigit() || it == '+' }
}
