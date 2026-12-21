package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "daily_notebooks",
    indices = [
        Index(value = ["dateKey"], unique = true)
    ]
)
data class DailyNotebookEntity(
    @PrimaryKey val id: String,
    val dateKey: String,
    val createdAt: Long,
    val updatedAt: Long
)
