package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notebooks")
data class NotebookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val direction: String,
    val tokensJson: String,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long
)
