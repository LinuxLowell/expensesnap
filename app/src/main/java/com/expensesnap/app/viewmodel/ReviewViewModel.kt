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
 *
 * Multi-currency (FR-20): when the feature is enabled, the detected currency
 * pre-fills the currency selector; if detection was ambiguous (null) the
 * user MUST pick one before the record can be saved — the app never
 * guesses. When the feature is off ([settingsRepository] absent or toggle
 * off), the detected currency is ignored, no currency state is exposed, and
 * every record is written as USD exactly as before.
 */
class ReviewViewModel(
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
        val vendor: String = "",
        val dateMillis: Long? = null,
        val amountText: String = "",
        val categoryId: String? = null,
        val paymentMethod: String = "",
        /**
         * Selected/detected currency. Only meaningful when currency support
         * is enabled; null then means "not identified — user must choose".
         */
        val currency: Currency? = null,
        /**
         * True when detection could not identify the currency, so the review
         * screen must prompt for an explicit selection (FR-20).
         */
        val currencyUnidentified: Boolean = false,
        val vendorError: Boolean = false,
        val dateError: Boolean = false,
        val amountError: Boolean = false,
        val currencyError: Boolean = false,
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
     * Inline warning shown before saving when the chosen currency can't be
     * converted because online conversion is off — the user must be told
     * rates cannot be fetched, not find out silently (FR-21).
     */
    val conversionUnavailableNotice: String?
        get() {
            val currency = form.currency ?: return null
            if (!currencyEnabled || currency == primaryCurrency) return null
            if (settings.onlineConversionEnabled) return null
            return conversionDisabledMessage(currency, primaryCurrency)
        }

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
            // Detection output is only consulted when the feature is on.
            currency = if (currencyEnabled) fields.currency else null,
            currencyUnidentified = currencyEnabled && fields.currency == null,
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

    fun onCurrencyChange(currency: Currency) {
        form = form.copy(currency = currency, currencyError = false)
    }

    /**
     * Validates and saves the (possibly corrected) fields, then deletes the
     * captured image at [imagePath]. Invokes [onSaved] only after the insert
     * succeeded; on failure the image file is left intact for retry.
     * [onSaved]'s argument is an optional conversion notice to surface
     * alongside the save confirmation (fallback rate date, rate fetch
     * failure, conversion disabled) — null when the save was unremarkable.
     */
    fun save(
        imagePath: String?,
        source: ExpenseSource = ExpenseSource.PHOTO,
        onSaved: (conversionNotice: String?) -> Unit,
    ) {
        val amount = form.amountText.toDoubleOrNull()
        val vendorInvalid = form.vendor.isBlank()
        val dateInvalid = form.dateMillis == null
        val amountInvalid = amount == null || amount <= 0.0
        // FR-20: with multi-currency on, an unidentified currency blocks the
        // save until the user selects one — never guess.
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

        form = form.copy(saving = true, saveFailed = false)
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
            try {
                expenseDao.insert(
                    ExpenseEntity(
                        vendor = form.vendor.trim(),
                        date = form.dateMillis!!,
                        amount = amount!!,
                        categoryId = form.categoryId,
                        paymentMethod = form.paymentMethod.trim().ifBlank { null },
                        source = source,
                        currency = if (currencyEnabled) {
                            form.currency!!.code
                        } else {
                            Currency.USD.code
                        },
                        convertedAmount = conversion.convertedAmount,
                        convertedTo = conversion.convertedTo,
                        conversionRate = conversion.conversionRate,
                        rateDate = conversion.rateDate,
                    )
                )
            } catch (e: Exception) {
                form = form.copy(saving = false, saveFailed = true)
                return@launch
            }
            learnIfCategoryCorrected()
            imagePath?.let { File(it).delete() }
            onSaved(conversion.notice)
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
                    settingsRepository = app.settingsRepository,
                    converter = app.currencyConverter,
                )
            }
        }
    }
}
