package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notebooks",
    indices = [
        Index(value = ["customerId"]),
        Index(value = ["dailyNotebookId"])
    ]
)
data class NotebookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val direction: String,
    val tokensJson: String,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val lastScrollY: Int = 0,
    val lineNotesJson: String = "{}",
    val draftPadJson: String = "[]",
    val customerId: String? = null,
    val dailyNotebookId: String? = null
)
