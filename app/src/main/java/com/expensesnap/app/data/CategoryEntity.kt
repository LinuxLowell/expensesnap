package com.expensesnap.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * An expense category. Default categories are seeded on first launch (FR-9);
 * users can add, rename, and delete categories (FR-10). Classification
 * keywords live in [CategoryKeywordEntity].
 */
@Entity(
    tableName = "categories",
    indices = [Index(value = ["name"], unique = true)],
)
data class CategoryEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val isDefault: Boolean = false,
    /** Row creation time as epoch milliseconds. */
    @ColumnInfo(defaultValue = "0")
    val createdAt: Long = System.currentTimeMillis(),
)
