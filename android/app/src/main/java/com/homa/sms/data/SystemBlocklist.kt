package com.homa.sms.data

import android.content.Context
import android.os.Build
import android.provider.BlockedNumberContract
import com.homa.sms.util.ContactUtils
import com.homa.sms.util.DefaultSms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The numbers Android blocks device-wide (Android 7+).
 *
 * The provider is shared between the system, the default phone app and the
 * default SMS app, which is how a block made in the Phone app can be carried
 * into Homa. Messaging apps such as Google Messages and Samsung Messages keep
 * their own private block lists and mutes; those are not part of this provider
 * and no third-party app can read them.
 *
 * Access is not a normal runtime permission: the provider allows the default
 * SMS app, which Homa is once it holds `ROLE_SMS`. Work profiles and some OEM
 * builds refuse anyway, so every call is best effort (see [isAvailable]).
 */
object SystemBlocklist {

    /** How many addresses are checked between two progress updates. */
    private const val PROGRESS_STEP = 20

    /**
     * True when this app is allowed to read the device-wide list: Android 7+,
     * Homa is the default SMS app, and the current user may block numbers.
     */
    fun isAvailable(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            DefaultSms.isDefault(context) &&
            runCatching { BlockedNumberContract.canCurrentUserBlockNumbers(context) }
                .getOrDefault(false)

    /** The blocked addresses, as stored by the provider. Never throws. */
    fun read(context: Context): List<String> {
        if (!isAvailable(context)) return emptyList()
        val numbers = LinkedHashSet<String>()
        runCatching {
            context.contentResolver.query(
                BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                arrayOf(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val number = cursor.getString(0)?.trim()
                    if (!number.isNullOrEmpty()) numbers += number
                }
            }
        }
        return numbers.toList()
    }

    /**
     * Reads the provider and plans the import against the current rules and
     * saved contacts. Runs the contacts lookup on IO and reports progress so
     * the blocked-senders screen can show a bar instead of a frozen button.
     */
    suspend fun plan(
        context: Context,
        onProgress: (ImportProgress) -> Unit = {},
    ): BlocklistImportPlan = withContext(Dispatchers.IO) {
        // The provider has not been read yet, so the bar starts indeterminate.
        onProgress(ImportProgress(total = 0, done = 0))
        val numbers = read(context)
        if (numbers.isEmpty()) return@withContext BlocklistImportPlan()
        onProgress(ImportProgress(total = numbers.size, done = 0))
        val existing = runCatching { RulesRepository(context).load().blacklistSenders }
            .getOrDefault(emptyList())
            .map { ExistingRule(it.pattern, it.matchType) }
        planBlocklistImport(
            numbers = numbers,
            existingRules = existing,
            isSavedContact = { ContactUtils.isSavedContact(context, it) },
            onProgress = { done ->
                if (done % PROGRESS_STEP == 0 || done == numbers.size) {
                    onProgress(ImportProgress(total = numbers.size, done = done))
                }
            },
        )
    }
}
