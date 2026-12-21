package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class DailyNotebookStatsRow(
    val id: String,
    val dateKey: String,
    val createdAt: Long,
    val updatedAt: Long,
    val noteCount: Int,
    val customerNoteCount: Int,
    val generalNoteCount: Int,
    val lastActivityAt: Long
)

@Dao
interface DailyNotebookDao {
    @Query(
        """
        SELECT d.id, d.dateKey, d.createdAt, d.updatedAt,
               COUNT(n.id) AS noteCount,
               SUM(CASE WHEN n.customerId IS NOT NULL THEN 1 ELSE 0 END) AS customerNoteCount,
               SUM(CASE WHEN n.customerId IS NULL AND n.id IS NOT NULL THEN 1 ELSE 0 END) AS generalNoteCount,
               COALESCE(MAX(n.updatedAt), d.updatedAt) AS lastActivityAt
        FROM daily_notebooks d
        LEFT JOIN notebooks n ON n.dailyNotebookId = d.id
        GROUP BY d.id
        ORDER BY d.dateKey DESC
        """
    )
    fun observeDailyNotebooksWithStats(): Flow<List<DailyNotebookStatsRow>>

    @Query(
        """
        SELECT d.id, d.dateKey, d.createdAt, d.updatedAt,
               COUNT(n.id) AS noteCount,
               SUM(CASE WHEN n.customerId IS NOT NULL THEN 1 ELSE 0 END) AS customerNoteCount,
               SUM(CASE WHEN n.customerId IS NULL AND n.id IS NOT NULL THEN 1 ELSE 0 END) AS generalNoteCount,
               COALESCE(MAX(n.updatedAt), d.updatedAt) AS lastActivityAt
        FROM daily_notebooks d
        LEFT JOIN notebooks n ON n.dailyNotebookId = d.id
        WHERE d.id = :dailyId
        GROUP BY d.id
        LIMIT 1
        """
    )
    fun observeDailyNotebookWithStats(dailyId: String): Flow<DailyNotebookStatsRow?>

    @Query("SELECT * FROM daily_notebooks WHERE id = :id LIMIT 1")
    suspend fun getDailyNotebookById(id: String): DailyNotebookEntity?

    @Query("SELECT * FROM daily_notebooks WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getDailyNotebookByDateKey(dateKey: String): DailyNotebookEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(dailyNotebook: DailyNotebookEntity): Long

    @Query("UPDATE daily_notebooks SET updatedAt = :updatedAt WHERE id = :dailyId")
    suspend fun touchDailyNotebook(dailyId: String, updatedAt: Long)
}
