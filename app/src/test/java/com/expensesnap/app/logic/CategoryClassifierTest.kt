package com.expensesnap.app.logic

import com.expensesnap.app.FakeCategoryDao
import com.expensesnap.app.FakeCategoryKeywordDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.CategoryKeywordEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class CategoryClassifierTest {

    private val categoryDao = FakeCategoryDao()
    private val keywordDao = FakeCategoryKeywordDao()
    private val classifier = CategoryClassifier(categoryDao, keywordDao)

    private val groceries = CategoryEntity(id = "cat-groceries", name = "Groceries")
    private val restaurants = CategoryEntity(id = "cat-restaurants", name = "Restaurants")
    private val office = CategoryEntity(id = "cat-office", name = "Office Supplies")

    @Before
    fun seed() = runBlocking {
        categoryDao.insertAll(listOf(groceries, restaurants, office))
        keywordDao.insertAll(
            listOf(
                CategoryKeywordEntity(categoryId = groceries.id, keyword = "trader joe"),
                CategoryKeywordEntity(categoryId = groceries.id, keyword = "whole foods"),
                CategoryKeywordEntity(categoryId = restaurants.id, keyword = "cafe"),
                CategoryKeywordEntity(categoryId = restaurants.id, keyword = "mcdonald"),
                CategoryKeywordEntity(categoryId = office.id, keyword = "ink"),
            )
        )
    }

    @Test
    fun vendorKeywordMatch_returnsCategoryName() = runBlocking {
        assertEquals("Groceries", classifier.classify("Trader Joe's #512", null))
        assertEquals(groceries.id, classifier.classifyToCategoryId("Trader Joe's #512", null))
    }

    @Test
    fun ocrTextKeywordMatch_worksWithoutVendor() = runBlocking {
        val text = "WELCOME TO MCDONALD'S\nBIG MEAL 8.99\nTOTAL 8.99"
        assertEquals("Restaurants", classifier.classify(null, text))
    }

    @Test
    fun matchingIsCaseInsensitive_andOnWordBoundaries() = runBlocking {
        // "ink" must not fire inside "drink".
        assertEquals(
            CategoryClassifier.UNCATEGORIZED,
            classifier.classify("Drink Depot", "energy drink 3.99"),
        )
        assertEquals("Office Supplies", classifier.classify(null, "PRINTER INK CARTRIDGE"))
    }

    @Test
    fun highestTotalMatchedWeightWins() = runBlocking {
        // Two Groceries keywords (1+1) beat one Restaurants keyword (1).
        val text = "TRADER JOE CAFE\nWHOLE FOODS AISLE\nTOTAL 20.00"
        assertEquals("Groceries", classifier.classify(null, text))

        // A single heavier keyword outweighs them both.
        keywordDao.insert(
            CategoryKeywordEntity(categoryId = office.id, keyword = "stationery", weight = 5)
        )
        assertEquals("Office Supplies", classifier.classify(null, "$text\nSTATIONERY"))
    }

    @Test
    fun categoryOwnNameInText_countsAsMatch() = runBlocking {
        assertEquals("Groceries", classifier.classify(null, "GROCERIES RUN 12.00"))
    }

    @Test
    fun noMatch_returnsUncategorized_andNullId() = runBlocking {
        assertEquals(CategoryClassifier.UNCATEGORIZED, classifier.classify("Zzyzx Emporium", "TOTAL 1.00"))
        assertNull(classifier.classifyToCategoryId("Zzyzx Emporium", "TOTAL 1.00"))
    }

    @Test
    fun blankEvidence_returnsUncategorized() = runBlocking {
        assertEquals(CategoryClassifier.UNCATEGORIZED, classifier.classify(null, null))
        assertEquals(CategoryClassifier.UNCATEGORIZED, classifier.classify("  ", "\n"))
    }

    @Test
    fun learnFromCorrection_addsVendorKeyword_lowercased_andClassifiesNextTime() = runBlocking {
        assertEquals(CategoryClassifier.UNCATEGORIZED, classifier.classify("Lucky Lager Mart", null))

        classifier.learnFromCorrection("Lucky Lager Mart", "Groceries")

        val learned = keywordDao.current.single { it.keyword == "lucky lager mart" }
        assertEquals(groceries.id, learned.categoryId)
        assertEquals("Groceries", classifier.classify("LUCKY LAGER MART", null))
    }

    @Test
    fun learnFromCorrection_repeatedCorrection_isNoOp() = runBlocking {
        classifier.learnFromCorrection("Lucky Lager Mart", "Groceries")
        classifier.learnFromCorrection("LUCKY LAGER MART", "groceries")

        assertEquals(1, keywordDao.current.count { it.keyword == "lucky lager mart" })
    }

    @Test
    fun learnFromCorrection_unknownCategoryOrBlankVendor_isIgnored() = runBlocking {
        classifier.learnFromCorrection("Some Vendor", CategoryClassifier.UNCATEGORIZED)
        classifier.learnFromCorrection("   ", "Groceries")

        assertEquals(5, keywordDao.count()) // only the seeded keywords
    }
}
