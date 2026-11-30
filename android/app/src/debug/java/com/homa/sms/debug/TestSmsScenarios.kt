package com.homa.sms.debug

import com.homa.sms.util.SenderAddress

/** One fake incoming SMS used by the debug lab. */
data class TestSms(val sender: String, val body: String)

/**
 * Deterministic messages that exercise the shipped default rules.
 *
 * The four rotating senders share the `983000` prefix, so blocking the first
 * one from Homa must offer the "block similar senders" dialog for the other
 * two; `9831119999` must stay out of that offer. The OTP, ad and bank bodies
 * cover the content whitelist and blacklist branches.
 */
object TestSmsScenarios {

    val rotatingShortcodes = listOf(
        TestSms("9830001234", "پیام آزمایشی فروشگاه شماره یک"),
        TestSms("9830005678", "پیام آزمایشی فروشگاه شماره دو"),
        TestSms("9830009999", "پیام آزمایشی فروشگاه شماره سه"),
        TestSms("9831119999", "این شماره پیشوند مشترک ندارد"),
    )

    /** Content whitelist must keep this allowed even from a blocked prefix. */
    val otp = TestSms("9830007777", "کد تایید شما: 482913")

    /** Matches the default "تخفیف ویژه" blacklist rule. */
    val ad = TestSms("9820001500", "تخفیف ویژه ۵۰ درصد")

    /** A bank message that must stay allowed. */
    val bank = TestSms("9820001500", "برداشت 140,000 ریال از حساب شما")

    val rotatingAddresses: List<String> = rotatingShortcodes.map { it.sender }

    val allAddresses: List<String> =
        (rotatingAddresses + otp.sender + ad.sender).distinct()

    /**
     * Exact sender rules and prefix rules a test run can create. Reset removes
     * only these patterns, never the rest of the user's rules.
     */
    val rulePatterns: Set<String> = buildSet {
        addAll(allAddresses)
        (rotatingShortcodes + otp + ad).forEach { sms ->
            SenderAddress.similarPrefix(sms.sender)?.let(::add)
        }
    }
}
