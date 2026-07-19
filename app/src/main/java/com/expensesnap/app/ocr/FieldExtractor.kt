package com.expensesnap.app.ocr

import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Regex/heuristic parser that turns raw receipt OCR text into
 * [ExtractedFields] (FR-6). Pure JVM — no Android dependencies — so the
 * heuristics are unit-testable without an emulator.
 *
 * Extraction is best-effort by design: anything missed or wrong is corrected
 * on Phase 5's review screen.
 */
class FieldExtractor {

    /**
     * Extracts vendor/date/amount/payment. Category is not decided here:
     * [com.expensesnap.app.logic.CategoryClassifier] fills
     * [ExtractedFields.categoryId] from the user-editable keyword table
     * after extraction.
     */
    fun extract(rawText: String): ExtractedFields {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return ExtractedFields(
            vendor = extractVendor(lines),
            dateMillis = extractDateMillis(rawText),
            amount = extractAmount(lines),
            paymentMethod = extractPaymentMethod(rawText),
            // Always detected; consumers ignore it while multi-currency is
            // off, so feature-off behavior is unchanged (FR-20).
            currency = CurrencyDetector.detect(rawText),
        )
    }

    /**
     * Vendor = the first line near the top of the receipt that is mostly
     * letters and isn't a date, amount, or phone number. Receipt headers put
     * the store name first; addresses and register metadata are digit-heavy.
     */
    private fun extractVendor(lines: List<String>): String? =
        lines.take(VENDOR_SEARCH_DEPTH).firstOrNull { line ->
            val letters = line.count { it.isLetter() }
            val digits = line.count { it.isDigit() }
            letters >= 3 &&
                letters > digits &&
                !NUMERIC_DATE.containsMatchIn(line) &&
                !TEXT_DATE.containsMatchIn(line) &&
                !AMOUNT.containsMatchIn(line) &&
                !PHONE.containsMatchIn(line)
        }

    /**
     * First recognizable date in the text, as UTC-midnight epoch millis
     * (project-wide expense-date convention). Numeric dates are read as
     * US month/day/year since the app is USD-only.
     */
    private fun extractDateMillis(text: String): Long? {
        NUMERIC_DATE.findAll(text).forEach { match ->
            val (a, b, c) = match.destructured
            toLocalDate(year = c.toFourDigitYear(), month = a.toInt(), day = b.toInt())
                ?.let { return it.toUtcMidnightMillis() }
        }
        ISO_DATE.findAll(text).forEach { match ->
            val (y, m, d) = match.destructured
            toLocalDate(year = y.toInt(), month = m.toInt(), day = d.toInt())
                ?.let { return it.toUtcMidnightMillis() }
        }
        TEXT_DATE.findAll(text).forEach { match ->
            val month = MONTHS.indexOfFirst {
                match.groupValues[1].startsWith(it, ignoreCase = true)
            } + 1
            toLocalDate(
                year = match.groupValues[3].toFourDigitYear(),
                month = month,
                day = match.groupValues[2].toInt(),
            )?.let { return it.toUtcMidnightMillis() }
        }
        DAY_FIRST_TEXT_DATE.findAll(text).forEach { match ->
            val month = MONTHS.indexOfFirst {
                match.groupValues[2].startsWith(it, ignoreCase = true)
            } + 1
            toLocalDate(
                year = match.groupValues[3].toFourDigitYear(),
                month = month,
                day = match.groupValues[1].toInt(),
            )?.let { return it.toUtcMidnightMillis() }
        }
        return null
    }

    /**
     * Total amount: prefer the largest amount on a line mentioning
     * "total" / "amount due" / "balance due" (skipping "subtotal" lines),
     * falling back to the largest currency amount anywhere on the receipt.
     */
    private fun extractAmount(lines: List<String>): Double? {
        val totalLines = lines.filter { line ->
            val lower = line.lowercase()
            TOTAL_KEYWORDS.any { lower.contains(it) } && !lower.contains("subtotal")
        }
        return amountsIn(totalLines).maxOrNull() ?: amountsIn(lines).maxOrNull()
    }

    private fun amountsIn(lines: List<String>): List<Double> =
        lines.flatMap { line ->
            AMOUNT.findAll(line).mapNotNull { match ->
                match.groupValues[1].replace(",", "").toDoubleOrNull()
            }
        }.filter { it > 0.0 }

    private fun extractPaymentMethod(text: String): String? {
        val lower = text.lowercase()
        for ((keyword, canonical) in PAYMENT_KEYWORDS) {
            if (wordRegex(keyword).containsMatchIn(lower)) return canonical
        }
        return null
    }

    private fun toLocalDate(year: Int, month: Int, day: Int): LocalDate? =
        runCatching { LocalDate.of(year, month, day) }.getOrNull()

    private fun LocalDate.toUtcMidnightMillis(): Long =
        atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun String.toFourDigitYear(): Int =
        toInt().let { if (it < 100) 2000 + it else it }

    private fun wordRegex(word: String): Regex =
        Regex("\\b${Regex.escape(word)}\\b", RegexOption.IGNORE_CASE)

    private companion object {
        const val VENDOR_SEARCH_DEPTH = 8

        val NUMERIC_DATE = Regex("""\b(\d{1,2})[/\-.](\d{1,2})[/\-.](\d{2}|\d{4})\b""")
        val ISO_DATE = Regex("""\b(\d{4})-(\d{1,2})-(\d{1,2})\b""")
        val MONTHS = listOf(
            "jan", "feb", "mar", "apr", "may", "jun",
            "jul", "aug", "sep", "oct", "nov", "dec",
        )
        val MONTH_PATTERN =
            "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|" +
                "jul(?:y)?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
        val TEXT_DATE = Regex(
            """\b$MONTH_PATTERN\.?\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{2}|\d{4})\b""",
            RegexOption.IGNORE_CASE,
        )
        val DAY_FIRST_TEXT_DATE = Regex(
            """\b(\d{1,2})(?:st|nd|rd|th)?\s+$MONTH_PATTERN\.?,?\s+(\d{2}|\d{4})\b""",
            RegexOption.IGNORE_CASE,
        )

        val AMOUNT = Regex("""(?:\$|USD)?\s*(\d{1,3}(?:,\d{3})*\.\d{2}|\d+\.\d{2})\b""")
        val TOTAL_KEYWORDS = listOf("total", "amount due", "balance due")

        val PHONE = Regex("""\(?\d{3}\)?[-.\s]\d{3}[-.\s]\d{4}""")

        /** Keyword -> canonical payment-method label. Order = priority. */
        val PAYMENT_KEYWORDS = listOf(
            "visa" to "Visa",
            "mastercard" to "Mastercard",
            "master card" to "Mastercard",
            "amex" to "Amex",
            "american express" to "Amex",
            "discover" to "Discover",
            "debit" to "Debit",
            "credit" to "Credit",
            "cash" to "Cash",
        )
    }
}
