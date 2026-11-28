package com.homa.sms.util

import android.content.Context
import android.text.TextUtils
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import java.util.Locale

/**
 * Language of the keyboard the user is typing with.
 *
 * Text is laid out along the script of its own content, so an empty composer
 * has nothing to go on and falls back to the app's layout direction. Persian
 * speakers type on a Persian keyboard even when the app itself is in English,
 * so the composer asks the IME which subtype is selected to start the caret on
 * the right edge of the field.
 *
 * This is only consulted while the field is empty: as soon as there is text,
 * its first strong character decides the direction on its own.
 */
object KeyboardLanguage {

    /**
     * Whether the currently selected IME subtype is a right-to-left language,
     * or null when the keyboard cannot tell us: no IME bound yet, an IME that
     * declares no subtype, or a failed binder call.
     */
    fun currentIsRtl(context: Context): Boolean? {
        val manager = context.getSystemService(InputMethodManager::class.java) ?: return null
        val subtype = runCatching { manager.currentInputMethodSubtype }.getOrNull()
        if (subtype == null) return null
        return isRtlLanguage(subtype.languageTag) ?: isRtlLanguage(subtypeLocale(subtype))
    }

    /**
     * Maps an IME language tag such as `fa`, `fa-IR` or `fa_IR` to its writing
     * direction, or null when there is no usable language.
     */
    fun isRtlLanguage(tag: String?): Boolean? {
        val language = tag
            ?.trim()
            ?.substringBefore('-')
            ?.substringBefore('_')
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        return TextUtils.getLayoutDirectionFromLocale(Locale.forLanguageTag(language)) ==
            View.LAYOUT_DIRECTION_RTL
    }

    // Subtypes declared without a language tag still carry the legacy locale,
    // which is all older keyboards report.
    @Suppress("DEPRECATION")
    private fun subtypeLocale(subtype: InputMethodSubtype): String? =
        subtype.locale
}
