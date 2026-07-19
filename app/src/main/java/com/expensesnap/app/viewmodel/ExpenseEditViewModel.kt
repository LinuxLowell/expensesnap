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
import com.expensesnap.app.data.SettingsRepository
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
 *
 * Multi-currency (FR-20/FR-21): this screen is also where an unconverted
 * foreign-currency expense gets fixed up later — saving retries the online
 * lookup automatically, or the user can type an exchange rate by hand. The
 * original amount/currency are never overwritten; only the conversion
 * columns change.
 */
class ExpenseEditViewModel(
    private val expenseDao: ExpenseDao,
    private val categoryDao: CategoryDao,
    private val classifier: CategoryClassifier? = null,
    settingsRepository: SettingsRepository? = null,
    private val converter: CurrencyConverter? = null,
) : ViewModel() {

    private val settings: AppSettings =
        settingsRepository?.settings?.value ?: AppSettings()

    /** Whether the currency UI is shown at all (FR-20: off = invisible). */
    val currencyEnabled: Boolean = settings.multiCurrencyEnabled

    val primaryCurrency: Currency = settings.primaryCurrency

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
        /** The expense's currency (original detection/selection, editable). */
        val currency: Currency? = null,
        /**
         * Manual exchange-rate entry (FR-21 fallback when the online lookup
         * failed or is disabled). Blank = not using a manual rate.
         */
        val manualRateText: String = "",
        val vendorError: Boolean = false,
        val dateError: Boolean = false,
        val amountError: Boolean = false,
        val currencyError: Boolean = false,
        val manualRateError: Boolean = false,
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
     * True when this expense is in a foreign currency with no conversion to
     * the current primary stored — the state the manual-rate field and the
     * save-retries-the-lookup hint exist for.
     */
    val needsConversion: Boolean
        get() {
            if (!currencyEnabled) return false
            val currency = form.currency ?: return false
            if (currency == primaryCurrency) return false
            return !storedConversionReusable(currency)
        }

    /** See [ReviewViewModel.conversionUnavailableNotice] — same FR-21 messaging. */
    val conversionUnavailableNotice: String?
        get() {
            if (!needsConversion || settings.onlineConversionEnabled) return null
            return conversionDisabledMessage(form.currency ?: return null, primaryCurrency)
        }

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
                currency = if (currencyEnabled) {
                    // A pre-multi-currency record always has a code (USD);
                    // fall back defensively for anything unrecognized.
                    Currency.fromCode(expense.currency) ?: Currency.USD
                } else {
                    null
                },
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

    fun onCurrencyChange(currency: Currency) {
        form = form.copy(currency = currency, currencyError = false)
    }

    fun onManualRateChange(value: String) {
        form = form.copy(manualRateText = value, manualRateError = false)
    }

    /**
     * Validates and updates the existing row in place. Invokes [onSaved] only
     * after the update succeeded; its argument is an optional conversion
     * notice, null when nothing needs saying.
     */
    fun save(onSaved: (conversionNotice: String?) -> Unit) {
        val existing = original ?: return
        val amount = form.amountText.toDoubleOrNull()
        val vendorInvalid = form.vendor.isBlank()
        val dateInvalid = form.dateMillis == null
        val amountInvalid = amount == null || amount <= 0.0
        val currencyInvalid = currencyEnabled && form.currency == null
        val manualRate = form.manualRateText.trim().ifBlank { null }?.toDoubleOrNull()
        val manualRateInvalid = form.manualRateText.isNotBlank() &&
            (manualRate == null || manualRate <= 0.0)
        if (vendorInvalid || dateInvalid || amountInvalid || currencyInvalid ||
            manualRateInvalid
        ) {
            form = form.copy(
                vendorError = vendorInvalid,
                dateError = dateInvalid,
                amountError = amountInvalid,
                currencyError = currencyInvalid,
                manualRateError = manualRateInvalid,
            )
            return
        }

        form = form.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            val updated = if (currencyEnabled) {
                val conversion =
                    resolveConversion(existing, amount!!, form.currency!!, manualRate)
                existing.copy(
                    vendor = form.vendor.trim(),
                    date = form.dateMillis!!,
                    amount = amount,
                    categoryId = form.categoryId,
                    paymentMethod = form.paymentMethod.trim().ifBlank { null },
                    currency = form.currency!!.code,
                    convertedAmount = conversion.convertedAmount,
                    convertedTo = conversion.convertedTo,
                    conversionRate = conversion.conversionRate,
                    rateDate = conversion.rateDate,
                ) to conversion.notice
            } else {
                // Feature off: leave every currency column exactly as stored.
                existing.copy(
                    vendor = form.vendor.trim(),
                    date = form.dateMillis!!,
                    amount = amount!!,
                    categoryId = form.categoryId,
                    paymentMethod = form.paymentMethod.trim().ifBlank { null },
                ) to null
            }
            try {
                expenseDao.update(updated.first)
            } catch (e: Exception) {
                form = form.copy(saving = false, saveFailed = true)
                return@launch
            }
            learnIfCategoryCorrected(existing.categoryId)
            onSaved(updated.second)
        }
    }

    /**
     * Conversion columns for the edited record: same currency as primary
     * stores none; a user-entered manual rate wins (rate date = the
     * transaction date it applies to); an intact stored conversion is reused
     * (rescaled if the amount was edited — same rate, so still auditable);
     * otherwise the online lookup runs again, which is exactly the "retry
     * later" path (FR-21).
     */
    private suspend fun resolveConversion(
        existing: ExpenseEntity,
        amount: Double,
        currency: Currency,
        manualRate: Double?,
    ): ConversionFields {
        if (currency == primaryCurrency) return ConversionFields()
        if (manualRate != null) {
            return ConversionFields(
                convertedAmount = amount * manualRate,
                convertedTo = primaryCurrency.code,
                conversionRate = manualRate,
                rateDate = form.dateMillis!!,
            )
        }
        if (currency.code == existing.currency && form.dateMillis == existing.date &&
            existing.convertedTo == primaryCurrency.code && existing.conversionRate != null
        ) {
            return ConversionFields(
                convertedAmount = amount * existing.conversionRate,
                convertedTo = existing.convertedTo,
                conversionRate = existing.conversionRate,
                rateDate = existing.rateDate,
            )
        }
        return converter?.resolveForSave(
            amount = amount,
            currency = currency,
            primary = primaryCurrency,
            dateMillis = form.dateMillis!!,
        ) ?: ConversionFields()
    }

    private fun storedConversionReusable(currency: Currency): Boolean {
        val existing = original ?: return false
        return currency.code == existing.currency &&
            form.dateMillis == existing.date &&
            existing.convertedTo == primaryCurrency.code &&
            existing.conversionRate != null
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
                    settingsRepository = app.settingsRepository,
                    converter = app.currencyConverter,
                )
            }
        }
    }
}
