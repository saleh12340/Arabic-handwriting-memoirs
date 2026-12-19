package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [NotebookEntity::class], version = 1, exportSchema = false)
abstract class InkLiftDatabase : RoomDatabase() {
    abstract fun notebookDao(): NotebookDao

    companion object {
        @Volatile
        private var instance: InkLiftDatabase? = null

        fun getInstance(context: Context): InkLiftDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    InkLiftDatabase::class.java,
                    "inklift_notebooks.db"
                ).build().also { instance = it }
            }
        }
    }
}
