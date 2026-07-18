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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Manual cash-expense entry (FR-5). Validates required fields (vendor, date,
 * amount) and saves via [ExpenseDao] with source = MANUAL, identically to
 * captured expenses.
 */
class ManualEntryViewModel(
    private val expenseDao: ExpenseDao,
    categoryDao: CategoryDao,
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
    )

    var form by mutableStateOf(FormState())
        private set

    val categories: StateFlow<List<CategoryEntity>> = categoryDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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

    /** Validates and saves; invokes [onSaved] only after a successful insert. */
    fun save(onSaved: () -> Unit) {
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

        form = form.copy(saving = true)
        viewModelScope.launch {
            expenseDao.insert(
                ExpenseEntity(
                    vendor = form.vendor.trim(),
                    date = form.dateMillis!!,
                    amount = amount!!,
                    categoryId = form.categoryId,
                    paymentMethod = form.paymentMethod.trim().ifBlank { null },
                    source = ExpenseSource.MANUAL,
                )
            )
            onSaved()
        }
    }

    companion object {
        /** Factory wiring DAOs from the application's database singleton. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as ExpenseSnapApplication
                ManualEntryViewModel(
                    expenseDao = app.database.expenseDao(),
                    categoryDao = app.database.categoryDao(),
                )
            }
        }
    }
}
