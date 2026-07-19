package com.expensesnap.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * User-facing app settings (FR-20/FR-21). The defaults ARE the privacy
 * guarantee: with everything at its default the app is exactly the v1.0
 * USD-only, fully offline app — no currency UI anywhere and no network use
 * of any kind.
 */
data class AppSettings(
    /** FR-20: multi-currency support. OFF = USD-only, no currency UI shown. */
    val multiCurrencyEnabled: Boolean = false,
    /** Dashboard/report aggregation currency. Only meaningful when [multiCurrencyEnabled]. */
    val primaryCurrency: Currency = Currency.USD,
    /**
     * FR-21: permission to fetch exchange rates online. Independent from
     * [multiCurrencyEnabled]; only ever set true after the user explicitly
     * acknowledged the network disclosure in Settings.
     */
    val onlineConversionEnabled: Boolean = false,
)

/** Read/observe/update [AppSettings]; interface so JVM tests can fake it. */
interface SettingsRepository {
    val settings: StateFlow<AppSettings>
    fun setMultiCurrencyEnabled(enabled: Boolean)
    fun setPrimaryCurrency(currency: Currency)
    fun setOnlineConversionEnabled(enabled: Boolean)
}

/** SharedPreferences-backed [SettingsRepository]; all data stays on device. */
class PrefsSettingsRepository(context: Context) : SettingsRepository {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(
        AppSettings(
            multiCurrencyEnabled = prefs.getBoolean(KEY_MULTI_CURRENCY, false),
            primaryCurrency = Currency.fromCode(prefs.getString(KEY_PRIMARY_CURRENCY, null))
                ?: Currency.USD,
            onlineConversionEnabled = prefs.getBoolean(KEY_ONLINE_CONVERSION, false),
        )
    )

    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    override fun setMultiCurrencyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MULTI_CURRENCY, enabled).apply()
        _settings.update { it.copy(multiCurrencyEnabled = enabled) }
    }

    override fun setPrimaryCurrency(currency: Currency) {
        prefs.edit().putString(KEY_PRIMARY_CURRENCY, currency.code).apply()
        _settings.update { it.copy(primaryCurrency = currency) }
    }

    override fun setOnlineConversionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ONLINE_CONVERSION, enabled).apply()
        _settings.update { it.copy(onlineConversionEnabled = enabled) }
    }

    private companion object {
        const val PREFS_NAME = "expensesnap_settings"
        const val KEY_MULTI_CURRENCY = "multi_currency_enabled"
        const val KEY_PRIMARY_CURRENCY = "primary_currency"
        const val KEY_ONLINE_CONVERSION = "online_conversion_enabled"
    }
}
