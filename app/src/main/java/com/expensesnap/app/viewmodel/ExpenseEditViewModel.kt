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
import com.expensesnap.app.logic.CategoryClassifier
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Editing a saved expense (FR-18): loads the record by id, applies the same
 * validation as review/manual entry, and saves with [ExpenseDao.update] — the
 * row keeps its id, source, and createdAt, so editing never duplicates a
 * record and never resets the 30-day retention clock (FR-11).
 *
 * Changing the category during an edit feeds
 * [CategoryClassifier.learnFromCorrection] exactly like correcting it on the
 * extraction review screen.
 */
class ExpenseEditViewModel(
    private val expenseDao: ExpenseDao,
    private val categoryDao: CategoryDao,
    private val classifier: CategoryClassifier? = null,
) : ViewModel() {

    data class FormState(
        /** True once the expense has been read from the database. */
        val loaded: Boolean = false,
        /** True when the id no longer exists (deleted or purged meanwhile). */
        val notFound: Boolean = false,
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

    /** The row as loaded — the baseline for update and category-learning. */
    private var original: ExpenseEntity? = null

    private var loadRequested = false

    val categories: StateFlow<List<CategoryEntity>> = categoryDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Loads the expense into the form. Runs once per ViewModel —
     * recomposition must never clobber the user's in-progress edits.
     */
    fun load(expenseId: String) {
        if (loadRequested) return
        loadRequested = true
        viewModelScope.launch {
            val expense = expenseDao.getById(expenseId)
            if (expense == null) {
                form = form.copy(notFound = true)
                return@launch
            }
            original = expense
            form = FormState(
                loaded = true,
                vendor = expense.vendor,
                dateMillis = expense.date,
                // Locale.US: the field must round-trip through toDoubleOrNull().
                amountText = String.format(Locale.US, "%.2f", expense.amount),
                categoryId = expense.categoryId,
                paymentMethod = expense.paymentMethod.orEmpty(),
            )
        }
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
     * Validates and updates the existing row in place. Invokes [onSaved] only
     * after the update succeeded.
     */
    fun save(onSaved: () -> Unit) {
        val existing = original ?: return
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
                expenseDao.update(
                    existing.copy(
                        vendor = form.vendor.trim(),
                        date = form.dateMillis!!,
                        amount = amount!!,
                        categoryId = form.categoryId,
                        paymentMethod = form.paymentMethod.trim().ifBlank { null },
                    )
                )
            } catch (e: Exception) {
                form = form.copy(saving = false, saveFailed = true)
                return@launch
            }
            learnIfCategoryCorrected(existing.categoryId)
            onSaved()
        }
    }

    /**
     * Feedback loop, same as the review screen: the user moved this expense
     * to a different category, so record the vendor as a keyword of the
     * chosen category. Moving to "Uncategorized" (null) teaches nothing.
     */
    private suspend fun learnIfCategoryCorrected(originalCategoryId: String?) {
        val classifier = classifier ?: return
        val chosenId = form.categoryId ?: return
        if (chosenId == originalCategoryId) return
        val chosenName = categoryDao.getAll().first()
            .firstOrNull { it.id == chosenId }?.name ?: return
        classifier.learnFromCorrection(form.vendor.trim(), chosenName)
    }

    companion object {
        /** Factory wiring DAOs from the application's database singleton. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as ExpenseSnapApplication
                ExpenseEditViewModel(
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
