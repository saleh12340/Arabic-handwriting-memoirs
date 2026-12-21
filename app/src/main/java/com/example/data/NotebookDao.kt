package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class NotebookSummaryRow(
    val id: String,
    val title: String,
    val direction: String,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val customerId: String?,
    val customerName: String?,
    val dailyNotebookId: String?,
    val dailyDateKey: String?
)

data class NotebookSearchRow(
    val id: String,
    val title: String,
    val direction: String,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val customerId: String?,
    val customerName: String?,
    val dailyNotebookId: String?,
    val dailyDateKey: String?,
    val lineNotesJson: String,
    val tokensJson: String
)

@Dao
interface NotebookDao {
    @Query("SELECT * FROM notebooks ORDER BY updatedAt DESC")
    fun observeAllNotebooks(): Flow<List<NotebookEntity>>

    @Query(
        """
        SELECT n.id, n.title, n.direction, n.wordCount, n.createdAt, n.updatedAt,
               n.customerId, c.displayName AS customerName,
               n.dailyNotebookId, d.dateKey AS dailyDateKey
        FROM notebooks n
        LEFT JOIN customers c ON c.id = n.customerId
        LEFT JOIN daily_notebooks d ON d.id = n.dailyNotebookId
        ORDER BY n.updatedAt DESC
        """
    )
    fun observeAllSummaries(): Flow<List<NotebookSummaryRow>>

    @Query(
        """
        SELECT n.id, n.title, n.direction, n.wordCount, n.createdAt, n.updatedAt,
               n.customerId, c.displayName AS customerName,
               n.dailyNotebookId, d.dateKey AS dailyDateKey
        FROM notebooks n
        LEFT JOIN customers c ON c.id = n.customerId
        LEFT JOIN daily_notebooks d ON d.id = n.dailyNotebookId
        WHERE n.customerId = :customerId
        ORDER BY n.updatedAt DESC
        """
    )
    fun observeSummariesForCustomer(customerId: String): Flow<List<NotebookSummaryRow>>

    @Query(
        """
        SELECT n.id, n.title, n.direction, n.wordCount, n.createdAt, n.updatedAt,
               n.customerId, c.displayName AS customerName,
               n.dailyNotebookId, d.dateKey AS dailyDateKey
        FROM notebooks n
        LEFT JOIN customers c ON c.id = n.customerId
        LEFT JOIN daily_notebooks d ON d.id = n.dailyNotebookId
        WHERE n.dailyNotebookId = :dailyId
        ORDER BY n.createdAt DESC
        """
    )
    fun observeSummariesForDaily(dailyId: String): Flow<List<NotebookSummaryRow>>

    @Query(
        """
        SELECT n.id, n.title, n.direction, n.wordCount, n.createdAt, n.updatedAt,
               n.customerId, NULL AS customerName,
               n.dailyNotebookId, NULL AS dailyDateKey
        FROM notebooks n
        WHERE n.customerId IS NULL AND n.dailyNotebookId IS NULL
        ORDER BY n.updatedAt DESC
        """
    )
    fun observeLegacySummaries(): Flow<List<NotebookSummaryRow>>

    @Query(
        """
        SELECT n.id, n.title, n.direction, n.wordCount, n.createdAt, n.updatedAt,
               n.customerId, c.displayName AS customerName,
               n.dailyNotebookId, d.dateKey AS dailyDateKey,
               n.lineNotesJson, n.tokensJson
        FROM notebooks n
        LEFT JOIN customers c ON c.id = n.customerId
        LEFT JOIN daily_notebooks d ON d.id = n.dailyNotebookId
        ORDER BY n.updatedAt DESC
        """
    )
    fun observeSearchRows(): Flow<List<NotebookSearchRow>>

    @Query("SELECT * FROM notebooks WHERE id = :id LIMIT 1")
    fun observeNotebook(id: String): Flow<NotebookEntity?>

    @Query("SELECT * FROM notebooks WHERE id = :id LIMIT 1")
    suspend fun getNotebookById(id: String): NotebookEntity?

    @Query("SELECT * FROM notebooks WHERE customerId = :customerId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestNotebookForCustomer(customerId: String): NotebookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotebook(notebook: NotebookEntity)

    @Query("UPDATE notebooks SET customerId = :customerId, updatedAt = :updatedAt WHERE id = :notebookId")
    suspend fun setNotebookCustomer(notebookId: String, customerId: String?, updatedAt: Long)

    @Query("UPDATE notebooks SET dailyNotebookId = :dailyNotebookId, updatedAt = :updatedAt WHERE id = :notebookId")
    suspend fun setNotebookDaily(notebookId: String, dailyNotebookId: String?, updatedAt: Long)

    @Query("UPDATE notebooks SET customerId = NULL WHERE customerId = :customerId")
    suspend fun detachAllNotebooksFromCustomer(customerId: String)

    @Query("DELETE FROM notebooks WHERE id = :id")
    suspend fun deleteNotebookById(id: String)
}
