package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        NotebookEntity::class,
        CustomerEntity::class,
        DailyNotebookEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class InkLiftDatabase : RoomDatabase() {
    abstract fun notebookDao(): NotebookDao
    abstract fun customerDao(): CustomerDao
    abstract fun dailyNotebookDao(): DailyNotebookDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notebooks ADD COLUMN lastScrollY INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notebooks ADD COLUMN lineNotesJson TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE notebooks ADD COLUMN draftPadJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        /**
         * Exposed SQL statements so pure-JVM unit tests can verify migration safety directly
         * without requiring an Android emulator download.
         */
        val MIGRATION_2_3_STATEMENTS: List<String> = listOf(
            """
            CREATE TABLE IF NOT EXISTS `customers` (
                `id` TEXT NOT NULL,
                `displayName` TEXT NOT NULL,
                `normalizedName` TEXT NOT NULL,
                `phone` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_customers_normalizedName` ON `customers` (`normalizedName`)",
            """
            CREATE TABLE IF NOT EXISTS `daily_notebooks` (
                `id` TEXT NOT NULL,
                `dateKey` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_notebooks_dateKey` ON `daily_notebooks` (`dateKey`)",
            "ALTER TABLE `notebooks` ADD COLUMN `customerId` TEXT",
            "ALTER TABLE `notebooks` ADD COLUMN `dailyNotebookId` TEXT",
            "CREATE INDEX IF NOT EXISTS `index_notebooks_customerId` ON `notebooks` (`customerId`)",
            "CREATE INDEX IF NOT EXISTS `index_notebooks_dailyNotebookId` ON `notebooks` (`dailyNotebookId`)"
        )

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (sql in MIGRATION_2_3_STATEMENTS) {
                    db.execSQL(sql)
                }
            }
        }

        @Volatile
        private var instance: InkLiftDatabase? = null

        fun getInstance(context: Context): InkLiftDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    InkLiftDatabase::class.java,
                    "inklift_notebooks.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
