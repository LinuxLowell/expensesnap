package com.expensesnap.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * A classification keyword belonging to a category. [CategoryClassifier]
 * matches these against a receipt's vendor and OCR text to auto-assign a
 * category; users edit them on the category-management screen, and reviewing
 * a wrongly auto-assigned expense adds the vendor here automatically
 * (the learn-from-correction feedback loop).
 *
 * Keywords are stored lowercase. The unique (categoryId, keyword) index makes
 * repeated learning of the same vendor a no-op, and the CASCADE foreign key
 * removes a category's keywords when the category itself is deleted.
 */
@Entity(
    tableName = "category_keywords",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["categoryId", "keyword"], unique = true)],
)
data class CategoryKeywordEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val categoryId: String,
    /** Lowercase match text; may be multi-word (e.g. "trader joe"). */
    val keyword: String,
    /** Match strength; reserved for future tuning. */
    @ColumnInfo(defaultValue = "1")
    val weight: Int = 1,
)
