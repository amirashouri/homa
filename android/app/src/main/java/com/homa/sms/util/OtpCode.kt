package com.homa.sms.util

/**
 * Pulls a one-time code out of an SMS body.
 *
 * Deliberately conservative: a 4–8 digit run only counts as a code when an OTP
 * keyword (رمز، کد، code، OTP …) sits next to it, and tracking/reference numbers
 * and discount codes are rejected. A false positive copies an unrelated number
 * out of a bank message, so missing a code is the cheaper failure.
 */
object OtpCode {

    const val MIN_DIGITS = 4
    const val MAX_DIGITS = 8

    /** Characters of context around the digits that may hold the keyword. */
    private const val CONTEXT_BEFORE = 40
    private const val CONTEXT_AFTER = 24

    /**
     * The label right in front of the digits (“کد پیگیری”, “کد تخفیف”) is what
     * decides whether a number is really a code, so it gets a tighter window.
     */
    private const val LABEL_BEFORE = 16
    private const val LABEL_AFTER = 10

    private val DIGITS = Regex("[0-9]{$MIN_DIGITS,$MAX_DIGITS}")

    /** Persian keywords match anywhere: they take prefixes and suffixes. */
    private val KEYWORDS = listOf(
        "رمز",
        "کد",
        "تایید",
        "تأیید",
        "فعال سازی",
        "بار مصرف",
        "امنیتی",
    )

    /**
     * Latin keywords must be whole words: `pin` inside `spinning` is not a
     * one-time code, and English SMS ads are full of such accidental matches.
     */
    private val LATIN_KEYWORDS = listOf(
        "code",
        "otp",
        "pin",
        "passcode",
        "password",
        "verification",
    ).map { word -> Regex("\\b" + Regex.escape(word) + "\\b") }

    /** Numbers that look like codes but are not: tracking, reference, offers. */
    private val NOT_CODES = listOf(
        "پیگیری",
        "رهگیری",
        "مرجع",
        "تخفیف",
        "حراج",
        "اشتراک",
        "tracking",
        "reference",
        "discount",
        "promo",
        "coupon",
        "order",
    )

    /** Returns the first convincing one-time code in [body], or null. */
    fun from(body: String?): String? {
        if (body.isNullOrBlank()) return null
        val text = normalize(body)
        for (match in DIGITS.findAll(text)) {
            val start = match.range.first
            val end = match.range.last + 1
            if (isPartOfLongerNumber(text, start, end)) continue
            val label = window(text, start, end, LABEL_BEFORE, LABEL_AFTER)
            if (NOT_CODES.any(label::contains)) continue
            val context = window(text, start, end, CONTEXT_BEFORE, CONTEXT_AFTER)
            if (KEYWORDS.none(context::contains) &&
                LATIN_KEYWORDS.none { it.containsMatchIn(context) }
            ) {
                continue
            }
            return match.value
        }
        return null
    }

    private fun window(text: String, start: Int, end: Int, before: Int, after: Int): String {
        val from = maxOf(0, start - before)
        val to = minOf(text.length, end + after)
        return text.substring(from, to)
    }

    /** `0912…`, `1,250,000`, `1403/09/12`: the run sits inside a bigger number. */
    private fun isPartOfLongerNumber(text: String, start: Int, end: Int): Boolean {
        if (start > 0 && text[start - 1].isDigit()) return true
        if (end < text.length && text[end].isDigit()) return true
        val separators = "/-.:,"
        val groupedBefore = start > 1 && text[start - 1] in separators && text[start - 2].isDigit()
        val groupedAfter = end + 1 < text.length &&
            text[end] in separators && text[end + 1].isDigit()
        return groupedBefore || groupedAfter
    }

    /**
     * Mirrors the Rust normalizer for the parts that matter here: Persian and
     * Arabic-Indic digits become ASCII, Arabic Kaf/Yeh/Heh become Persian,
     * Tatweel is dropped and ZWNJ/ZWJ and whitespace collapse so `یک‌بار مصرف`
     * and `یک بار مصرف` read the same.
     */
    private fun normalize(body: String): String = buildString(body.length) {
        for (raw in body) {
            val char = when (raw) {
                in '۰'..'۹' -> '0' + (raw - '۰')
                in '٠'..'٩' -> '0' + (raw - '٠')
                'ك', 'ڪ' -> 'ک'
                'ي', 'ى' -> 'ی'
                'ة' -> 'ه'
                '\u0640' -> continue // Tatweel is decoration: drop it
                '\u200C', '\u200D', '\n', '\t' -> ' '
                else -> raw
            }
            append(char)
        }
    }.lowercase()
}
