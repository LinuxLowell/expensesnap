package com.expensesnap.app.ocr

import com.expensesnap.app.data.Currency

/**
 * Best-effort currency detection from receipt text (FR-20). Pure JVM.
 *
 * Deliberately conservative: it only answers when the text carries
 * unambiguous evidence — an ISO code (USD/EUR/COP), a distinctive symbol
 * (€), or a qualified dollar sign (US$, COL$). A bare "$" proves nothing
 * (USD and COP receipts both use it), so it returns null and the review
 * screen makes the user choose. Guessing wrong here would silently corrupt
 * dashboard totals; asking costs one tap.
 */
object CurrencyDetector {

    /** The receipt's currency, or null when unknown/ambiguous. */
    fun detect(rawText: String): Currency? {
        if (rawText.isBlank()) return null
        val evidence = buildSet {
            if (EUR_MARKERS.containsMatchIn(rawText)) add(Currency.EUR)
            if (COP_MARKERS.containsMatchIn(rawText)) add(Currency.COP)
            if (USD_MARKERS.containsMatchIn(rawText)) add(Currency.USD)
        }
        // Exactly one currency in evidence, or no answer: conflicting
        // markers are just as ambiguous as a bare "$".
        return evidence.singleOrNull()
    }

    private val EUR_MARKERS = Regex("""€|\bEUR\b""", RegexOption.IGNORE_CASE)

    // COL$ is the conventional disambiguated peso sign; "COP" the ISO code.
    private val COP_MARKERS = Regex("""\bCOP\b|COL[$]""", RegexOption.IGNORE_CASE)

    // US$ / U$S are the disambiguated dollar signs; a bare "$" is NOT USD
    // evidence — Colombian receipts use it identically.
    private val USD_MARKERS = Regex("""\bUSD\b|US[$]|U[$]S""", RegexOption.IGNORE_CASE)
}
