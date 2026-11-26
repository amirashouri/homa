package com.homa.sms.ui.common

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** A conversation/thread day header. Today/Yesterday are localized in the UI. */
sealed interface DaySection {
    data object Today : DaySection
    data object Yesterday : DaySection
    data class DateLabel(val text: String) : DaySection
}

object Formatters {

    fun time(timestamp: Long, locale: Locale = Locale.getDefault()): String =
        SimpleDateFormat("HH:mm", locale).format(Date(timestamp))

    /** Trailing timestamp on a conversation row: time today, date otherwise. */
    fun listDate(
        timestamp: Long,
        now: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
    ): String =
        if (isSameDay(timestamp, now)) time(timestamp, locale)
        else dateText(timestamp, now, locale)

    fun daySection(
        timestamp: Long,
        now: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
    ): DaySection {
        val today = calendar(now)
        val target = calendar(timestamp)
        val yesterday = (today.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return when {
            isSameDay(target, today) -> DaySection.Today
            isSameDay(target, yesterday) -> DaySection.Yesterday
            else -> DaySection.DateLabel(dateText(timestamp, now, locale))
        }
    }

    fun isSameDay(first: Long, second: Long): Boolean =
        isSameDay(calendar(first), calendar(second))

    fun isSameDay(first: Calendar, second: Calendar): Boolean =
        first.get(Calendar.ERA) == second.get(Calendar.ERA) &&
            first.get(Calendar.YEAR) == second.get(Calendar.YEAR) &&
            first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR)

    /**
     * Date for Persian locales is rendered in the Jalali calendar with Persian
     * month names; other locales use the platform's short month name.
     */
    fun dateText(
        timestamp: Long,
        now: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
    ): String {
        if (locale.language != "fa") {
            return SimpleDateFormat("d MMM", locale).format(Date(timestamp))
        }
        val then = calendar(timestamp)
        val nowCal = calendar(now)
        val date = JalaliDate.fromGregorian(
            then.get(Calendar.YEAR),
            then.get(Calendar.MONTH) + 1,
            then.get(Calendar.DAY_OF_MONTH),
        )
        val nowJalali = JalaliDate.fromGregorian(
            nowCal.get(Calendar.YEAR),
            nowCal.get(Calendar.MONTH) + 1,
            nowCal.get(Calendar.DAY_OF_MONTH),
        )
        val base = "${date.day} ${JalaliDate.monthNames[date.month - 1]}"
        val text = if (date.year == nowJalali.year) base else "$base ${date.year}"
        return toPersianDigits(text)
    }

    /** Full timestamp for the message details dialog. */
    fun fullDateTime(
        timestamp: Long,
        locale: Locale = Locale.getDefault(),
    ): String {
        if (locale.language != "fa") {
            return SimpleDateFormat("yyyy/MM/dd HH:mm", locale).format(Date(timestamp))
        }
        val cal = calendar(timestamp)
        val date = JalaliDate.fromGregorian(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
        return toPersianDigits("${date.year}/${date.month}/${date.day} ${time(timestamp, locale)}")
    }

    fun toPersianDigits(text: String): String = buildString(text.length) {
        for (char in text) {
            append(
                if (char in '0'..'9') '۰' + (char - '0') else char
            )
        }
    }

    private fun calendar(timestamp: Long): Calendar =
        Calendar.getInstance().apply { timeInMillis = timestamp }
}
