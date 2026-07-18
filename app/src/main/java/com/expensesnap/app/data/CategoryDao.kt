package com.expensesnap.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    /**
     * Deletes a category. Expenses still referencing it are set to
     * uncategorized (null) by the SET_NULL foreign key on [ExpenseEntity].
     */
    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("SELECT * FROM categories ORDER BY name ASC")
    fun getAll(): Flow<List<CategoryEntity>>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Query("UPDATE expenses SET categoryId = :newCategoryId WHERE categoryId = :oldCategoryId")
    suspend fun reassignExpenses(oldCategoryId: String, newCategoryId: String?)

    /**
     * Deletes [category] after moving its expenses to [reassignToCategoryId]
     * (or to uncategorized when null). Used by the category-management UI
     * (Phase 7) to implement reassignment-on-delete (FR-10).
     */
    @Transaction
    suspend fun deleteAndReassign(category: CategoryEntity, reassignToCategoryId: String?) {
        reassignExpenses(category.id, reassignToCategoryId)
        delete(category)
    }
}
