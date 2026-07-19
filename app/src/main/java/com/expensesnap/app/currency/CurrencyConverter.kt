package com.expensesnap.app.currency

import com.expensesnap.app.data.AppSettings
import com.expensesnap.app.data.Currency
import com.expensesnap.app.data.ExchangeRateDao
import com.expensesnap.app.data.ExchangeRateEntity
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Converts expense amounts into the primary currency (FR-21) using the rate
 * for the TRANSACTION date — never "today's" rate.
 *
 * Order of resolution:
 *  1. Online-conversion toggle off -> [Outcome.Disabled] immediately: no
 *     cache read, no network. Conversion is unavailable and the caller must
 *     say so (never silently fail).
 *  2. Local cache ([ExchangeRateDao]) hit for the exact transaction date ->
 *     converted offline, no network.
 *  3. Fetch from [ExchangeRateApi] for the transaction date; if that date
 *     has no published rate (weekend/holiday), walk back day by day (up to
 *     [MAX_FALLBACK_DAYS]) to the most recent prior published rate. The
 *     result is cached under the requested date and labeled with the
 *     rate's actual date.
 *  4. Network failure -> [Outcome.Failed]; the caller stores the expense
 *     with its original amount/currency only.
 */
class CurrencyConverter(
    private val rateDao: ExchangeRateDao,
    private val api: ExchangeRateApi,
    private val settingsProvider: () -> AppSettings,
) {

    sealed interface Outcome {
        /** Rate found; all four values go onto the expense record verbatim. */
        data class Converted(
            val convertedAmount: Double,
            val rate: Double,
            /** UTC-midnight millis of the date the rate was published for. */
            val rateDateMillis: Long,
            /** True when a weekend/holiday forced a prior date's rate. */
            val usedFallbackDate: Boolean,
        ) : Outcome

        /** Online conversion is switched off — rates cannot be fetched. */
        data object Disabled : Outcome

        /** Lookup failed (no connectivity / service down / no rate found). */
        data object Failed : Outcome
    }

    /**
     * Converts [amount] from [from] into [to] using the rate for the
     * transaction date [dateMillis] (UTC-midnight millis). Callers handle
     * the from == to case themselves; no conversion record is stored for it.
     */
    suspend fun convert(amount: Double, from: Currency, to: Currency, dateMillis: Long): Outcome {
        if (!settingsProvider().onlineConversionEnabled) return Outcome.Disabled

        rateDao.get(dateMillis, from.code, to.code)?.let { cached ->
            return Outcome.Converted(
                convertedAmount = amount * cached.rate,
                rate = cached.rate,
                rateDateMillis = cached.rateDate,
                usedFallbackDate = cached.rateDate != dateMillis,
            )
        }

        val requestedDate = Instant.ofEpochMilli(dateMillis).atOffset(ZoneOffset.UTC).toLocalDate()
        for (daysBack in 0..MAX_FALLBACK_DAYS) {
            val candidate = requestedDate.minusDays(daysBack.toLong())
            val rate = try {
                api.fetchRate(candidate, from, to)
            } catch (e: RateUnavailableException) {
                continue // no rate published that day; try the day before
            } catch (e: IOException) {
                return Outcome.Failed
            }
            val rateDateMillis = candidate.toUtcMidnightMillis()
            rateDao.insert(
                ExchangeRateEntity(
                    requestDate = dateMillis,
                    base = from.code,
                    quote = to.code,
                    rate = rate,
                    rateDate = rateDateMillis,
                )
            )
            return Outcome.Converted(
                convertedAmount = amount * rate,
                rate = rate,
                rateDateMillis = rateDateMillis,
                usedFallbackDate = daysBack > 0,
            )
        }
        return Outcome.Failed
    }

    companion object {
        /**
         * How far back to look for a published rate. A week comfortably
         * covers weekends plus multi-day holidays; anything older than that
         * is a data problem, not a calendar gap.
         */
        const val MAX_FALLBACK_DAYS = 7

        private fun LocalDate.toUtcMidnightMillis(): Long =
            atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
}
