package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "customers",
    indices = [
        Index(value = ["normalizedName"], unique = true)
    ]
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val normalizedName: String,
    val phone: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)
