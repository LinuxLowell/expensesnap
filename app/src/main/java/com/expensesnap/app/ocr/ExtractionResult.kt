package com.expensesnap.app.ocr

/**
 * Structured fields pulled out of a receipt's OCR text (FR-6). Every field is
 * optional — Phase 5's review screen lets the user fill or correct anything
 * the heuristics missed.
 */
data class ExtractedFields(
    val vendor: String? = null,
    /** UTC-midnight epoch millis of the receipt's calendar date. */
    val dateMillis: Long? = null,
    val amount: Double? = null,
    val categoryId: String? = null,
    val paymentMethod: String? = null,
) {
    val isEmpty: Boolean
        get() = vendor == null && dateMillis == null && amount == null &&
            categoryId == null && paymentMethod == null
}

/**
 * Outcome of the OCR + field-extraction pipeline — one success state and
 * three distinct error states as required by FR-8.
 */
sealed interface ExtractionResult {
    /** At least one field was extracted; the rest are user-editable in review. */
    data class Success(val fields: ExtractedFields) : ExtractionResult

    /** OCR ran but the image contained no extractable expense data (FR-4/FR-8). */
    data object ErrorNoDataFound : ExtractionResult

    /** OCR crashed, the image could not be read, or extraction timed out. */
    data object ErrorScanFailed : ExtractionResult

    /** The image was too blurry for OCR to read reliably. */
    data object ErrorBlurry : ExtractionResult
}
