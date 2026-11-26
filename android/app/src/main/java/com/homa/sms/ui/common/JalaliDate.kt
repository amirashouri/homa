package com.homa.sms.ui.common

/**
 * Gregorian → Jalali (Solar Hijri) conversion.
 *
 * Java's `java.time` has no Persian chronology on Android, and ICU behaviour is
 * not available in plain JVM unit tests, so the arithmetic conversion is kept
 * here as pure, deterministic Kotlin. The algorithm is the well-known
 * jalaali-js implementation (Borkowski break years).
 */
object JalaliDate {

    val monthNames = arrayOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
    )

    private val breaks = intArrayOf(
        -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210, 1635,
        2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
    )

    data class Date(val year: Int, val month: Int, val day: Int)

    fun fromGregorian(gy: Int, gm: Int, gd: Int): Date {
        val jy = gregorianToJalaliYear(gy, gm, gd)
        val (_, alignedYear, march) = jalCal(jy)
        val newYearDay = gregorianToDayNumber(alignedYear, 3, march)
        var offset = gregorianToDayNumber(gy, gm, gd) - newYearDay

        if (offset in 0..185) {
            return Date(jy, 1 + offset / 31, offset % 31 + 1)
        }
        if (offset < 0) {
            // Before Nowruz: still in the previous Jalali year. The leap flag
            // comes from the year of the initial guess (jalaali-js d2j).
            val leap = jalCal(jy).first
            offset = offset + 179 + if (leap == 1) 1 else 0
            return Date(jy - 1, 7 + offset / 30, offset % 30 + 1)
        }
        offset -= 186
        return Date(jy, 7 + offset / 30, offset % 30 + 1)
    }

    private fun gregorianToJalaliYear(gy: Int, gm: Int, gd: Int): Int {
        // The Jalali year that starts in Gregorian year gy - 621 or gy - 622.
        val jdn = gregorianToDayNumber(gy, gm, gd)
        val gYear = dayNumberToGregorian(jdn).first
        return gYear - 621
    }

    /** Returns (leap, gregorianYear, marchDay) for a Jalali year. */
    private fun jalCal(jy: Int): Triple<Int, Int, Int> {
        val gy = jy + 621
        var leapJ = -14
        var jp = breaks[0]
        var jump = 0

        for (i in 1 until breaks.size) {
            val jm = breaks[i]
            jump = jm - jp
            if (jy < jm) break
            leapJ += jump / 33 * 8 + (jump % 33) / 4
            jp = jm
        }

        var n = jy - jp
        leapJ += n / 33 * 8 + (n % 33 + 3) / 4
        if (jump % 33 == 4 && jump - n == 4) leapJ += 1

        val leapG = gy / 4 - ((gy / 100 + 1) * 3) / 4 - 150
        val march = 20 + leapJ - leapG

        if (jump - n < 6) n = n - jump + (jump + 4) / 33 * 33
        var leap = ((n + 1) % 33 - 1) % 4
        if (leap == -1) leap = 4

        return Triple(leap, gy, march)
    }

    private fun gregorianToDayNumber(gy: Int, gm: Int, gd: Int): Int {
        var days = (gy + (gm - 8) / 6 + 100100) * 1461 / 4
        days += (153 * ((gm + 9) % 12) + 2) / 5 + gd - 34840408
        days -= ((gy + 100100 + (gm - 8) / 6) / 100) * 3 / 4 - 752
        return days
    }

    private fun dayNumberToGregorian(jdn: Int): Triple<Int, Int, Int> {
        var j = 4 * jdn + 139361631
        j += ((4 * jdn + 183187720) / 146097 * 3 / 4) * 4 - 3908
        val i = (j % 1461) / 4 * 5 + 308
        val gd = (i % 153) / 5 + 1
        val gm = (i / 153) % 12 + 1
        val gy = j / 1461 - 100100 + (8 - gm) / 6
        return Triple(gy, gm, gd)
    }
}
