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
    /** Amount as printed on the receipt, in [currency] (the ORIGINAL amount). */
    val amount: Double,
    val categoryId: String?,
    val paymentMethod: String?,
    val source: ExpenseSource,
    /** Record creation time as epoch milliseconds; drives the 30-day purge (FR-11). */
    @ColumnInfo(defaultValue = "0")
    val createdAt: Long = System.currentTimeMillis(),
    /**
     * ISO 4217 code of the original amount (FR-20). With multi-currency off
     * every record is written as USD, matching v1 behavior exactly.
     */
    @ColumnInfo(defaultValue = "USD")
    val currency: String = Currency.USD.code,
    /**
     * FR-21 conversion snapshot, or nulls when no conversion applies/succeeded.
     * The original [amount]/[currency] are never overwritten — these four
     * fields make the conversion reproducible and auditable without ever
     * re-querying the rate API.
     */
    val convertedAmount: Double? = null,
    /** ISO 4217 code [convertedAmount] is denominated in (the primary at save time). */
    val convertedTo: String? = null,
    /** Units of [convertedTo] per one unit of [currency] that were applied. */
    val conversionRate: Double? = null,
    /**
     * UTC-midnight millis of the date the applied rate was published for.
     * Differs from [date] when a weekend/holiday forced a fallback to the
     * most recent prior published rate.
     */
    val rateDate: Long? = null,
) {
    /**
     * This expense's value in [primaryCode], or null when it cannot be
     * expressed in that currency yet (foreign record with no stored
     * conversion to the current primary). Callers must surface — never
     * silently drop — null results.
     */
    fun amountIn(primaryCode: String): Double? = when {
        currency == primaryCode -> amount
        convertedTo == primaryCode -> convertedAmount
        else -> null
    }

    /** True when the stored conversion used a prior date's rate (weekend/holiday). */
    val usedFallbackRateDate: Boolean
        get() = rateDate != null && rateDate != date
}
