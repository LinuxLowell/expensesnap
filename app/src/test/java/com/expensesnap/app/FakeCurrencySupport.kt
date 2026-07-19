package com.expensesnap.app

import com.expensesnap.app.currency.ExchangeRateApi
import com.expensesnap.app.currency.RateUnavailableException
import com.expensesnap.app.data.AppSettings
import com.expensesnap.app.data.Currency
import com.expensesnap.app.data.ExchangeRateDao
import com.expensesnap.app.data.ExchangeRateEntity
import com.expensesnap.app.data.SettingsRepository
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** In-memory SettingsRepository standing in for SharedPreferences in JVM tests. */
class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    private val _settings = MutableStateFlow(initial)
    override val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    override fun setMultiCurrencyEnabled(enabled: Boolean) {
        _settings.update { it.copy(multiCurrencyEnabled = enabled) }
    }

    override fun setPrimaryCurrency(currency: Currency) {
        _settings.update { it.copy(primaryCurrency = currency) }
    }

    override fun setOnlineConversionEnabled(enabled: Boolean) {
        _settings.update { it.copy(onlineConversionEnabled = enabled) }
    }
}

/** In-memory ExchangeRateDao standing in for Room in JVM unit tests. */
class FakeExchangeRateDao : ExchangeRateDao {
    val stored = mutableListOf<ExchangeRateEntity>()

    override suspend fun insert(rate: ExchangeRateEntity) {
        stored.removeAll {
            it.requestDate == rate.requestDate && it.base == rate.base && it.quote == rate.quote
        }
        stored += rate
    }

    override suspend fun get(requestDate: Long, base: String, quote: String): ExchangeRateEntity? =
        stored.firstOrNull {
            it.requestDate == requestDate && it.base == base && it.quote == quote
        }
}

/**
 * Scripted ExchangeRateApi: [rates] maps a date to the rate published for
 * it; dates absent from the map behave like a weekend/holiday
 * ([RateUnavailableException]). Set [failWith] to simulate a network
 * outage. Every attempted call is recorded in [requestedDates] so tests can
 * assert exactly how much (or that nothing) went "over the network".
 */
class FakeExchangeRateApi(
    private val rates: Map<LocalDate, Double> = emptyMap(),
    var failWith: IOException? = null,
) : ExchangeRateApi {
    val requestedDates = mutableListOf<LocalDate>()

    val callCount: Int get() = requestedDates.size

    override suspend fun fetchRate(date: LocalDate, base: Currency, quote: Currency): Double {
        requestedDates += date
        failWith?.let { throw it }
        return rates[date] ?: throw RateUnavailableException("no rate for $date")
    }
}
