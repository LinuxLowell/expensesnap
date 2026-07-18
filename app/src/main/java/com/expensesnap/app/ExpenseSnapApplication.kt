package com.expensesnap.app

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.expensesnap.app.data.AppDatabase
import com.expensesnap.app.data.DatabaseSeeder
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
