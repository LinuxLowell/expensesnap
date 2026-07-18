package com.expensesnap.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.expensesnap.app.ExpenseSnapApplication
import com.expensesnap.app.logic.CategoryClassifier
import com.expensesnap.app.ocr.ExtractedFields
import com.expensesnap.app.ocr.ExtractionResult
import com.expensesnap.app.ocr.FieldExtractor
import com.expensesnap.app.ocr.OcrEngine
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Orchestrates the receipt-extraction pipeline (FR-6, FR-8):
 * OcrEngine -> FieldExtractor -> CategoryClassifier -> [ExtractionResult],
 * entirely off the main thread. A stuck OCR call is abandoned after
 * [timeoutMillis] and surfaces as [ExtractionResult.ErrorScanFailed] instead
 * of hanging the UI (NFR-4).
 */
class ExtractionViewModel(
    private val classifier: CategoryClassifier,
    private val recognize: (imagePath: String) -> OcrEngine.OcrOutput,
    private val fieldExtractor: FieldExtractor = FieldExtractor(),
    private val ocrDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val timeoutMillis: Long = EXTRACTION_TIMEOUT_MILLIS,
) : ViewModel() {

    sealed interface UiState {
        data object Idle : UiState
        data object InProgress : UiState
        data class Done(val imagePath: String, val result: ExtractionResult) : UiState
    }

    private val _state = MutableStateFlow<UiState>(UiState.Idle)
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** Image currently owned by the extraction flow, until saved or abandoned. */
    private var pendingImagePath: String? = null

    /** Kicks off extraction for a validated capture; result lands in [state]. */
    fun startExtraction(imagePath: String) {
        pendingImagePath = imagePath
        _state.value = UiState.InProgress
        viewModelScope.launch {
            _state.value = UiState.Done(imagePath, extract(imagePath))
        }
    }

    fun reset() {
        pendingImagePath = null
        _state.value = UiState.Idle
    }

    /**
     * Leaves the flow without saving (retake / manual-entry fallback /
     * cancel): deletes the pending receipt image (FR-12) and resets.
     * The saved-expense path deletes via ReviewViewModel instead.
     */
    fun abandon() {
        pendingImagePath?.let { File(it).delete() }
        reset()
    }

    /**
     * Runs OCR + field extraction. The blocking native OCR call runs in its
     * own job so the timeout can fire even if Tesseract never returns —
     * the orphaned call's result is simply discarded.
     */
    suspend fun extract(imagePath: String): ExtractionResult {
        val ocrJob = viewModelScope.async(ocrDispatcher) {
            val output = recognize(imagePath)
            val fields = fieldExtractor.extract(output.text)
            // Category comes from the user-editable keyword table, keyed on
            // the extracted vendor plus the full OCR text.
            toResult(
                output,
                fields.copy(
                    categoryId = classifier.classifyToCategoryId(fields.vendor, output.text),
                ),
            )
        }
        return try {
            withTimeoutOrNull(timeoutMillis) { ocrJob.await() }
                ?: ExtractionResult.ErrorScanFailed.also { ocrJob.cancel() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // OCR init/decode failure surfaces via await() rethrowing.
            ExtractionResult.ErrorScanFailed
        }
    }

    private fun toResult(
        output: OcrEngine.OcrOutput,
        fields: ExtractedFields,
    ): ExtractionResult = when {
        output.text.isBlank() -> ExtractionResult.ErrorNoDataFound
        output.meanConfidence < BLURRY_CONFIDENCE_THRESHOLD -> ExtractionResult.ErrorBlurry
        // A vendor guess alone (any first text line) is not expense data:
        // require at least an amount or a date to count as extractable.
        fields.amount == null && fields.dateMillis == null -> ExtractionResult.ErrorNoDataFound
        else -> ExtractionResult.Success(fields)
    }

    companion object {
        /** Extraction budget before surfacing ErrorScanFailed (spec: ~8s). */
        const val EXTRACTION_TIMEOUT_MILLIS = 8_000L

        /**
         * Text recognized below this mean confidence (0-100) is treated as an
         * unreadably blurry image. Capture-time Laplacian validation is the
         * first net; this catches blur that slips through it.
         */
        const val BLURRY_CONFIDENCE_THRESHOLD = 40

        /** Factory wiring the real OcrEngine and database singleton. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as ExpenseSnapApplication
                val engine = OcrEngine(app)
                ExtractionViewModel(
                    classifier = CategoryClassifier(
                        app.database.categoryDao(),
                        app.database.categoryKeywordDao(),
                    ),
                    recognize = engine::recognize,
                )
            }
        }
    }
}
