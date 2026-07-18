package com.expensesnap.app.logic

import com.expensesnap.app.data.CategoryDao
import com.expensesnap.app.data.CategoryKeywordDao
import com.expensesnap.app.data.CategoryKeywordEntity
import kotlinx.coroutines.flow.first

/**
 * On-device category classification over the user-editable keyword table
 * (no ML model, no network — NFR-1).
 *
 * A category scores the summed [CategoryKeywordEntity.weight] of its keywords
 * found in the vendor name + OCR/share text (each keyword counted once), plus
 * [NAME_MATCH_WEIGHT] if the category's own name appears. Highest total wins;
 * ties keep the first category in name order so results are deterministic.
 *
 * Matching is case-insensitive on word boundaries, so the keyword "mcdonald"
 * matches "McDonald's" but "ink" does not match "drink". The whole pass is a
 * single scan of two small tables — comfortably inside the extraction
 * pipeline's latency budget.
 *
 * Accuracy improves over time without any model: when the user corrects an
 * auto-assigned category on the review screen, [learnFromCorrection] stores
 * the vendor name as a keyword of the corrected category, so the same vendor
 * classifies right from then on.
 */
class CategoryClassifier(
    private val categoryDao: CategoryDao,
    private val keywordDao: CategoryKeywordDao,
) {

    /**
     * Best-matching category name for the given evidence, or
     * [UNCATEGORIZED] when nothing matches.
     */
    suspend fun classify(vendorName: String?, ocrText: String?): String =
        bestMatch(vendorName, ocrText)?.name ?: UNCATEGORIZED

    /**
     * Id-returning variant for the extraction pipeline, which stores
     * categories by id ([com.expensesnap.app.data.ExpenseEntity.categoryId]);
     * null means uncategorized.
     */
    suspend fun classifyToCategoryId(vendorName: String?, ocrText: String?): String? =
        bestMatch(vendorName, ocrText)?.id

    /**
     * The review-screen feedback loop: called when the user saves an
     * extracted expense whose category they changed. Adds the vendor name
     * (lowercased) as a keyword of [correctedCategory]; repeat corrections
     * are no-ops via the unique (categoryId, keyword) index, and an unknown
     * category name (e.g. "Uncategorized") is ignored.
     */
    suspend fun learnFromCorrection(vendorName: String, correctedCategory: String) {
        val keyword = vendorName.trim().lowercase()
        if (keyword.isEmpty()) return
        val category = categoryDao.getAll().first()
            .firstOrNull { it.name.equals(correctedCategory.trim(), ignoreCase = true) }
            ?: return
        keywordDao.insert(CategoryKeywordEntity(categoryId = category.id, keyword = keyword))
    }

    private data class Match(val id: String, val name: String, val score: Int)

    private suspend fun bestMatch(vendorName: String?, ocrText: String?): Match? {
        val haystack = listOfNotNull(vendorName, ocrText)
            .joinToString("\n")
            .lowercase()
        if (haystack.isBlank()) return null

        val categories = categoryDao.getAll().first()
        val keywordsByCategory = keywordDao.getAllOnce().groupBy { it.categoryId }

        var best: Match? = null
        for (category in categories) {
            var score = 0
            if (containsWord(haystack, category.name.lowercase())) {
                score += NAME_MATCH_WEIGHT
            }
            for (entry in keywordsByCategory[category.id].orEmpty()) {
                if (containsWord(haystack, entry.keyword)) score += entry.weight
            }
            if (score > 0 && score > (best?.score ?: 0)) {
                best = Match(category.id, category.name, score)
            }
        }
        return best
    }

    private fun containsWord(haystack: String, needle: String): Boolean =
        needle.isNotBlank() &&
            Regex("\\b${Regex.escape(needle)}\\b").containsMatchIn(haystack)

    companion object {
        const val UNCATEGORIZED = "Uncategorized"

        /** A category's own name in the text counts like one default keyword. */
        const val NAME_MATCH_WEIGHT = 1
    }
}
