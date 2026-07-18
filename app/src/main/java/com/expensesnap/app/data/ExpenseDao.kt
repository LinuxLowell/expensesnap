package com.expensesnap.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(expense: ExpenseEntity)

    @Update
    suspend fun update(expense: ExpenseEntity)

    @Delete
    suspend fun delete(expense: ExpenseEntity)

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getById(id: String): ExpenseEntity?

    /** Expenses whose transaction date falls within [from, to] (epoch millis, inclusive). */
    @Query("SELECT * FROM expenses WHERE date BETWEEN :from AND :to ORDER BY date DESC")
    fun getByDateRange(from: Long, to: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY date DESC")
    fun getAll(): Flow<List<ExpenseEntity>>

    /**
     * Deletes expenses created before [cutoffEpochMillis]; backbone of the
     * 30-day retention purge (FR-11/NFR-3). Returns the number of rows deleted.
     */
    @Query("DELETE FROM expenses WHERE createdAt < :cutoffEpochMillis")
    suspend fun deleteCreatedBefore(cutoffEpochMillis: Long): Int

    /**
     * Number of expenses referencing [categoryId]; drives the
     * reassignment-on-delete prompt in category management (FR-10).
     */
    @Query("SELECT COUNT(*) FROM expenses WHERE categoryId = :categoryId")
    suspend fun countByCategory(categoryId: String): Int
}
