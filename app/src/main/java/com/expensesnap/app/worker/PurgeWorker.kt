package com.expensesnap.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.expensesnap.app.data.AppDatabase
import com.expensesnap.app.data.ExpenseDao
import java.time.Clock
import java.time.Duration

/**
 * Deletes expense records older than the 30-day retention window (FR-11/NFR-3).
 * Kept separate from the worker so retention logic is unit-testable with a
 * fake clock and DAO.
 */
class ExpensePurger(
    private val expenseDao: ExpenseDao,
    private val clock: Clock = Clock.systemUTC(),
) {
    /** Removes expired expenses; returns the number of rows deleted. */
    suspend fun purgeExpired(): Int {
        val cutoff = clock.millis() - RETENTION_PERIOD.toMillis()
        return expenseDao.deleteCreatedBefore(cutoff)
    }

    companion object {
        val RETENTION_PERIOD: Duration = Duration.ofDays(30)
    }
}

/**
 * Daily WorkManager job enforcing the 30-day retention window. Registered as
 * unique periodic work in [com.expensesnap.app.ExpenseSnapApplication].
 */
class PurgeWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = AppDatabase.getInstance(applicationContext).expenseDao()
        ExpensePurger(dao).purgeExpired()
        return Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "expense-purge"
    }
}
