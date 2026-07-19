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
import com.expensesnap.app.currency.ConversionFields
import com.expensesnap.app.currency.CurrencyConverter
import com.expensesnap.app.currency.conversionDisabledMessage
import com.expensesnap.app.currency.resolveForSave
import com.expensesnap.app.data.AppSettings
import com.expensesnap.app.data.CategoryDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.Currency
import com.expensesnap.app.data.ExpenseDao
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import com.expensesnap.app.data.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Manual cash-expense entry (FR-5). Validates required fields (vendor, date,
 * amount) and saves via [ExpenseDao] with source = MANUAL, identically to
 * captured expenses.
 *
 * Multi-currency (FR-20): with the feature enabled a currency selector is
 * shown, pre-selected to the primary currency (the user typed the amount,
 * so there is nothing to detect — but the selection is always explicit and
 * changeable). With the feature off the form is byte-for-byte the v1 form
 * and every record is written as USD.
 */
class ManualEntryViewModel(
    private val expenseDao: ExpenseDao,
    categoryDao: CategoryDao,
    settingsRepository: SettingsRepository? = null,
    private val converter: CurrencyConverter? = null,
) : ViewModel() {

    private val settings: AppSettings =
        settingsRepository?.settings?.value ?: AppSettings()

    /** Whether the currency UI is shown at all (FR-20: off = invisible). */
    val currencyEnabled: Boolean = settings.multiCurrencyEnabled

    val primaryCurrency: Currency = settings.primaryCurrency

    data class FormState(
        val vendor: String = "",
        val dateMillis: Long? = null,
        val amountText: String = "",
        val categoryId: String? = null,
        val paymentMethod: String = "",
        /** Selected currency; pre-set to the primary when the feature is on. */
        val currency: Currency? = null,
        val vendorError: Boolean = false,
        val dateError: Boolean = false,
        val amountError: Boolean = false,
        val currencyError: Boolean = false,
        val saving: Boolean = false,
    )

    var form by mutableStateOf(
        FormState(currency = if (settings.multiCurrencyEnabled) settings.primaryCurrency else null)
    )
        private set

    val categories: StateFlow<List<CategoryEntity>> = categoryDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** See [ReviewViewModel.conversionUnavailableNotice] — same FR-21 messaging. */
    val conversionUnavailableNotice: String?
        get() {
            val currency = form.currency ?: return null
            if (!currencyEnabled || currency == primaryCurrency) return null
            if (settings.onlineConversionEnabled) return null
            return conversionDisabledMessage(currency, primaryCurrency)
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

    fun onCurrencyChange(currency: Currency) {
        form = form.copy(currency = currency, currencyError = false)
    }

    /**
     * Validates and saves; invokes [onSaved] only after a successful insert.
     * The argument is an optional conversion notice (fallback rate date,
     * fetch failure, conversion disabled) — null when nothing needs saying.
     */
    fun save(onSaved: (conversionNotice: String?) -> Unit) {
        val amount = form.amountText.toDoubleOrNull()
        val vendorInvalid = form.vendor.isBlank()
        val dateInvalid = form.dateMillis == null
        val amountInvalid = amount == null || amount <= 0.0
        val currencyInvalid = currencyEnabled && form.currency == null
        if (vendorInvalid || dateInvalid || amountInvalid || currencyInvalid) {
            form = form.copy(
                vendorError = vendorInvalid,
                dateError = dateInvalid,
                amountError = amountInvalid,
                currencyError = currencyInvalid,
            )
            return
        }

        form = form.copy(saving = true)
        viewModelScope.launch {
            val conversion = if (currencyEnabled) {
                converter?.resolveForSave(
                    amount = amount!!,
                    currency = form.currency!!,
                    primary = primaryCurrency,
                    dateMillis = form.dateMillis!!,
                ) ?: ConversionFields()
            } else {
                ConversionFields()
            }
            expenseDao.insert(
                ExpenseEntity(
                    vendor = form.vendor.trim(),
                    date = form.dateMillis!!,
                    amount = amount!!,
                    categoryId = form.categoryId,
                    paymentMethod = form.paymentMethod.trim().ifBlank { null },
                    source = ExpenseSource.MANUAL,
                    currency = if (currencyEnabled) form.currency!!.code else Currency.USD.code,
                    convertedAmount = conversion.convertedAmount,
                    convertedTo = conversion.convertedTo,
                    conversionRate = conversion.conversionRate,
                    rateDate = conversion.rateDate,
                )
            )
            onSaved(conversion.notice)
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
                    settingsRepository = app.settingsRepository,
                    converter = app.currencyConverter,
                )
            }
        }
    }
}
