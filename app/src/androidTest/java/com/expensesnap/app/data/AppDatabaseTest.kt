package com.expensesnap.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {

    private lateinit var database: AppDatabase
    private lateinit var expenseDao: ExpenseDao
    private lateinit var categoryDao: CategoryDao
    private lateinit var keywordDao: CategoryKeywordDao

    @Before
    fun createDb() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).build()
        expenseDao = database.expenseDao()
        categoryDao = database.categoryDao()
        keywordDao = database.categoryKeywordDao()
    }

    @After
    fun closeDb() {
        database.close()
    }

    @Test
    fun insertExpense_andQueryItBack_returnsCorrectData() = runTest {
        val category = CategoryEntity(name = "Groceries", isDefault = true)
        categoryDao.insert(category)
        val expense = ExpenseEntity(
            vendor = "Corner Market",
            date = 1_780_000_000_000L,
            amount = 42.17,
            categoryId = category.id,
            paymentMethod = "Visa •1234",
            source = ExpenseSource.PHOTO,
            createdAt = 1_780_000_100_000L,
        )

        expenseDao.insert(expense)
        val loaded = expenseDao.getById(expense.id)

        assertEquals(expense, loaded)
        assertEquals(listOf(expense), expenseDao.getAll().first())
    }

    /** FR-18: editing updates the existing row — never inserts a second one. */
    @Test
    fun updateExpense_editsRowInPlace_keepingIdAndCreatedAt() = runTest {
        val category = CategoryEntity(name = "Groceries")
        categoryDao.insert(category)
        val expense = ExpenseEntity(
            vendor = "Corner Market",
            date = 1_780_000_000_000L,
            amount = 10.0,
            categoryId = category.id,
            paymentMethod = "Visa",
            source = ExpenseSource.PHOTO,
            createdAt = 42L,
        )
        expenseDao.insert(expense)

        val edited = expense.copy(vendor = "Corner Bakery", amount = 15.0, categoryId = null)
        expenseDao.update(edited)

        assertEquals(listOf(edited), expenseDao.getAll().first())
        val reloaded = expenseDao.getById(expense.id)!!
        assertEquals(42L, reloaded.createdAt) // retention clock untouched (FR-11)
        assertEquals(ExpenseSource.PHOTO, reloaded.source)
    }

    /** FR-18: deleting removes exactly the targeted row. */
    @Test
    fun deleteExpense_removesOnlyThatRow() = runTest {
        fun expense(id: String) = ExpenseEntity(
            id = id, vendor = id, date = 1L, amount = 1.0,
            categoryId = null, paymentMethod = null,
            source = ExpenseSource.MANUAL, createdAt = 1L,
        )
        val keep = expense("keep")
        val remove = expense("remove")
        expenseDao.insert(keep)
        expenseDao.insert(remove)

        expenseDao.delete(remove)

        assertNull(expenseDao.getById("remove"))
        assertEquals(listOf(keep), expenseDao.getAll().first())
    }

    @Test
    fun getByDateRange_returnsOnlyExpensesInRange() = runTest {
        fun expense(date: Long) = ExpenseEntity(
            vendor = "V", date = date, amount = 1.0,
            categoryId = null, paymentMethod = null,
            source = ExpenseSource.MANUAL, createdAt = date,
        )
        val inside = expense(5_000L)
        expenseDao.insert(expense(1_000L))
        expenseDao.insert(inside)
        expenseDao.insert(expense(9_000L))

        val result = expenseDao.getByDateRange(4_000L, 6_000L).first()

        assertEquals(listOf(inside), result)
    }

    @Test
    fun seeder_populatesDefaultCategoriesAndKeywords_once() = runTest {
        val seeder = DatabaseSeeder(categoryDao, keywordDao)

        seeder.seedIfNeeded()
        seeder.seedIfNeeded() // second run must not duplicate

        val categories = categoryDao.getAll().first()
        assertEquals(
            DatabaseSeeder.DEFAULT_CATEGORY_NAMES.sorted(),
            categories.map { it.name }.sorted(),
        )
        assertTrue(categories.all { it.isDefault })

        val expectedKeywordCount = DatabaseSeeder.DEFAULT_KEYWORDS.values.sumOf { it.size }
        assertEquals(expectedKeywordCount, keywordDao.count())
        val groceries = categories.first { it.name == "Groceries" }
        assertEquals(
            DatabaseSeeder.DEFAULT_KEYWORDS.getValue("Groceries").sorted(),
            keywordDao.getForCategory(groceries.id).first().map { it.keyword },
        )
    }

    /**
     * An install upgrading from schema v1 already has categories (possibly
     * renamed or pruned). Keyword seeding must attach to the surviving
     * name-matched categories and never resurrect deleted ones.
     */
    @Test
    fun seeder_onExistingCategories_attachesKeywordsByName_withoutAddingCategories() = runTest {
        categoryDao.insertAll(
            listOf(
                CategoryEntity(name = "Restaurants"), // renamed from Dining pre-migration
                CategoryEntity(name = "My Hobby"), // user-created
            )
        )

        DatabaseSeeder(categoryDao, keywordDao).seedIfNeeded()

        val categories = categoryDao.getAll().first()
        assertEquals(listOf("My Hobby", "Restaurants"), categories.map { it.name })
        val restaurants = categories.first { it.name == "Restaurants" }
        assertEquals(
            DatabaseSeeder.DEFAULT_KEYWORDS.getValue("Restaurants").sorted(),
            keywordDao.getForCategory(restaurants.id).first().map { it.keyword },
        )
        val hobby = categories.first { it.name == "My Hobby" }
        assertTrue(keywordDao.getForCategory(hobby.id).first().isEmpty())
    }

    @Test
    fun duplicateKeywordForSameCategory_isIgnored() = runTest {
        val category = CategoryEntity(name = "Groceries")
        categoryDao.insert(category)

        keywordDao.insert(CategoryKeywordEntity(categoryId = category.id, keyword = "aldi"))
        keywordDao.insert(CategoryKeywordEntity(categoryId = category.id, keyword = "aldi"))

        assertEquals(1, keywordDao.count())
    }

    @Test
    fun deletingCategory_cascadesToItsKeywords() = runTest {
        val category = CategoryEntity(name = "Travel")
        categoryDao.insert(category)
        keywordDao.insert(CategoryKeywordEntity(categoryId = category.id, keyword = "hotel"))
        keywordDao.insert(CategoryKeywordEntity(categoryId = category.id, keyword = "uber"))

        categoryDao.delete(category)

        assertEquals(0, keywordDao.count())
    }

    @Test
    fun deletingCategory_setsItsExpensesToUncategorized() = runTest {
        val category = CategoryEntity(name = "Travel")
        categoryDao.insert(category)
        val expense = ExpenseEntity(
            vendor = "Airline", date = 1L, amount = 100.0,
            categoryId = category.id, paymentMethod = null,
            source = ExpenseSource.MANUAL, createdAt = 1L,
        )
        expenseDao.insert(expense)

        categoryDao.delete(category)

        assertNull(expenseDao.getById(expense.id)!!.categoryId)
    }

    @Test
    fun deleteAndReassign_movesExpensesToTargetCategory() = runTest {
        val from = CategoryEntity(name = "Dining")
        val to = CategoryEntity(name = "Other")
        categoryDao.insert(from)
        categoryDao.insert(to)
        val expense = ExpenseEntity(
            vendor = "Cafe", date = 1L, amount = 12.5,
            categoryId = from.id, paymentMethod = null,
            source = ExpenseSource.MANUAL, createdAt = 1L,
        )
        expenseDao.insert(expense)

        categoryDao.deleteAndReassign(from, to.id)

        assertEquals(to.id, expenseDao.getById(expense.id)!!.categoryId)
        assertEquals(listOf(to), categoryDao.getAll().first().filter { it.name == "Other" })
    }

    @Test
    fun deleteCreatedBefore_removesOnlyOlderRows() = runTest {
        fun expense(createdAt: Long, id: String) = ExpenseEntity(
            id = id, vendor = "V", date = createdAt, amount = 1.0,
            categoryId = null, paymentMethod = null,
            source = ExpenseSource.MANUAL, createdAt = createdAt,
        )
        expenseDao.insert(expense(1_000L, "old"))
        expenseDao.insert(expense(2_000L, "new"))

        val deleted = expenseDao.deleteCreatedBefore(1_500L)

        assertEquals(1, deleted)
        assertNull(expenseDao.getById("old"))
        assertEquals("new", expenseDao.getAll().first().single().id)
    }
}
