package com.expensesnap.app

import com.expensesnap.app.data.CategoryDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.CategoryKeywordDao
import com.expensesnap.app.data.CategoryKeywordEntity
import com.expensesnap.app.data.ExpenseDao
import com.expensesnap.app.data.ExpenseEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory ExpenseDao standing in for Room in JVM unit tests. */
class FakeExpenseDao : ExpenseDao {
    private val expenses = MutableStateFlow<List<ExpenseEntity>>(emptyList())

    val current: List<ExpenseEntity> get() = expenses.value

    override suspend fun insert(expense: ExpenseEntity) {
        expenses.value = expenses.value.filter { it.id != expense.id } + expense
    }

    override suspend fun update(expense: ExpenseEntity) {
        expenses.value = expenses.value.map { if (it.id == expense.id) expense else it }
    }

    override suspend fun delete(expense: ExpenseEntity) {
        expenses.value = expenses.value.filter { it.id != expense.id }
    }

    override suspend fun getById(id: String): ExpenseEntity? =
        expenses.value.firstOrNull { it.id == id }

    override fun getByDateRange(from: Long, to: Long): Flow<List<ExpenseEntity>> =
        expenses.map { list -> list.filter { it.date in from..to } }

    override fun getAll(): Flow<List<ExpenseEntity>> = expenses

    override suspend fun deleteCreatedBefore(cutoffEpochMillis: Long): Int {
        val (expired, kept) = expenses.value.partition { it.createdAt < cutoffEpochMillis }
        expenses.value = kept
        return expired.size
    }

    override suspend fun countByCategory(categoryId: String): Int =
        expenses.value.count { it.categoryId == categoryId }
}

/**
 * In-memory CategoryDao standing in for Room in JVM unit tests. Pass the
 * test's [FakeExpenseDao] to make [reassignExpenses] (a cross-table update
 * in Room) actually move expenses.
 */
class FakeCategoryDao(private val expenseDao: FakeExpenseDao? = null) : CategoryDao {
    private val categories = MutableStateFlow<List<CategoryEntity>>(emptyList())

    override suspend fun insert(category: CategoryEntity) {
        if (categories.value.none { it.id == category.id || it.name == category.name }) {
            categories.value = categories.value + category
        }
    }

    override suspend fun insertAll(categories: List<CategoryEntity>) {
        categories.forEach { insert(it) }
    }

    override suspend fun update(category: CategoryEntity) {
        categories.value = categories.value.map { if (it.id == category.id) category else it }
    }

    override suspend fun delete(category: CategoryEntity) {
        categories.value = categories.value.filter { it.id != category.id }
    }

    override fun getAll(): Flow<List<CategoryEntity>> = categories

    override suspend fun count(): Int = categories.value.size

    override suspend fun reassignExpenses(oldCategoryId: String, newCategoryId: String?) {
        expenseDao?.let { dao ->
            dao.current.filter { it.categoryId == oldCategoryId }
                .forEach { dao.update(it.copy(categoryId = newCategoryId)) }
        }
    }
}

/**
 * In-memory CategoryKeywordDao standing in for Room in JVM unit tests.
 * Mirrors the unique (categoryId, keyword) index: duplicate inserts are
 * ignored, like Room's OnConflictStrategy.IGNORE.
 */
class FakeCategoryKeywordDao : CategoryKeywordDao {
    private val keywords = MutableStateFlow<List<CategoryKeywordEntity>>(emptyList())

    val current: List<CategoryKeywordEntity> get() = keywords.value

    override suspend fun insert(keyword: CategoryKeywordEntity) {
        if (keywords.value.none {
                it.id == keyword.id ||
                    (it.categoryId == keyword.categoryId && it.keyword == keyword.keyword)
            }
        ) {
            keywords.value = keywords.value + keyword
        }
    }

    override suspend fun insertAll(keywords: List<CategoryKeywordEntity>) {
        keywords.forEach { insert(it) }
    }

    override suspend fun delete(keyword: CategoryKeywordEntity) {
        keywords.value = keywords.value.filter { it.id != keyword.id }
    }

    override suspend fun getAllOnce(): List<CategoryKeywordEntity> = keywords.value

    override fun getForCategory(categoryId: String): Flow<List<CategoryKeywordEntity>> =
        keywords.map { list ->
            list.filter { it.categoryId == categoryId }.sortedBy { it.keyword }
        }

    override suspend fun count(): Int = keywords.value.size
}
