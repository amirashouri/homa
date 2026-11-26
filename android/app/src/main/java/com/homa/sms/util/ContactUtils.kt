package com.homa.sms.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract

object ContactUtils {

    /** A named sender such as "Snapp" must never be sent to PhoneLookup. */
    fun hasDigitsAndNoLetters(sender: String): Boolean = SenderAddress.isNumeric(sender)

    fun isSavedContact(context: Context, sender: String): Boolean {
        if (!hasDigitsAndNoLetters(sender)) return false
        return try {
            lookup(context, sender)?.use { it.count > 0 } ?: false
        } catch (_: SecurityException) {
            false
        }
    }

    fun displayName(context: Context, sender: String): String? {
        if (!hasDigitsAndNoLetters(sender)) return null
        return try {
            lookup(context, sender)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME))
                } else null
            }
        } catch (_: SecurityException) {
            null
        }
    }

    /**
     * Loads the contact photo for a numeric sender. Returns null for named
     * senders, unknown contacts, contacts without a photo, or when the
     * READ_CONTACTS permission has not been granted yet; callers fall back to
     * initials.
     */
    fun photo(context: Context, sender: String): Bitmap? {
        if (!hasDigitsAndNoLetters(sender)) return null
        return try {
            lookup(context, sender)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val uri = (0 until cursor.columnCount)
                    .map { cursor.getColumnName(it) }
                    .firstOrNull { PHOTO_COLUMNS.contains(it) }
                    ?.let { column -> if (cursor.isNull(cursor.getColumnIndexOrThrow(column))) null else cursor.getString(cursor.getColumnIndexOrThrow(column)) }
                    ?: return@use null
                context.contentResolver.openInputStream(Uri.parse(uri))?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun lookup(context: Context, sender: String) =
        context.contentResolver.query(
            Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(sender),
            ),
            arrayOf(
                ContactsContract.PhoneLookup._ID,
                ContactsContract.Contacts.DISPLAY_NAME,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
                ContactsContract.Contacts.PHOTO_URI,
            ),
            null,
            null,
            null,
        )

    private val PHOTO_COLUMNS = listOf(
        ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
        ContactsContract.Contacts.PHOTO_URI,
    )
}
