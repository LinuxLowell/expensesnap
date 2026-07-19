package com.expensesnap.app.currency

import com.expensesnap.app.FakeExchangeRateApi
import com.expensesnap.app.FakeExchangeRateDao
import com.expensesnap.app.data.AppSettings
import com.expensesnap.app.data.Currency
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrencyConverterTest {

    private val rateDao = FakeExchangeRateDao()

    // Tuesday 2026-07-14 and the Friday before the weekend of the 11th/12th.
    private val tuesday = LocalDate.of(2026, 7, 14)
    private val sunday = LocalDate.of(2026, 7, 12)
    private val friday = LocalDate.of(2026, 7, 10)

    private fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun converter(
        api: FakeExchangeRateApi,
        settings: AppSettings = AppSettings(onlineConversionEnabled = true),
    ) = CurrencyConverter(rateDao, api) { settings }

    /**
     * FR-21: conversion uses the rate for the TRANSACTION date — the API is
     * asked for exactly that date, not "latest".
     */
    @Test
    fun convert_usesTransactionDateRate() = runTest {
        val api = FakeExchangeRateApi(rates = mapOf(tuesday to 1.10))
        val outcome = converter(api).convert(100.0, Currency.EUR, Currency.USD, tuesday.millis())

        val converted = outcome as CurrencyConverter.Outcome.Converted
        assertEquals(110.0, converted.convertedAmount, 1e-9)
        assertEquals(1.10, converted.rate, 1e-9)
        assertEquals(tuesday.millis(), converted.rateDateMillis)
        assertFalse(converted.usedFallbackDate)
        assertEquals(listOf(tuesday), api.requestedDates)
    }

    /**
     * FR-21: no rate published on the transaction date (weekend) — fall back
     * to the most recent prior date with one, and label the result with the
     * fallback date.
     */
    @Test
    fun convert_onWeekend_fallsBackToMostRecentPriorRate_andLabelsIt() = runTest {
        val api = FakeExchangeRateApi(rates = mapOf(friday to 1.08))
        val outcome = converter(api).convert(50.0, Currency.EUR, Currency.USD, sunday.millis())

        val converted = outcome as CurrencyConverter.Outcome.Converted
        assertEquals(54.0, converted.convertedAmount, 1e-9)
        assertTrue("fallback must be labeled", converted.usedFallbackDate)
        assertEquals(friday.millis(), converted.rateDateMillis)
        // Walked back day by day: Sunday, Saturday, then Friday hit.
        assertEquals(listOf(sunday, sunday.minusDays(1), friday), api.requestedDates)
    }

    /**
     * FR-21: with the online toggle OFF, conversion is unavailable — and
     * provably no network is touched (zero API calls).
     */
    @Test
    fun convert_withOnlineToggleOff_isDisabled_andNeverCallsApi() = runTest {
        val api = FakeExchangeRateApi(rates = mapOf(tuesday to 1.10))
        val outcome = converter(api, AppSettings(onlineConversionEnabled = false))
            .convert(100.0, Currency.EUR, Currency.USD, tuesday.millis())

        assertEquals(CurrencyConverter.Outcome.Disabled, outcome)
        assertEquals(0, api.callCount)
    }

    /** FR-21: a fetched rate is cached; the repeat lookup does not re-query. */
    @Test
    fun convert_secondLookupSameDateAndPair_hitsCacheNotNetwork() = runTest {
        val api = FakeExchangeRateApi(rates = mapOf(tuesday to 1.10))
        val converter = converter(api)

        converter.convert(100.0, Currency.EUR, Currency.USD, tuesday.millis())
        val second = converter.convert(200.0, Currency.EUR, Currency.USD, tuesday.millis())

        assertEquals(1, api.callCount)
        assertEquals(
            220.0,
            (second as CurrencyConverter.Outcome.Converted).convertedAmount,
            1e-9,
        )
    }

    /**
     * The cache preserves the fallback label: a weekend conversion repeated
     * offline still reports the Friday rate date.
     */
    @Test
    fun cachedFallbackRate_staysLabeledAsFallback() = runTest {
        val api = FakeExchangeRateApi(rates = mapOf(friday to 1.08))
        val converter = converter(api)

        converter.convert(50.0, Currency.EUR, Currency.USD, sunday.millis())
        api.failWith = IOException("offline now") // network gone; cache must carry it
        val second = converter.convert(75.0, Currency.EUR, Currency.USD, sunday.millis())

        val converted = second as CurrencyConverter.Outcome.Converted
        assertTrue(converted.usedFallbackDate)
        assertEquals(friday.millis(), converted.rateDateMillis)
    }

    /** FR-21: network failure -> Failed, so the caller stores original-only. */
    @Test
    fun convert_onNetworkFailure_returnsFailed() = runTest {
        val api = FakeExchangeRateApi(failWith = IOException("airplane mode"))
        val outcome = converter(api).convert(100.0, Currency.EUR, Currency.USD, tuesday.millis())

        assertEquals(CurrencyConverter.Outcome.Failed, outcome)
    }

    /** No published rate within the whole fallback window -> Failed, not a stale guess. */
    @Test
    fun convert_noRateWithinFallbackWindow_returnsFailed() = runTest {
        val api = FakeExchangeRateApi(rates = emptyMap())
        val outcome = converter(api).convert(100.0, Currency.EUR, Currency.USD, tuesday.millis())

        assertEquals(CurrencyConverter.Outcome.Failed, outcome)
        assertEquals(CurrencyConverter.MAX_FALLBACK_DAYS + 1, api.callCount)
    }
}
