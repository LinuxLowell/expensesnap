package com.expensesnap.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter
    fun fromExpenseSource(source: ExpenseSource): String = source.name

    @TypeConverter
    fun toExpenseSource(name: String): ExpenseSource = ExpenseSource.valueOf(name)
}

@Database(
    entities = [ExpenseEntity::class, CategoryEntity::class, CategoryKeywordEntity::class],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun expenseDao(): ExpenseDao

    abstract fun categoryDao(): CategoryDao

    abstract fun categoryKeywordDao(): CategoryKeywordDao

    companion object {
        private const val DATABASE_NAME = "expensesnap.db"

        /**
         * v1 -> v2: user-editable classification keywords. Adds
         * categories.createdAt and the category_keywords table (schema must
         * match what Room generates for [CategoryKeywordEntity] exactly).
         * Starter keywords are seeded by [DatabaseSeeder] on next launch, not
         * here, so seeding logic lives in one place.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `categories` ADD COLUMN `createdAt` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `category_keywords` (" +
                        "`id` TEXT NOT NULL, " +
                        "`categoryId` TEXT NOT NULL, " +
                        "`keyword` TEXT NOT NULL, " +
                        "`weight` INTEGER NOT NULL DEFAULT 1, " +
                        "PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_category_keywords_categoryId_keyword` " +
                        "ON `category_keywords` (`categoryId`, `keyword`)"
                )
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME,
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
