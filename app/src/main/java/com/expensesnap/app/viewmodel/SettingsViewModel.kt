package com.expensesnap.app.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.expensesnap.app.ExpenseSnapApplication
import com.expensesnap.app.data.AppSettings
import com.expensesnap.app.data.Currency
import com.expensesnap.app.data.SettingsRepository
import kotlinx.coroutines.flow.StateFlow

/**
 * Settings screen state (FR-20/FR-21). Two independent toggles, both OFF by
 * default:
 *  - "Enable multi-currency" flips directly.
 *  - "Enable online currency conversion" NEVER flips on directly: requesting
 *    it opens the network disclosure, and only an explicit acknowledgment
 *    ([acknowledgeDisclosure]) enables it. Dismissing leaves it off.
 *    Turning it OFF is immediate — revoking network use needs no ceremony.
 */
class SettingsViewModel(
    private val repository: SettingsRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.settings

    /** True while the FR-21 network disclosure dialog must be shown. */
    var disclosurePending by mutableStateOf(false)
        private set

    fun setMultiCurrencyEnabled(enabled: Boolean) {
        repository.setMultiCurrencyEnabled(enabled)
    }

    fun setPrimaryCurrency(currency: Currency) {
        repository.setPrimaryCurrency(currency)
    }

    /**
     * The user tapped the online-conversion toggle. Off is applied at once;
     * on only raises the disclosure — the setting stays off until
     * [acknowledgeDisclosure].
     */
    fun onOnlineConversionToggle(requested: Boolean) {
        if (requested) {
            disclosurePending = true
        } else {
            repository.setOnlineConversionEnabled(false)
        }
    }

    /** The user read and accepted the disclosure: enable online conversion. */
    fun acknowledgeDisclosure() {
        disclosurePending = false
        repository.setOnlineConversionEnabled(true)
    }

    /** The user backed out of the disclosure: everything stays off. */
    fun dismissDisclosure() {
        disclosurePending = false
    }

    companion object {
        /**
         * Exactly what leaves the device, shown before the online toggle can
         * be enabled (FR-21). Keep in sync with
         * [com.expensesnap.app.currency.CurrencyApiClient] — the request URL
         * is the whole transmission.
         */
        const val NETWORK_DISCLOSURE =
            "To convert amounts, ExpenseSnap looks up exchange rates from the " +
                "open exchange-api dataset (cdn.jsdelivr.net / " +
                "currency-api.pages.dev).\n\n" +
                "Only the two currency codes and the transaction date are sent — " +
                "for example, \"EUR to USD on 2026-07-14\".\n\n" +
                "No receipt data, amounts, vendor names, categories, or any other " +
                "personal information are ever transmitted. Fetched rates are " +
                "cached on this device, and nothing is sent at all until an " +
                "expense actually needs a rate."

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as ExpenseSnapApplication
                SettingsViewModel(app.settingsRepository)
            }
        }
    }
}
