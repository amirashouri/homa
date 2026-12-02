package com.homa.sms.util

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.ContactsContract

/**
 * Minimal stand-in for ContactsProvider's PhoneLookup endpoint: it answers the
 * columns [ContactUtils.lookup] asks for and returns one row when
 * [displayName] is set, nothing otherwise.
 */
internal class FakeContactsProvider : ContentProvider() {

    var displayName: String? = null

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val columns = projection ?: arrayOf(
            ContactsContract.PhoneLookup._ID,
            ContactsContract.Contacts.DISPLAY_NAME,
            ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
            ContactsContract.Contacts.PHOTO_URI,
        )
        val cursor = MatrixCursor(columns)
        displayName?.let { name ->
            cursor.addRow(
                columns.map { column ->
                    when (column) {
                        ContactsContract.Contacts.DISPLAY_NAME -> name
                        ContactsContract.PhoneLookup._ID -> 1L
                        else -> null
                    }
                },
            )
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
