package com.homa.sms.util

enum class SmsEncoding { GSM7, UCS2 }

data class SmsAnalysis(
    val encoding: SmsEncoding,
    val length: Int,
    val segments: Int,
    val capacity: Int,
    val remaining: Int,
)

/**
 * Approximates Android's SMS segmentation. GSM-7 bodies use 160 characters
 * (153 in multipart); anything outside the GSM alphabet, including Persian,
 * uses UCS-2 with 70/67 UTF-16 units. GSM extension characters count as two.
 */
object SmsSegmenter {

    const val GSM_SINGLE = 160
    const val GSM_MULTI = 153
    const val UCS2_SINGLE = 70
    const val UCS2_MULTI = 67

    private const val GSM_BASIC =
        "@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?" +
            "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"

    private val gsmChars = GSM_BASIC.toSet()
    private val gsmExtensionChars = setOf('^', '{', '}', '[', ']', '~', '|', '€', '\\')

    fun analyze(body: String): SmsAnalysis {
        if (body.isEmpty()) {
            return SmsAnalysis(
                encoding = SmsEncoding.GSM7,
                length = 0,
                segments = 0,
                capacity = GSM_SINGLE,
                remaining = GSM_SINGLE,
            )
        }

        val gsmLength = gsmLength(body)
        return if (gsmLength != null) {
            analysis(SmsEncoding.GSM7, gsmLength, GSM_SINGLE, GSM_MULTI)
        } else {
            analysis(SmsEncoding.UCS2, body.length, UCS2_SINGLE, UCS2_MULTI)
        }
    }

    private fun gsmLength(body: String): Int? {
        var count = 0
        for (char in body) {
            if (char in gsmChars) {
                count++
            } else if (char in gsmExtensionChars) {
                count += 2
            } else {
                return null
            }
        }
        return count
    }

    private fun analysis(
        encoding: SmsEncoding,
        length: Int,
        singleLimit: Int,
        multipartLimit: Int,
    ): SmsAnalysis {
        val segments = if (length <= singleLimit) 1 else (length + multipartLimit - 1) / multipartLimit
        val partSize = if (segments <= 1) singleLimit else multipartLimit
        val capacity = segments * partSize
        return SmsAnalysis(
            encoding = encoding,
            length = length,
            segments = segments,
            capacity = capacity,
            remaining = (capacity - length).coerceAtLeast(0),
        )
    }
}
