package com.expensesnap.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/** How an expense record entered the system. */
enum class ExpenseSource {
    PHOTO,
    EMAIL_SHARE,
    MANUAL,
}

/**
 * A single expense record. Only structured extracted data is stored —
 * receipt images are never persisted (FR-12).
 *
 * [categoryId] is nullable: an expense whose category was deleted (and not
 * reassigned) becomes uncategorized rather than being lost.
 */
@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        )
    ],
    indices = [
        Index("categoryId"),
        Index("createdAt"),
        Index("date"),
    ],
)
data class ExpenseEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val vendor: String,
    /** Transaction date as epoch milliseconds. */
    val date: Long,
    /** Amount in USD (v1 is USD-only, FR-19). */
    val amount: Double,
    val categoryId: String?,
    val paymentMethod: String?,
    val source: ExpenseSource,
    /** Record creation time as epoch milliseconds; drives the 30-day purge (FR-11). */
    @ColumnInfo(defaultValue = "0")
    val createdAt: Long = System.currentTimeMillis(),
)
