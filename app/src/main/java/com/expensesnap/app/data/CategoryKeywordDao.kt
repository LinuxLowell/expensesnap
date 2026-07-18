package com.expensesnap.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryKeywordDao {

    /** Duplicate (categoryId, keyword) pairs are ignored via the unique index. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(keyword: CategoryKeywordEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(keywords: List<CategoryKeywordEntity>)

    @Delete
    suspend fun delete(keyword: CategoryKeywordEntity)

    /** One-shot load for a classification pass. */
    @Query("SELECT * FROM category_keywords")
    suspend fun getAllOnce(): List<CategoryKeywordEntity>

    /** Reactive keyword list for one category's management UI. */
    @Query("SELECT * FROM category_keywords WHERE categoryId = :categoryId ORDER BY keyword ASC")
    fun getForCategory(categoryId: String): Flow<List<CategoryKeywordEntity>>

    @Query("SELECT COUNT(*) FROM category_keywords")
    suspend fun count(): Int
}
