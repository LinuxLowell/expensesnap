package com.expensesnap.app.currency

import com.expensesnap.app.data.Currency
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The conversion columns to store on an expense record, plus an optional
 * user-facing notice. One shared implementation so review, manual entry, and
 * edit all convert (and word their messaging) identically.
 */
data class ConversionFields(
    val convertedAmount: Double? = null,
    val convertedTo: String? = null,
    val conversionRate: Double? = null,
    val rateDate: Long? = null,
    /**
     * Shown to the user after saving (FR-21: a skipped or fallback
     * conversion is never silent). Null when there is nothing to say.
     */
    val notice: String? = null,
)

private val NOTICE_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy")

private fun formatNoticeDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC).toLocalDate().format(NOTICE_DATE)

/**
 * Resolves the conversion columns for saving an [amount] in [currency] dated
 * [dateMillis], given the primary currency [primary]. Same-currency expenses
 * store no conversion. A failed or unavailable conversion still lets the
 * save proceed — the record keeps its original amount/currency and the
 * notice tells the user why and what to do (FR-21).
 */
suspend fun CurrencyConverter.resolveForSave(
    amount: Double,
    currency: Currency,
    primary: Currency,
    dateMillis: Long,
): ConversionFields {
    if (currency == primary) return ConversionFields()
    return when (val outcome = convert(amount, currency, primary, dateMillis)) {
        is CurrencyConverter.Outcome.Converted -> ConversionFields(
            convertedAmount = outcome.convertedAmount,
            convertedTo = primary.code,
            conversionRate = outcome.rate,
            rateDate = outcome.rateDateMillis,
            notice = if (outcome.usedFallbackDate) {
                "Converted to ${primary.code} using the rate from " +
                    "${formatNoticeDate(outcome.rateDateMillis)} — the most recent " +
                    "rate available before the receipt date."
            } else {
                null
            },
        )

        CurrencyConverter.Outcome.Disabled -> ConversionFields(
            notice = conversionDisabledMessage(currency, primary),
        )

        CurrencyConverter.Outcome.Failed -> ConversionFields(
            notice = "Saved in ${currency.code} only — the exchange rate couldn't be " +
                "fetched (offline or the rate service is unavailable). Open the " +
                "expense later to retry or enter a rate manually.",
        )
    }
}

/**
 * FR-21 messaging for the online-conversion toggle being off. Also shown
 * inline on the forms before saving, so the wording lives here once.
 */
fun conversionDisabledMessage(currency: Currency, primary: Currency): String =
    "Saved in ${currency.code} only — exchange rates can't be fetched because " +
        "online currency conversion is turned off. Enable it in Settings to " +
        "convert amounts to ${primary.code}."
