package com.expensesnap.app.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.expensesnap.app.ExpenseSnapApplication
import com.expensesnap.app.data.CategoryDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.ExpenseDao
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.logic.CategoryClassifier
import com.expensesnap.app.ocr.ExtractedFields
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Review/confirm screen state (FR-7): fields arrive pre-filled from
 * extraction, stay fully editable, and are validated like manual entry.
 * On save the expense is written with the caller's source (PHOTO from the
 * capture flow, EMAIL_SHARE from the share flow), and only after a
 * successful insert is the temporary receipt image deleted (FR-12) — a
 * failed save must not also lose the image.
 *
 * Saving with a category different from the auto-assigned one also feeds
 * [CategoryClassifier.learnFromCorrection], so the vendor classifies into
 * the user's choice from then on.
 */
class ReviewViewModel(
    private val expenseDao: ExpenseDao,
    private val categoryDao: CategoryDao,
    private val classifier: CategoryClassifier? = null,
) : ViewModel() {

    data class FormState(
        val vendor: String = "",
        val dateMillis: Long? = null,
        val amountText: String = "",
        val categoryId: String? = null,
        val paymentMethod: String = "",
        val vendorError: Boolean = false,
        val dateError: Boolean = false,
        val amountError: Boolean = false,
        val saving: Boolean = false,
        val saveFailed: Boolean = false,
    )

    var form by mutableStateOf(FormState())
        private set

    private var prefilled = false

    /** Category the extraction pipeline chose, to detect user corrections. */
    private var autoAssignedCategoryId: String? = null

    val categories: StateFlow<List<CategoryEntity>> = categoryDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Seeds the form from extraction output. Runs once per ViewModel —
     * recomposition must never clobber the user's in-progress edits.
     */
    fun prefill(fields: ExtractedFields) {
        if (prefilled) return
        prefilled = true
        autoAssignedCategoryId = fields.categoryId
        form = FormState(
            vendor = fields.vendor.orEmpty(),
            dateMillis = fields.dateMillis,
            // Locale.US: the field must round-trip through toDoubleOrNull().
            amountText = fields.amount?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
            categoryId = fields.categoryId,
            paymentMethod = fields.paymentMethod.orEmpty(),
        )
    }

    fun onVendorChange(value: String) {
        form = form.copy(vendor = value, vendorError = false)
    }

    fun onDateChange(millis: Long?) {
        form = form.copy(dateMillis = millis, dateError = false)
    }

    fun onAmountChange(value: String) {
        form = form.copy(amountText = value, amountError = false)
    }

    fun onCategoryChange(categoryId: String?) {
        form = form.copy(categoryId = categoryId)
    }

    fun onPaymentMethodChange(value: String) {
        form = form.copy(paymentMethod = value)
    }

    /**
     * Validates and saves the (possibly corrected) fields, then deletes the
     * captured image at [imagePath]. Invokes [onSaved] only after the insert
     * succeeded; on failure the image file is left intact for retry.
     */
    fun save(
        imagePath: String?,
        source: ExpenseSource = ExpenseSource.PHOTO,
        onSaved: () -> Unit,
    ) {
        val amount = form.amountText.toDoubleOrNull()
        val vendorInvalid = form.vendor.isBlank()
        val dateInvalid = form.dateMillis == null
        val amountInvalid = amount == null || amount <= 0.0
        if (vendorInvalid || dateInvalid || amountInvalid) {
            form = form.copy(
                vendorError = vendorInvalid,
                dateError = dateInvalid,
                amountError = amountInvalid,
            )
            return
        }

        form = form.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            try {
                expenseDao.insert(
                    ExpenseEntity(
                        vendor = form.vendor.trim(),
                        date = form.dateMillis!!,
                        amount = amount!!,
                        categoryId = form.categoryId,
                        paymentMethod = form.paymentMethod.trim().ifBlank { null },
                        source = source,
                    )
                )
            } catch (e: Exception) {
                form = form.copy(saving = false, saveFailed = true)
                return@launch
            }
            learnIfCategoryCorrected()
            imagePath?.let { File(it).delete() }
            onSaved()
        }
    }

    /**
     * Feedback loop: the user overrode the auto-assigned category, so record
     * the vendor as a keyword of the chosen category. Only runs after a
     * successful save (an abandoned edit teaches nothing), and picking
     * "Uncategorized" (null) is not a teachable choice.
     */
    private suspend fun learnIfCategoryCorrected() {
        val classifier = classifier ?: return
        val chosenId = form.categoryId ?: return
        if (!prefilled || chosenId == autoAssignedCategoryId) return
        val chosenName = categoryDao.getAll().first()
            .firstOrNull { it.id == chosenId }?.name ?: return
        classifier.learnFromCorrection(form.vendor.trim(), chosenName)
    }

    /** Discards the captured image without saving (cancel path, FR-12). */
    fun discard(imagePath: String?) {
        imagePath?.let { File(it).delete() }
    }

    companion object {
        /** Factory wiring DAOs from the application's database singleton. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as ExpenseSnapApplication
                ReviewViewModel(
                    expenseDao = app.database.expenseDao(),
                    categoryDao = app.database.categoryDao(),
                    classifier = CategoryClassifier(
                        app.database.categoryDao(),
                        app.database.categoryKeywordDao(),
                    ),
                )
            }
        }
    }
}
