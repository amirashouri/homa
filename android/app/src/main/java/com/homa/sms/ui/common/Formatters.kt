package com.homa.sms.ui.common

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.LinkedHashMap
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/** A conversation/thread day header. Today/Yesterday are localized in the UI. */
sealed interface DaySection {
    data object Today : DaySection
    data object Yesterday : DaySection
    data class DateLabel(val text: String) : DaySection
}

private class SimpleLruCache<K : Any, V : Any>(private val maxSize: Int) {
    private val map = object : LinkedHashMap<K, V>(maxSize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean =
            size > maxSize
    }

    @Synchronized
    fun get(key: K): V? = map[key]

    @Synchronized
    fun put(key: K, value: V) {
        map[key] = value
    }
}

object Formatters {

    /**
     * `TimeZone.getDefault()` clones the default zone on every call, so a list
     * formatting hundreds of rows allocated a zone per row. Cache it and
     * re-check the id at most once a minute so a zone change still lands.
     */
    private object DefaultZone {
        private var zone: TimeZone = TimeZone.getDefault()
        private var checkedMinute: Long = System.currentTimeMillis() / 60_000L

        // Deliberately reads the wall clock rather than taking a timestamp:
        // `isSameDay` is called with two message timestamps, and using one of
        // those as the re-check bucket made every call look like a new minute
        // and re-clone the zone.
        @Synchronized
        fun get(): TimeZone {
            val minute = System.currentTimeMillis() / 60_000L
            if (minute != checkedMinute) {
                checkedMinute = minute
                val fresh = TimeZone.getDefault()
                if (fresh.id != zone.id) zone = fresh
            }
            return zone
        }
    }

    private val formatters = ConcurrentHashMap<String, ThreadLocal<SimpleDateFormat>>()
    private val listDateCache = SimpleLruCache<String, String>(256)

    private fun getFormatter(pattern: String, locale: Locale): SimpleDateFormat {
        val key = "$pattern-${locale.toLanguageTag()}"
        return formatters.getOrPut(key) {
            ThreadLocal.withInitial { SimpleDateFormat(pattern, locale) }
        }.get()!!
    }

    fun time(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        val sdf = getFormatter("HH:mm", locale)
        return sdf.format(Date(timestamp))
    }

    /** Trailing timestamp on a conversation row: time today, date otherwise. */
    fun listDate(
        timestamp: Long,
        now: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
    ): String {
        // Quantize `now` to minute resolution for efficient caching
        val minuteNow = now / 60_000L
        val key = "$timestamp-$minuteNow-${locale.language}"
        listDateCache.get(key)?.let { return it }

        val formatted = if (isSameDay(timestamp, now)) time(timestamp, locale)
        else dateText(timestamp, now, locale)

        listDateCache.put(key, formatted)
        return formatted
    }

    fun daySection(
        timestamp: Long,
        now: Long = System.currentTimeMillis(),
        locale: Locale = Locale.getDefault(),
    ): DaySection {
        val tz = DefaultZone.get()
        val targetDay = (timestamp + tz.getOffset(timestamp)) / 86_400_000L
        val todayDay = (now + tz.getOffset(now)) / 86_400_000L
        val yesterdayDay = todayDay - 1L

        return when (targetDay) {
            todayDay -> DaySection.Today
            yesterdayDay -> DaySection.Yesterday
            else -> DaySection.DateLabel(dateText(timestamp, now, locale))
        }
    }

    fun isSameDay(first: Long, second: Long): Boolean {
        val tz = DefaultZone.get()
        val day1 = (first + tz.getOffset(first)) / 86_400_000L
        val day2 = (second + tz.getOffset(second)) / 86_400_000L
        return day1 == day2
    }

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
            val sdf = getFormatter("d MMM", locale)
            return sdf.format(Date(timestamp))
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
            val sdf = getFormatter("yyyy/MM/dd HH:mm", locale)
            return sdf.format(Date(timestamp))
        }
        val cal = calendar(timestamp)
        val date = JalaliDate.fromGregorian(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )
        return toPersianDigits("${date.year}/${date.month}/${date.day} ${time(timestamp, locale)}")
    }

    /**
     * A count for display: grouped with the locale's separator, and in Persian
     * digits for Persian locales (`۸٬۹۷۰`), so a five-figure import total stays
     * readable in either language.
     */
    fun count(value: Int, locale: Locale = Locale.getDefault()): String {
        val grouped = NumberFormat.getIntegerInstance(locale).format(value.toLong())
        return if (locale.language == "fa") toPersianDigits(grouped) else grouped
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
