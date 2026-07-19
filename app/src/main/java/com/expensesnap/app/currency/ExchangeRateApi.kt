package com.expensesnap.app.currency

import com.expensesnap.app.data.Currency
import java.io.IOException
import java.time.LocalDate

/**
 * A source of historical exchange rates (FR-21). Implementations may ONLY
 * send the two currency codes and the date — never amounts, vendors,
 * receipts, or any other user data. That contract is what the Settings
 * disclosure promises the user.
 */
interface ExchangeRateApi {

    /**
     * The rate (units of [quote] per one [base]) published for exactly
     * [date].
     *
     * @throws RateUnavailableException no rate is published for that date
     *   (weekend/holiday) — the caller falls back to a prior date.
     * @throws IOException network failure (no connectivity, service down).
     */
    suspend fun fetchRate(date: LocalDate, base: Currency, quote: Currency): Double
}

/** The provider has no rate for the requested date (not a network failure). */
class RateUnavailableException(message: String) : Exception(message)
