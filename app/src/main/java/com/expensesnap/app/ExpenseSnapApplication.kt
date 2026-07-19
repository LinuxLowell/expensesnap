package com.expensesnap.app

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.expensesnap.app.currency.CurrencyApiClient
import com.expensesnap.app.currency.CurrencyConverter
import com.expensesnap.app.data.AppDatabase
import com.expensesnap.app.data.DatabaseSeeder
import com.expensesnap.app.data.PrefsSettingsRepository
import com.expensesnap.app.data.SettingsRepository
import com.expensesnap.app.debug.NetworkGuard
import com.expensesnap.app.worker.PurgeWorker
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ExpenseSnapApplication : Application() {

    /** Application-lifetime scope for fire-and-forget startup work. */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }

    val settingsRepository: SettingsRepository by lazy { PrefsSettingsRepository(this) }

    /**
     * FR-21 conversion pipeline. Constructed eagerly-lazily but inert by
     * design: [CurrencyConverter] refuses to touch cache or network unless
     * the user's online-conversion opt-in is currently on.
     */
    val currencyConverter: CurrencyConverter by lazy {
        CurrencyConverter(
            rateDao = database.exchangeRateDao(),
            api = CurrencyApiClient(),
            settingsProvider = { settingsRepository.settings.value },
        )
    }

    override fun onCreate() {
        super.onCreate()
        // NFR-1: debug builds crash on any attempted network call. Installed
        // first so nothing that starts below escapes the policy.
        NetworkGuard.install(this)
        seedDefaultCategories()
        schedulePurgeWorker()
    }

    private fun seedDefaultCategories() {
        applicationScope.launch {
            DatabaseSeeder(database.categoryDao(), database.categoryKeywordDao()).seedIfNeeded()
        }
    }

    private fun schedulePurgeWorker() {
        val request = PeriodicWorkRequestBuilder<PurgeWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            PurgeWorker.UNIQUE_WORK_NAME,
            // KEEP: the schedule never changes, so an existing enqueued job is fine.
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}
