package com.expensesnap.app.share

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeCategoryKeywordDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.CategoryKeywordEntity
import com.expensesnap.app.logic.CategoryClassifier
import com.expensesnap.app.ocr.ExtractionResult
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareIntentHandlerTest {

    // Classification runs against the keyword table exactly as in the app.
    private val categoryDao = FakeCategoryDao()
    private val keywordDao = FakeCategoryKeywordDao()
    private val handler = ShareIntentHandler(
        classifyCategory = CategoryClassifier(categoryDao, keywordDao)::classifyToCategoryId,
    )

    init {
        runBlocking {
            categoryDao.insertAll(
                listOf(
                    CategoryEntity(id = "cat-groceries", name = "Groceries"),
                    CategoryEntity(id = "cat-travel", name = "Travel"),
                    CategoryEntity(id = "cat-dining", name = "Dining"),
                )
            )
            keywordDao.insertAll(
                listOf(
                    CategoryKeywordEntity(categoryId = "cat-groceries", keyword = "fresh foods"),
                    CategoryKeywordEntity(categoryId = "cat-travel", keyword = "airways"),
                    CategoryKeywordEntity(categoryId = "cat-dining", keyword = "cafe"),
                )
            )
        }
    }

    private fun utcMillis(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun success(result: ExtractionResult) =
        (result as ExtractionResult.Success).fields

    @Test
    fun plainTextReceiptEmail_extractsAllFields() = runBlocking<Unit> {
        val text = """
            Fresh Foods Market
            Order Confirmation
            Date: 07/08/2026
            Subtotal: ${'$'}54.10
            Tax: ${'$'}4.33
            Total: ${'$'}58.43
            Paid with Visa ending 4242
        """.trimIndent()

        val fields = success(handler.extract(text, htmlText = null))

        assertEquals("Fresh Foods Market", fields.vendor)
        assertEquals(utcMillis(2026, 7, 8), fields.dateMillis)
        assertEquals(58.43, fields.amount!!, 0.001)
        assertEquals("cat-groceries", fields.categoryId)
        assertEquals("Visa", fields.paymentMethod)
    }

    @Test
    fun htmlReceiptEmail_isStrippedAndExtracted() = runBlocking<Unit> {
        val html = """
            <html><head><style>body { color: #333; }</style></head>
            <body>
              <div>Skyline Airways</div>
              <p>Thanks for your purchase!</p>
              <table>
                <tr><td>Date</td><td>July 9, 2026</td></tr>
                <tr><td>Subtotal</td><td>${'$'}180.00</td></tr>
                <tr><td>Total</td><td>${'$'}199.99</td></tr>
              </table>
              <p>Charged to Mastercard &#8226;&#8226;&#8226;&#8226; 1234</p>
            </body></html>
        """.trimIndent()

        val fields = success(handler.extract(plainText = null, htmlText = html))

        assertEquals("Skyline Airways", fields.vendor)
        assertEquals(utcMillis(2026, 7, 9), fields.dateMillis)
        assertEquals(199.99, fields.amount!!, 0.001)
        assertEquals("cat-travel", fields.categoryId)
        assertEquals("Mastercard", fields.paymentMethod)
    }

    @Test
    fun htmlSmuggledIntoPlainTextExtra_isDetectedAndStripped() = runBlocking<Unit> {
        val text = "<div>Corner Cafe</div><br>Total: ${'$'}9.50<br>06/30/2026"

        val fields = success(handler.extract(text, htmlText = null))

        assertEquals("Corner Cafe", fields.vendor)
        assertEquals(9.50, fields.amount!!, 0.001)
        assertEquals(utcMillis(2026, 6, 30), fields.dateMillis)
        assertEquals("cat-dining", fields.categoryId)
    }

    @Test
    fun summaryOnlyPlainText_fallsBackToHtmlBody() = runBlocking<Unit> {
        val plain = "You have a new receipt from Fresh Foods Market"
        val html = "<p>Fresh Foods Market</p><p>07/08/2026</p><p>Total ${'$'}58.43</p>"

        val fields = success(handler.extract(plain, html))

        assertEquals(58.43, fields.amount!!, 0.001)
        assertEquals(utcMillis(2026, 7, 8), fields.dateMillis)
    }

    @Test
    fun nonReceiptEmail_yieldsErrorNoDataFound() = runBlocking<Unit> {
        val text = "Hey, are we still on for lunch tomorrow? Let me know. - Sam"

        assertEquals(
            ExtractionResult.ErrorNoDataFound,
            handler.extract(text, htmlText = null),
        )
    }

    @Test
    fun missingOrBlankText_yieldsErrorNoDataFound() = runBlocking<Unit> {
        assertEquals(
            ExtractionResult.ErrorNoDataFound,
            handler.extract(plainText = null, htmlText = null),
        )
        assertEquals(
            ExtractionResult.ErrorNoDataFound,
            handler.extract(plainText = "   ", htmlText = "\n"),
        )
    }

    @Test
    fun htmlToText_keepsTableRowsAsSingleLines_andDecodesEntities() = runBlocking<Unit> {
        val html = "<script>track();</script><!-- hi -->" +
            "<table><tr><td>Total</td><td>&#36;12.67</td></tr></table>" +
            "<p>Smith &amp; Sons&nbsp;Hardware</p>"

        val text = handler.htmlToText(html)
        val lines = text.lines()

        assertEquals(listOf("Total ${'$'}12.67", "Smith & Sons Hardware"), lines)
        assertTrue(!text.contains("track"))
    }
}
