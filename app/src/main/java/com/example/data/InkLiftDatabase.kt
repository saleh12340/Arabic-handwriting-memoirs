package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [NotebookEntity::class], version = 2, exportSchema = false)
abstract class InkLiftDatabase : RoomDatabase() {
    abstract fun notebookDao(): NotebookDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notebooks ADD COLUMN lastScrollY INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notebooks ADD COLUMN lineNotesJson TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE notebooks ADD COLUMN draftPadJson TEXT NOT NULL DEFAULT '[]'")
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
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
