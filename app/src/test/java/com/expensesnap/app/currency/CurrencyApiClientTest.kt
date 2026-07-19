package com.expensesnap.app.currency

import com.expensesnap.app.data.Currency
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure parts of the rate client: snapshot parsing and — because it IS the
 * privacy contract — the exact request URL.
 */
class CurrencyApiClientTest {

    @Test
    fun parseRate_extractsQuoteFromSnapshot() {
        val json = """{"date":"2026-07-17","eur":{"aed":4.27,"cop":4650.13,"usd":1.0932}}"""
        assertEquals(1.0932, CurrencyApiClient.parseRate(json, Currency.USD)!!, 1e-9)
        assertEquals(4650.13, CurrencyApiClient.parseRate(json, Currency.COP)!!, 1e-9)
    }

    @Test
    fun parseRate_handlesScientificNotationAndWhitespace(){
        val json = """{ "usd" : { "cop" : 4.65013E3 } }"""
        assertEquals(4650.13, CurrencyApiClient.parseRate(json, Currency.COP)!!, 1e-6)
    }

    @Test
    fun parseRate_missingQuote_returnsNull() {
        val json = """{"date":"2026-07-17","eur":{"usd":1.0932}}"""
        assertNull(CurrencyApiClient.parseRate(json, Currency.COP))
    }

    /**
     * FR-21 privacy contract: the request URL — the entire transmission —
     * contains exactly a date and a currency code. Any change here must be
     * reflected in the Settings disclosure text.
     */
    @Test
    fun rateUrl_containsOnlyDateAndCurrencyCode() {
        val url = CurrencyApiClient.rateUrl(
            "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api",
            LocalDate.of(2026, 7, 14),
            Currency.EUR,
        )
        assertEquals(
            "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@2026-07-14" +
                "/v1/currencies/eur.json",
            url,
        )
        assertTrue(url.startsWith("https://"))
    }
}
