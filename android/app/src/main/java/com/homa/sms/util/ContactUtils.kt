package com.homa.sms.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.util.LruCache
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ContactUtils {

    private const val PHOTO_TARGET_PX = 256

    /** Coalesces the burst of change events a contact sync produces. */
    private const val CHANGE_DEBOUNCE_MS = 300L

    private val photoCache = object : LruCache<String, CachedPhoto>(photoCacheBytes()) {
        override fun sizeOf(key: String, value: CachedPhoto): Int =
            value.bitmap?.allocationByteCount ?: 1024
    }

    private data class CachedPhoto(val bitmap: Bitmap?)

    private val nameCache = object : LruCache<String, CachedName>(1024) {
        override fun sizeOf(key: String, value: CachedName): Int = 1
    }

    private data class CachedName(val name: String?)

    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

    /**
     * Bumped whenever the contacts provider reports a change. The cached names
     * and photos are dropped at the same time, so rows and avatars observing
     * this re-resolve instead of showing a number cached before the contact
     * existed until the app is restarted.
     */
    private val _contactChanges = MutableStateFlow(0L)
    val contactChanges: StateFlow<Long> = _contactChanges.asStateFlow()

    private var observer: ContentObserver? = null

    private var contactsPermissionKnown: Boolean? = null

    /**
     * Saved-number match keys, built in one provider pass and reused for every
     * message. A live receive path creates a classifier per SMS, so without
     * this cache each message would rescan the whole contacts table.
     * Invalidated with the name/photo caches whenever contacts change.
     */
    @Volatile
    private var savedNumbersCache: Set<String>? = null

    private val invalidateRunnable = Runnable {
        nameCache.evictAll()
        photoCache.evictAll()
        savedNumbersCache = null
        _contactChanges.value++
    }

    /**
     * Starts listening for contact edits. Only the application context is held,
     * so the observer lives for the process and is never unregistered.
     */
    fun startObservingContacts(context: Context) {
        if (observer != null) return
        val resolver = context.applicationContext.contentResolver
        val contentObserver = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) = scheduleInvalidate()

            override fun onChange(selfChange: Boolean) = scheduleInvalidate()
        }
        try {
            // Contacts covers contact add/remove/rename; Data covers phone
            // numbers, photos and other detail rows edited in place.
            resolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                contentObserver,
            )
            resolver.registerContentObserver(
                ContactsContract.Data.CONTENT_URI,
                true,
                contentObserver,
            )
        } catch (_: SecurityException) {
            return
        }
        observer = contentObserver
    }

    /**
     * Drops cached contact names/photos and wakes observers. Called when
     * READ_CONTACTS is granted, since earlier lookups could only return nothing.
     */
    fun refresh() {
        mainHandler.removeCallbacks(invalidateRunnable)
        invalidateRunnable.run()
    }

    /**
     * Repairs the caches when the grant state changes while the app is in the
     * background (permission dialog, app settings). Staying resumed with the
     * same state must not evict anything.
     */
    fun refreshIfContactsPermissionChanged(context: Context) {
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        if (contactsPermissionKnown == granted) return
        contactsPermissionKnown = granted
        refresh()
    }

    private fun scheduleInvalidate() {
        mainHandler.removeCallbacks(invalidateRunnable)
        mainHandler.postDelayed(invalidateRunnable, CHANGE_DEBOUNCE_MS)
    }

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

    /**
     * Every saved number's match keys, read in a single provider pass so a
     * whole import can be answered from memory (see [SavedNumbers]).
     *
     * The index is cached for the process and dropped by [invalidateRunnable]
     * when contacts change, so the per-message receive path does not rescan the
     * contacts table. Returns an empty set when READ_CONTACTS is missing, which
     * is also when a phone lookup would find nothing.
     */
    fun savedNumberKeys(context: Context): Set<String> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return emptySet()
        }
        savedNumbersCache?.let { return it }
        return synchronized(this) {
            savedNumbersCache?.let { return it }
            readSavedNumberKeys(context).also { savedNumbersCache = it }
        }
    }

    private fun readSavedNumberKeys(context: Context): Set<String> {
        return try {
            val keys = HashSet<String>()
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val number = cursor.getString(0) ?: continue
                    keys.addAll(SavedNumbers.keysOf(number))
                }
            }
            keys
        } catch (_: SecurityException) {
            emptySet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun cachedDisplayName(sender: String): String? =
        nameCache.get(sender)?.name

    fun displayName(context: Context, sender: String): String? {
        if (!hasDigitsAndNoLetters(sender)) return null
        nameCache.get(sender)?.let { return it.name }
        val name = try {
            lookup(context, sender)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME))
                } else null
            }
        } catch (_: SecurityException) {
            // Do not cache this: READ_CONTACTS may be granted later.
            return null
        }
        nameCache.put(sender, CachedName(name))
        return name
    }

    /** Cached photo only; never touches the contacts provider. */
    fun cachedPhoto(sender: String): Bitmap? = photoCache.get(sender)?.bitmap

    /**
     * Warms the name and photo caches for a page of conversation senders, so
     * rows that scroll into view render from cache instead of each firing its
     * own deferred contacts query.
     */
    fun prefetch(context: Context, senders: Collection<String>) {
        for (sender in senders) {
            if (!hasDigitsAndNoLetters(sender)) continue
            if (nameCache.get(sender) == null) displayName(context, sender)
            if (photoCache.get(sender) == null) photo(context, sender)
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
        photoCache.get(sender)?.let { return it.bitmap }

        val bitmap = try {
            lookup(context, sender)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val uri = (0 until cursor.columnCount)
                    .map { cursor.getColumnName(it) }
                    .firstOrNull { PHOTO_COLUMNS.contains(it) }
                    ?.let { column ->
                        if (cursor.isNull(cursor.getColumnIndexOrThrow(column))) null
                        else cursor.getString(cursor.getColumnIndexOrThrow(column))
                    }
                    ?: return@use null
                decodeScaled(context, Uri.parse(uri))
            }
        } catch (_: SecurityException) {
            // Do not cache this: READ_CONTACTS may be granted later.
            return null
        } catch (_: Exception) {
            null
        }
        photoCache.put(sender, CachedPhoto(bitmap))
        return bitmap
    }

    private fun decodeScaled(context: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sampleSize * 2) >=
            PHOTO_TARGET_PX
        ) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null

        val largest = maxOf(decoded.width, decoded.height)
        if (largest <= PHOTO_TARGET_PX) return decoded

        val scale = PHOTO_TARGET_PX.toFloat() / largest
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun photoCacheBytes(): Int =
        (Runtime.getRuntime().maxMemory() / 8L)
            .coerceAtMost(8L * 1024 * 1024)
            .toInt()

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
