package com.homa.sms.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpCodeTest {

    @Test
    fun `persian digits are normalized and copied as ascii`() {
        assertEquals("12345", OtpCode.from("رمز ورود شما: ۱۲۳۴۵"))
    }

    @Test
    fun `arabic kaf and yeh variants still match the keyword`() {
        assertEquals("4455", OtpCode.from("كد تاييد شما 4455 است"))
    }

    @Test
    fun `zwnj in the keyword does not break detection`() {
        assertEquals("887766", OtpCode.from("کد فعال‌سازی حساب ۸۸۷۷۶۶"))
    }

    @Test
    fun `hamza and tatweel in the keyword do not break detection`() {
        assertEquals("778899", OtpCode.from("کد تأیید ۷۷۸۸۹۹"))
        assertEquals("1234", OtpCode.from("تـایـیـد 1234"))
    }

    @Test
    fun `english codes are detected`() {
        assertEquals("987654", OtpCode.from("Your verification code is 987654"))
        assertEquals("4321", OtpCode.from("OTP: 4321"))
    }

    @Test
    fun `keyword can follow the digits`() {
        assertEquals("5566", OtpCode.from("5566 رمز یک‌بار مصرف شما"))
    }

    @Test
    fun `digits without an otp keyword are not a code`() {
        assertNull(OtpCode.from("سلام، ساعت 1234 می‌بینمت"))
        assertNull(OtpCode.from("کد 123456789012345"))
        assertNull(OtpCode.from("رمز 123"))
        assertNull(OtpCode.from(""))
        assertNull(OtpCode.from(null))
    }

    @Test
    fun `phone numbers never become codes`() {
        assertNull(OtpCode.from("کد ۰۹۱۲۱۲۳۴۵۶۷ را ذخیره کنید"))
        assertNull(OtpCode.from("رمز تماس 09121234567"))
    }

    @Test
    fun `dates are not codes`() {
        assertNull(OtpCode.from("کد سفارش 1403/09/12"))
        assertNull(OtpCode.from("تایید ۱۴۰۳/۰۹/۱۲"))
    }

    @Test
    fun `discount and tracking numbers are rejected`() {
        assertNull(OtpCode.from("کد تخفیف: 1234"))
        assertNull(OtpCode.from("کد پیگیری 12345678"))
        assertNull(OtpCode.from("Use discount code 445566 at checkout"))
    }

    @Test
    fun `latin keywords must be whole words`() {
        // "spinning" contains "pin", and the opening time is not a code.
        assertNull(OtpCode.from("The spinning class starts at 1800"))
    }

    @Test
    fun `keyword must be near the digits`() {
        val far = "رمز " + "زیادی ".repeat(20) + "123456"
        assertNull(OtpCode.from(far))
    }

    @Test
    fun `the first convincing code wins`() {
        assertEquals("1111", OtpCode.from("کد پیگیری 9876543\nرمز ورود 1111"))
    }
}
