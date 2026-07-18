package com.expensesnap.app.ocr

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldExtractorTest {

    private val extractor = FieldExtractor()

    private fun utcMillis(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun fullReceipt_extractsAllFiveFields() {
        val text = """
            CORNER MARKET
            123 Main Street
            Springfield, IL 62704
            (555) 123-4567

            07/10/2026 14:32

            Milk            3.49
            Bread           2.99
            Eggs            5.25
            SUBTOTAL       11.73
            TAX             0.94
            TOTAL         ${'$'}12.67

            VISA ****1234
            Thank you for shopping!
        """.trimIndent()

        val fields = extractor.extract(text)

        assertEquals("CORNER MARKET", fields.vendor)
        assertEquals(utcMillis(2026, 7, 10), fields.dateMillis)
        assertEquals(12.67, fields.amount!!, 0.001)
        // Category is CategoryClassifier's job now, not the extractor's.
        assertNull(fields.categoryId)
        assertEquals("Visa", fields.paymentMethod)
    }

    @Test
    fun vendor_skipsLeadingDateAndNumericLines() {
        val text = """
            07/10/2026
            1234 5678
            JOE'S DINER
            TOTAL 5.00
        """.trimIndent()

        assertEquals("JOE'S DINER", extractor.extract(text).vendor)
    }

    @Test
    fun date_parsesMonthNameFormat() {
        val fields = extractor.extract("Receipt date: Jul 10, 2026")
        assertEquals(utcMillis(2026, 7, 10), fields.dateMillis)
    }

    @Test
    fun date_parsesDayFirstMonthNameFormat() {
        val fields = extractor.extract("10 July 2026")
        assertEquals(utcMillis(2026, 7, 10), fields.dateMillis)
    }

    @Test
    fun date_parsesIsoFormat() {
        val fields = extractor.extract("2026-07-10 receipt")
        assertEquals(utcMillis(2026, 7, 10), fields.dateMillis)
    }

    @Test
    fun date_parsesTwoDigitYearAsUsMonthDay() {
        val fields = extractor.extract("7/10/26")
        assertEquals(utcMillis(2026, 7, 10), fields.dateMillis)
    }

    @Test
    fun date_invalidCalendarDateIgnored() {
        val fields = extractor.extract("13/45/2026 and then 07/10/2026")
        assertEquals(utcMillis(2026, 7, 10), fields.dateMillis)
    }

    @Test
    fun amount_prefersTotalLineOverLargerItemAmounts() {
        val text = """
            Widget A       19.99
            Discount       -5.00
            SUBTOTAL       19.99
            TOTAL           5.00
        """.trimIndent()

        assertEquals(5.00, extractor.extract(text).amount!!, 0.001)
    }

    @Test
    fun amount_fallsBackToLargestWhenNoTotalKeyword() {
        val text = """
            Item one 4.25
            Item two 17.80
            Item three 3.10
        """.trimIndent()

        assertEquals(17.80, extractor.extract(text).amount!!, 0.001)
    }

    @Test
    fun amount_parsesThousandsSeparator() {
        val fields = extractor.extract("TOTAL ${'$'}1,234.56")
        assertEquals(1234.56, fields.amount!!, 0.001)
    }

    @Test
    fun payment_matchesCashKeyword() {
        val fields = extractor.extract("PAID CASH - CHANGE 0.50")
        assertEquals("Cash", fields.paymentMethod)
    }

    @Test
    fun emptyText_yieldsEmptyFields() {
        val fields = extractor.extract("")
        assertTrue(fields.isEmpty)
    }
}
