package com.expensesnap.app.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.expensesnap.app.ExpenseSnapApplication
import com.expensesnap.app.data.CategoryDao
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.data.CategoryKeywordDao
import com.expensesnap.app.data.CategoryKeywordEntity
import com.expensesnap.app.data.ExpenseDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Category management (FR-10): add, rename, and delete categories, and edit
 * each category's classification keywords. Deleting a category that expenses
 * still reference goes through [PendingDelete] so the UI can prompt for
 * reassignment instead of silently orphaning records; deleting the last
 * remaining category is disallowed to avoid an unassignable state. A deleted
 * category's keywords go with it (CASCADE foreign key).
 */
class CategoryViewModel(
    private val categoryDao: CategoryDao,
    private val expenseDao: ExpenseDao,
    private val keywordDao: CategoryKeywordDao,
) : ViewModel() {

    /** A delete request awaiting the user's reassignment choice. */
    data class PendingDelete(val category: CategoryEntity, val expenseCount: Int)

    val categories: StateFlow<List<CategoryEntity>> = categoryDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var pendingDelete by mutableStateOf<PendingDelete?>(null)
        private set

    /**
     * Adds a category named [name]. Invokes [onResult] with null on success
     * or a user-facing error message (blank/duplicate name) to show inline.
     */
    fun add(name: String, onResult: (String?) -> Unit = {}) {
        viewModelScope.launch {
            val error = validateName(name, excludeId = null)
            if (error == null) {
                categoryDao.insert(CategoryEntity(name = name.trim()))
            }
            onResult(error)
        }
    }

    /**
     * Renames [category] to [newName]. Expenses reference categories by id,
     * so the new name shows up everywhere without touching expense rows.
     */
    fun rename(category: CategoryEntity, newName: String, onResult: (String?) -> Unit = {}) {
        viewModelScope.launch {
            val error = validateName(newName, excludeId = category.id)
            if (error == null) {
                categoryDao.update(category.copy(name = newName.trim()))
            }
            onResult(error)
        }
    }

    /**
     * Starts deleting [category]: unused categories are removed immediately;
     * a category still referenced by expenses sets [pendingDelete] so the UI
     * can prompt for reassignment (FR-10). The last remaining category is
     * never deleted.
     */
    fun requestDelete(category: CategoryEntity) {
        viewModelScope.launch {
            if (categoryDao.count() <= 1) return@launch
            val expenseCount = expenseDao.countByCategory(category.id)
            if (expenseCount == 0) {
                categoryDao.delete(category)
            } else {
                pendingDelete = PendingDelete(category, expenseCount)
            }
        }
    }

    /**
     * Completes a pending delete, moving the category's expenses to
     * [reassignToCategoryId] (or to uncategorized when null).
     */
    fun confirmDelete(reassignToCategoryId: String?) {
        val pending = pendingDelete ?: return
        viewModelScope.launch {
            categoryDao.deleteAndReassign(pending.category, reassignToCategoryId)
            pendingDelete = null
        }
    }

    fun cancelDelete() {
        pendingDelete = null
    }

    /** Reactive keyword list for one category's keyword-management dialog. */
    fun keywordsFor(categoryId: String): Flow<List<CategoryKeywordEntity>> =
        keywordDao.getForCategory(categoryId)

    /**
     * Adds [keyword] (normalized to lowercase) to [category]. Invokes
     * [onResult] with null on success or an inline-displayable error for a
     * blank or duplicate keyword.
     */
    fun addKeyword(
        category: CategoryEntity,
        keyword: String,
        onResult: (String?) -> Unit = {},
    ) {
        viewModelScope.launch {
            val normalized = keyword.trim().lowercase()
            val error = when {
                normalized.isEmpty() -> "Keyword can't be blank"
                keywordDao.getForCategory(category.id).first()
                    .any { it.keyword == normalized } ->
                    "\"$normalized\" is already a keyword of ${category.name}"
                else -> null
            }
            if (error == null) {
                keywordDao.insert(
                    CategoryKeywordEntity(categoryId = category.id, keyword = normalized)
                )
            }
            onResult(error)
        }
    }

    fun removeKeyword(keyword: CategoryKeywordEntity) {
        viewModelScope.launch { keywordDao.delete(keyword) }
    }

    private suspend fun validateName(name: String, excludeId: String?): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "Category name can't be blank"
        val duplicate = categoryDao.getAll().first().any {
            it.id != excludeId && it.name.equals(trimmed, ignoreCase = true)
        }
        return if (duplicate) "A category named \"$trimmed\" already exists" else null
    }

    companion object {
        /** Factory wiring DAOs from the application's database singleton. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as ExpenseSnapApplication
                CategoryViewModel(
                    categoryDao = app.database.categoryDao(),
                    expenseDao = app.database.expenseDao(),
                    keywordDao = app.database.categoryKeywordDao(),
                )
            }
        }
    }
}
