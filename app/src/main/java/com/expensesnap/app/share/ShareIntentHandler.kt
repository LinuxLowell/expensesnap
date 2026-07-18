package com.expensesnap.app.share

import android.content.Intent
import com.expensesnap.app.ocr.ExtractionResult
import com.expensesnap.app.ocr.FieldExtractor

/**
 * Turns a shared email (ACTION_SEND / ACTION_SEND_MULTIPLE with text/plain or
 * text/html) into an [ExtractionResult] (FR-3). The text is already
 * machine-readable, so it goes straight to Phase 4's [FieldExtractor] with no
 * OCR step — and the content never leaves the process (NFR-1).
 *
 * Everything below [handle] is Intent-free so the parsing heuristics stay
 * JVM-unit-testable.
 */
class ShareIntentHandler(
    private val fieldExtractor: FieldExtractor = FieldExtractor(),
    /**
     * Categorizes the winning candidate text (vendor, full text) -> category
     * id or null. Injected as a lambda (the real app passes
     * [com.expensesnap.app.logic.CategoryClassifier.classifyToCategoryId])
     * so the parsing heuristics stay JVM-unit-testable without DAOs.
     */
    private val classifyCategory: suspend (vendorName: String?, text: String) -> String? =
        { _, _ -> null },
) {

    /** Reads the shared text out of [intent] and attempts extraction. */
    suspend fun handle(intent: Intent): ExtractionResult = extract(
        plainText = textExtra(intent, Intent.EXTRA_TEXT),
        htmlText = textExtra(intent, Intent.EXTRA_HTML_TEXT),
    )

    /**
     * Extraction over the shared bodies: plain text is tried first; if it
     * holds no expense data the stripped HTML body is tried, since some mail
     * apps put only a summary line in EXTRA_TEXT while the receipt table
     * lives in EXTRA_HTML_TEXT.
     */
    suspend fun extract(
        plainText: String?,
        htmlText: String?,
    ): ExtractionResult {
        val candidates = listOfNotNull(
            plainText?.takeIf { it.isNotBlank() }
                ?.let { if (HTML_TAG.containsMatchIn(it)) htmlToText(it) else it },
            htmlText?.takeIf { it.isNotBlank() }?.let { htmlToText(it) },
        )
        for (text in candidates) {
            val fields = fieldExtractor.extract(text)
            // Same bar as photo extraction: a vendor guess alone is not
            // expense data — an amount or a date is required before the
            // review screen is offered (FR-4: no partial/garbage record).
            if (fields.amount != null || fields.dateMillis != null) {
                return ExtractionResult.Success(
                    fields.copy(categoryId = classifyCategory(fields.vendor, text)),
                )
            }
        }
        return ExtractionResult.ErrorNoDataFound
    }

    /**
     * Reduces an HTML email body to line-oriented plain text the
     * [FieldExtractor] heuristics understand: block elements and <br> become
     * newlines, table cells stay on one line (so a "Total | $12.67" row reads
     * as one line), script/style/comments are dropped, entities are decoded.
     */
    fun htmlToText(html: String): String {
        val stripped = html
            .replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1\\s*>"), " ")
            .replace(Regex("(?s)<!--.*?-->"), " ")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|tr|li|h[1-6]|table|ul|ol|blockquote|title)\\s*>"), "\n")
            .replace(Regex("(?i)</t[dh]\\s*>"), " ")
            .replace(Regex("<[^>]*>"), " ")
        return decodeEntities(stripped)
            .lines()
            .map { it.replace(Regex("[ \t\u00A0]+"), " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private fun decodeEntities(text: String): String = text
        .replace(Regex("&#x([0-9a-fA-F]{1,6});")) {
            String(Character.toChars(it.groupValues[1].toInt(16)))
        }
        .replace(Regex("&#(\\d{1,7});")) {
            String(Character.toChars(it.groupValues[1].toInt()))
        }
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    /**
     * ACTION_SEND carries a CharSequence; ACTION_SEND_MULTIPLE may carry a
     * CharSequence list. Bundle's typed getters return null on a type
     * mismatch, so both are probed safely.
     */
    private fun textExtra(intent: Intent, key: String): String? {
        intent.getCharSequenceArrayListExtra(key)?.let { list ->
            return list.filterNotNull().joinToString("\n\n").ifBlank { null }
        }
        return intent.getCharSequenceExtra(key)?.toString()?.ifBlank { null }
    }

    private companion object {
        /** Mail apps sometimes put markup straight into EXTRA_TEXT. */
        val HTML_TAG = Regex("(?i)</?[a-z][a-z0-9]*(\\s[^>]*)?>")
    }
}
