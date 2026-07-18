package com.expensesnap.app.data

import kotlinx.coroutines.flow.first

/**
 * Seeds the default expense categories (FR-9) and their starter
 * classification keywords on first launch. Everything ships in the APK —
 * nothing is downloaded (NFR-6: fully functional offline from first launch).
 *
 * Idempotent, and the two steps are independent on purpose: an install
 * upgrading from schema v1 already has categories (possibly renamed or
 * pruned by the user), so keywords are seeded by matching category *names*
 * against the defaults — user-created or renamed-away categories are left
 * alone, and no deleted category is resurrected.
 *
 * "Uncategorized" is deliberately not a seeded row: throughout the app an
 * uncategorized expense is one with a null categoryId (see [ExpenseEntity]),
 * and [CategoryClassifier] returns the literal name "Uncategorized" for a
 * no-match instead.
 */
class DatabaseSeeder(
    private val categoryDao: CategoryDao,
    private val keywordDao: CategoryKeywordDao,
) {

    suspend fun seedIfNeeded() {
        if (categoryDao.count() == 0) {
            categoryDao.insertAll(
                DEFAULT_CATEGORY_NAMES.map { name ->
                    CategoryEntity(name = name, isDefault = true)
                }
            )
        }
        if (keywordDao.count() == 0) {
            val categoriesByName = categoryDao.getAll().first()
                .associateBy { it.name.lowercase() }
            keywordDao.insertAll(
                DEFAULT_KEYWORDS.flatMap { (categoryName, keywords) ->
                    val category = categoriesByName[categoryName.lowercase()]
                        ?: return@flatMap emptyList()
                    keywords.map { keyword ->
                        CategoryKeywordEntity(categoryId = category.id, keyword = keyword)
                    }
                }
            )
        }
    }

    companion object {
        /** Starter keywords per default category; stored lowercase. */
        val DEFAULT_KEYWORDS: Map<String, List<String>> = linkedMapOf(
            "Groceries" to listOf(
                "walmart", "kroger", "safeway", "aldi", "trader joe", "whole foods", "costco",
            ),
            "Restaurants" to listOf(
                "restaurant", "cafe", "starbucks", "mcdonald", "chipotle", "pizza",
            ),
            "Travel" to listOf(
                "airlines", "hotel", "uber", "lyft", "airbnb", "car rental",
            ),
            "Auto & Gas" to listOf(
                "shell", "chevron", "exxon", "gas station", "auto parts",
            ),
            "Office Supplies" to listOf(
                "staples", "office depot", "office max",
            ),
            "Utilities" to listOf(
                "electric", "water bill", "internet", "comcast", "verizon",
            ),
            "Health & Pharmacy" to listOf(
                "cvs", "walgreens", "pharmacy", "clinic",
            ),
            "Entertainment" to listOf(
                "netflix", "spotify", "cinema", "movie",
            ),
        )

        val DEFAULT_CATEGORY_NAMES: List<String> = DEFAULT_KEYWORDS.keys.toList()
    }
}
