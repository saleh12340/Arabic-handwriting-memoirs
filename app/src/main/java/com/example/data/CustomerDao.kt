package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class CustomerStatsRow(
    val id: String,
    val displayName: String,
    val normalizedName: String,
    val phone: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val notebookCount: Int,
    val lastActivityAt: Long
)

@Dao
interface CustomerDao {
    @Query(
        """
        SELECT c.id, c.displayName, c.normalizedName, c.phone, c.createdAt, c.updatedAt,
               COUNT(n.id) AS notebookCount,
               COALESCE(MAX(n.updatedAt), c.updatedAt) AS lastActivityAt
        FROM customers c
        LEFT JOIN notebooks n ON n.customerId = c.id
        GROUP BY c.id
        ORDER BY lastActivityAt DESC, c.displayName COLLATE NOCASE ASC
        """
    )
    fun observeCustomersWithStats(): Flow<List<CustomerStatsRow>>

    @Query(
        """
        SELECT c.id, c.displayName, c.normalizedName, c.phone, c.createdAt, c.updatedAt,
               COUNT(n.id) AS notebookCount,
               COALESCE(MAX(n.updatedAt), c.updatedAt) AS lastActivityAt
        FROM customers c
        LEFT JOIN notebooks n ON n.customerId = c.id
        WHERE c.id = :customerId
        GROUP BY c.id
        LIMIT 1
        """
    )
    fun observeCustomerWithStats(customerId: String): Flow<CustomerStatsRow?>

    @Query(
        """
        SELECT c.id, c.displayName, c.normalizedName, c.phone, c.createdAt, c.updatedAt,
               COUNT(n.id) AS notebookCount,
               COALESCE(MAX(n.updatedAt), c.updatedAt) AS lastActivityAt
        FROM customers c
        LEFT JOIN notebooks n ON n.customerId = c.id
        WHERE c.normalizedName = :normalizedName
        GROUP BY c.id
        LIMIT 1
        """
    )
    suspend fun getCustomerStatsByNormalizedName(normalizedName: String): CustomerStatsRow?

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun getCustomerByNormalizedName(normalizedName: String): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(customer: CustomerEntity): Long

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Query("UPDATE customers SET updatedAt = :updatedAt WHERE id = :customerId")
    suspend fun touchCustomer(customerId: String, updatedAt: Long)

    @Query("DELETE FROM customers WHERE id = :customerId")
    suspend fun deleteCustomerById(customerId: String)
}
