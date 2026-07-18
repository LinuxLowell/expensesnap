package com.expensesnap.app.worker

import com.expensesnap.app.FakeExpenseDao
import com.expensesnap.app.data.ExpenseEntity
import com.expensesnap.app.data.ExpenseSource
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpensePurgerTest {

    private val now: Instant = Instant.parse("2026-07-12T12:00:00Z")
    private val fixedClock: Clock = Clock.fixed(now, ZoneOffset.UTC)

    private fun expenseCreatedAt(createdAt: Instant, id: String) = ExpenseEntity(
        id = id,
        vendor = "Vendor $id",
        date = createdAt.toEpochMilli(),
        amount = 9.99,
        categoryId = null,
        paymentMethod = null,
        source = ExpenseSource.MANUAL,
        createdAt = createdAt.toEpochMilli(),
    )

    @Test
    fun purgeExpired_deletesOnlyExpensesOlderThan30Days() = runTest {
        val dao = FakeExpenseDao()
        val expired31d = expenseCreatedAt(now.minus(Duration.ofDays(31)), "expired-31d")
        val expired90d = expenseCreatedAt(now.minus(Duration.ofDays(90)), "expired-90d")
        val fresh29d = expenseCreatedAt(now.minus(Duration.ofDays(29)), "fresh-29d")
        val freshToday = expenseCreatedAt(now, "fresh-today")
        listOf(expired31d, expired90d, fresh29d, freshToday).forEach { dao.insert(it) }

        val deleted = ExpensePurger(dao, fixedClock).purgeExpired()

        assertEquals(2, deleted)
        assertEquals(setOf("fresh-29d", "fresh-today"), dao.current.map { it.id }.toSet())
        assertNull(dao.getById("expired-31d"))
        assertNull(dao.getById("expired-90d"))
    }

    @Test
    fun purgeExpired_keepsExpenseExactlyAtThe30DayBoundary() = runTest {
        val dao = FakeExpenseDao()
        // createdAt == cutoff is not strictly older than 30 days, so it survives.
        val boundary = expenseCreatedAt(now.minus(Duration.ofDays(30)), "boundary-30d")
        dao.insert(boundary)

        val deleted = ExpensePurger(dao, fixedClock).purgeExpired()

        assertEquals(0, deleted)
        assertEquals(listOf("boundary-30d"), dao.current.map { it.id })
    }

    @Test
    fun purgeExpired_onEmptyDatabaseDeletesNothing() = runTest {
        val dao = FakeExpenseDao()

        val deleted = ExpensePurger(dao, fixedClock).purgeExpired()

        assertEquals(0, deleted)
        assertTrue(dao.current.isEmpty())
    }
}
