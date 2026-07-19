package com.expensesnap.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/**
 * One cached exchange-rate lookup (FR-21). Keyed by the *requested*
 * transaction date plus the currency pair, so a repeat conversion for the
 * same expense date never re-queries the network and still works offline.
 *
 * [rateDate] is the date the rate was actually published for. It equals
 * [requestDate] on a normal banking day; on a weekend/holiday it is the most
 * recent prior date that had a published rate, and the UI labels the
 * conversion with it.
 */
@Entity(
    tableName = "exchange_rates",
    primaryKeys = ["requestDate", "base", "quote"],
)
data class ExchangeRateEntity(
    /** UTC-midnight epoch millis of the transaction date the rate was requested for. */
    val requestDate: Long,
    /** ISO 4217 code of the expense's original currency. */
    val base: String,
    /** ISO 4217 code of the currency converted to. */
    val quote: String,
    /** Units of [quote] per one unit of [base]. */
    val rate: Double,
    /** UTC-midnight epoch millis of the date the rate was published for. */
    val rateDate: Long,
)

@Dao
interface ExchangeRateDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rate: ExchangeRateEntity)

    @Query(
        "SELECT * FROM exchange_rates " +
            "WHERE requestDate = :requestDate AND base = :base AND quote = :quote"
    )
    suspend fun get(requestDate: Long, base: String, quote: String): ExchangeRateEntity?
}
