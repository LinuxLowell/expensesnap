package com.expensesnap.app.currency

import com.expensesnap.app.data.Currency
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [ExchangeRateApi] backed by the open fawazahmed0/exchange-api dataset
 * (https://github.com/fawazahmed0/exchange-api): keyless, no signup, and
 * historical daily snapshots addressed by date in the URL.
 *
 * Chosen over the spec's example (api.frankfurter.dev) because Frankfurter
 * republishes only ECB reference rates, which do not include COP — one of
 * the three currencies this feature must support. This provider meets the
 * same bar: no API key/token and date-specific historical lookups.
 *
 * Privacy (FR-21): the request URL contains exactly a date and the base
 * currency code — see [rateUrl]. Nothing else is transmitted: GET only, no
 * body, no cookies, no identifying headers beyond what HTTPS requires.
 * A date with no published snapshot returns HTTP 404, surfaced as
 * [RateUnavailableException] so [CurrencyConverter] can walk back to the
 * most recent prior date.
 */
class CurrencyApiClient : ExchangeRateApi {

    override suspend fun fetchRate(date: LocalDate, base: Currency, quote: Currency): Double =
        withContext(Dispatchers.IO) {
            // Primary and mirror host serve identical snapshots; the mirror
            // is only tried when the primary is unreachable (not on 404 —
            // a missing date is missing on both).
            val body = try {
                httpGet(rateUrl(HOST_PRIMARY, date, base))
            } catch (e: RateUnavailableException) {
                throw e
            } catch (e: IOException) {
                httpGet(rateUrl(HOST_MIRROR, date, base))
            }
            parseRate(body, quote)
                ?: throw IOException("No ${quote.code} rate in response for ${base.code} on $date")
        }

    private fun httpGet(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.requestMethod = "GET"
            when (connection.responseCode) {
                HttpURLConnection.HTTP_OK ->
                    connection.inputStream.bufferedReader().use { it.readText() }
                HttpURLConnection.HTTP_NOT_FOUND ->
                    throw RateUnavailableException("No rate snapshot at $url")
                else -> throw IOException("HTTP ${connection.responseCode} from $url")
            }
        } catch (e: FileNotFoundException) {
            // HttpURLConnection can surface a 404 this way before
            // responseCode is consulted.
            throw RateUnavailableException("No rate snapshot at $url")
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val HOST_PRIMARY = "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api"
        private const val HOST_MIRROR_BASE = "https://%s.currency-api.pages.dev"
        private const val HOST_MIRROR = "mirror" // sentinel resolved in rateUrl
        private const val TIMEOUT_MS = 10_000

        /**
         * The complete request URL — auditable proof of what leaves the
         * device: a date and one currency code, nothing else.
         */
        fun rateUrl(host: String, date: LocalDate, base: Currency): String {
            val baseCode = base.code.lowercase(Locale.ROOT)
            return if (host == HOST_MIRROR) {
                String.format(HOST_MIRROR_BASE, date.toString()) + "/v1/currencies/$baseCode.json"
            } else {
                "$host@$date/v1/currencies/$baseCode.json"
            }
        }

        /**
         * Pulls the [quote] rate out of the snapshot JSON, e.g.
         * `{"date":"2026-07-17","eur":{"cop":4650.1,"usd":1.09,...}}`.
         * Hand-rolled (regex) so it stays JVM-pure and unit-testable —
         * org.json is stubbed out in local unit tests. Currency codes appear
         * exactly once as keys inside the base object, so a key match is
         * unambiguous.
         */
        fun parseRate(json: String, quote: Currency): Double? {
            val key = quote.code.lowercase(Locale.ROOT)
            return Regex(""""$key"\s*:\s*(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)""")
                .find(json)
                ?.groupValues?.get(1)
                ?.toDoubleOrNull()
        }
    }
}
