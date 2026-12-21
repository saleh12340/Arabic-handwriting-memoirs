package com.example.data

import androidx.room.withTransaction
import com.example.engine.CustomerNameNormalizer
import com.example.model.Customer
import com.example.model.CustomerCreationOutcome
import com.example.model.CustomerWithStats
import com.example.model.DailyNotebook
import com.example.model.DailyNotebookWithStats
import com.example.model.NotebookSearchIndexRow
import com.example.model.NotebookSummary
import com.example.model.WritingDirection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Transaction-safe repository managing Customers, Daily Journals, and single-source-of-truth
 * links to `NotebookEntity` rows without ever duplicating or deleting handwritten notes on unlink.
 */
class LedgerRepository(
    private val database: InkLiftDatabase
) {
    private val customerDao = database.customerDao()
    private val dailyDao = database.dailyNotebookDao()
    private val notebookDao = database.notebookDao()

    fun observeCustomersWithStats(): Flow<List<CustomerWithStats>> =
        customerDao.observeCustomersWithStats().map { rows -> rows.map { it.toDomain() } }

    fun observeCustomerWithStats(customerId: String): Flow<CustomerWithStats?> =
        customerDao.observeCustomerWithStats(customerId).map { it?.toDomain() }

    fun observeDailyNotebooksWithStats(): Flow<List<DailyNotebookWithStats>> =
        dailyDao.observeDailyNotebooksWithStats().map { rows -> rows.map { it.toDomain() } }

    fun observeDailyNotebookWithStats(dailyId: String): Flow<DailyNotebookWithStats?> =
        dailyDao.observeDailyNotebookWithStats(dailyId).map { it?.toDomain() }

    fun observeAllNotebookSummaries(): Flow<List<NotebookSummary>> =
        notebookDao.observeAllSummaries().map { rows -> rows.map { it.toDomain() } }

    fun observeSummariesForCustomer(customerId: String): Flow<List<NotebookSummary>> =
        notebookDao.observeSummariesForCustomer(customerId).map { rows -> rows.map { it.toDomain() } }

    fun observeSummariesForDaily(dailyId: String): Flow<List<NotebookSummary>> =
        notebookDao.observeSummariesForDaily(dailyId).map { rows -> rows.map { it.toDomain() } }

    fun observeLegacySummaries(): Flow<List<NotebookSummary>> =
        notebookDao.observeLegacySummaries().map { rows -> rows.map { it.toDomain() } }

    fun observeSearchIndexRows(): Flow<List<NotebookSearchIndexRow>> =
        notebookDao.observeSearchRows().map { rows -> rows.map { it.toSearchRow() } }

    suspend fun getCustomerById(id: String): Customer? = customerDao.getCustomerById(id)?.toDomain()

    suspend fun getDailyNotebookById(id: String): DailyNotebook? = dailyDao.getDailyNotebookById(id)?.toDomain()

    /**
     * Atomically creates a customer only if no existing customer shares the same `normalizedName`.
     * Safe against rapid double-taps and concurrent calls thanks to the UNIQUE index + transaction.
     */
    suspend fun createCustomerSafely(
        rawDisplayName: String,
        rawPhone: String? = null,
        defaultDirection: WritingDirection = WritingDirection.RTL
    ): CustomerCreationOutcome? {
        val displayName = CustomerNameNormalizer.cleanDisplayName(rawDisplayName)
        val normalized = CustomerNameNormalizer.normalize(displayName)
        if (normalized.isEmpty()) return null
        val phone = CustomerNameNormalizer.normalizePhone(rawPhone)

        return database.withTransaction {
            val existingStats = customerDao.getCustomerStatsByNormalizedName(normalized)
            if (existingStats != null) {
                return@withTransaction CustomerCreationOutcome.ExistingExact(existingStats.toDomain())
            }
            val now = System.currentTimeMillis()
            val entity = CustomerEntity(
                id = UUID.randomUUID().toString(),
                displayName = displayName,
                normalizedName = normalized,
                phone = phone,
                createdAt = now,
                updatedAt = now
            )
            val rowId = customerDao.insertIgnore(entity)
            if (rowId == -1L) {
                val raceWinner = customerDao.getCustomerStatsByNormalizedName(normalized)
                if (raceWinner != null) {
                    return@withTransaction CustomerCreationOutcome.ExistingExact(raceWinner.toDomain())
                }
            }
            // Provision the customer's single dedicated notebook immediately inside the same transaction
            notebookDao.upsertNotebook(
                NotebookEntity(
                    id = UUID.randomUUID().toString(),
                    title = displayName,
                    direction = defaultDirection.name,
                    tokensJson = "[]",
                    wordCount = 0,
                    createdAt = now,
                    updatedAt = now,
                    lastScrollY = 0,
                    lineNotesJson = "{}",
                    draftPadJson = "[]",
                    customerId = entity.id,
                    dailyNotebookId = null
                )
            )
            CustomerCreationOutcome.Created(entity.toDomain())
        }
    }

    /**
     * Updates a customer's display name and phone. Rejects renaming if another customer
     * already owns the target `normalizedName`.
     */
    suspend fun updateCustomer(
        customerId: String,
        rawDisplayName: String,
        rawPhone: String?
    ): Boolean {
        val displayName = CustomerNameNormalizer.cleanDisplayName(rawDisplayName)
        val normalized = CustomerNameNormalizer.normalize(displayName)
        if (normalized.isEmpty()) return false
        val phone = CustomerNameNormalizer.normalizePhone(rawPhone)

        return database.withTransaction {
            val existing = customerDao.getCustomerById(customerId) ?: return@withTransaction false
            val conflict = customerDao.getCustomerByNormalizedName(normalized)
            if (conflict != null && conflict.id != customerId) {
                return@withTransaction false
            }
            customerDao.updateCustomer(
                existing.copy(
                    displayName = displayName,
                    normalizedName = normalized,
                    phone = phone,
                    updatedAt = System.currentTimeMillis()
                )
            )
            true
        }
    }

    /**
     * Safely removes a customer profile while preserving every handwritten notebook (sets customerId = NULL).
     */
    suspend fun deleteCustomerKeepNotebooks(customerId: String) {
        database.withTransaction {
            notebookDao.detachAllNotebooksFromCustomer(customerId)
            customerDao.deleteCustomerById(customerId)
        }
    }

    /**
     * Returns the single `DailyNotebook` for the given calendar date (`YYYY-MM-DD`),
     * creating it once atomically if it does not yet exist.
     */
    suspend fun getOrCreateDailyNotebook(dateKey: String): DailyNotebook {
        val safeDateKey = if (CustomerNameNormalizer.isValidDateKey(dateKey)) {
            dateKey.trim()
        } else {
            CustomerNameNormalizer.todayDateKey()
        }
        return database.withTransaction {
            val existing = dailyDao.getDailyNotebookByDateKey(safeDateKey)
            if (existing != null) return@withTransaction existing.toDomain()

            val now = System.currentTimeMillis()
            val entity = DailyNotebookEntity(
                id = UUID.randomUUID().toString(),
                dateKey = safeDateKey,
                createdAt = now,
                updatedAt = now
            )
            val rowId = dailyDao.insertIgnore(entity)
            if (rowId == -1L) {
                val raceWinner = dailyDao.getDailyNotebookByDateKey(safeDateKey)
                if (raceWinner != null) return@withTransaction raceWinner.toDomain()
            }
            entity.toDomain()
        }
    }

    private suspend fun resolveOrCreateDailyId(dateKey: String, now: Long): String {
        val validKey = if (CustomerNameNormalizer.isValidDateKey(dateKey)) {
            dateKey
        } else {
            CustomerNameNormalizer.todayDateKey()
        }
        val existingDaily = dailyDao.getDailyNotebookByDateKey(validKey)
        if (existingDaily != null) {
            dailyDao.touchDailyNotebook(existingDaily.id, now)
            return existingDaily.id
        }
        val createdDaily = DailyNotebookEntity(
            id = UUID.randomUUID().toString(),
            dateKey = validKey,
            createdAt = now,
            updatedAt = now
        )
        val rowId = dailyDao.insertIgnore(createdDaily)
        return if (rowId == -1L) {
            dailyDao.getDailyNotebookByDateKey(validKey)?.id ?: createdDaily.id
        } else {
            createdDaily.id
        }
    }

    /**
     * Enforces ONE dedicated notebook per customer without losing legacy data.
     * Returns the customer's existing notebook (latest updated if duplicates existed in old data),
     * or atomically creates a single notebook titled after the customer.
     */
    suspend fun getOrCreateCustomerNotebook(
        customerId: String,
        direction: WritingDirection = WritingDirection.RTL,
        dateKey: String? = null,
        preferredTitle: String? = null
    ): NotebookEntity {
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val resolvedDailyId = dateKey?.let { resolveOrCreateDailyId(it, now) }
            val existing = notebookDao.getLatestNotebookForCustomer(customerId)
            if (existing != null) {
                if (existing.dailyNotebookId == null && resolvedDailyId != null) {
                    notebookDao.setNotebookDaily(existing.id, resolvedDailyId, now)
                    customerDao.touchCustomer(customerId, now)
                    return@withTransaction existing.copy(
                        dailyNotebookId = resolvedDailyId,
                        updatedAt = now
                    )
                }
                return@withTransaction existing
            }

            val customer = customerDao.getCustomerById(customerId)
            val safeTitle = preferredTitle?.trim()?.takeIf { it.isNotEmpty() }
                ?: customer?.displayName?.takeIf { it.isNotBlank() }
                ?: "دفتر عميل"

            customerDao.touchCustomer(customerId, now)
            val entity = NotebookEntity(
                id = UUID.randomUUID().toString(),
                title = safeTitle,
                direction = direction.name,
                tokensJson = "[]",
                wordCount = 0,
                createdAt = now,
                updatedAt = now,
                lastScrollY = 0,
                lineNotesJson = "{}",
                draftPadJson = "[]",
                customerId = customerId,
                dailyNotebookId = resolvedDailyId
            )
            notebookDao.upsertNotebook(entity)
            entity
        }
    }

    /**
     * When [customerId] is provided, reuses the customer's single dedicated notebook instead of
     * creating duplicates. General daily notes ([customerId] == null) remain independent.
     */
    suspend fun createLinkedNotebook(
        title: String,
        direction: WritingDirection,
        customerId: String? = null,
        dateKey: String? = null
    ): NotebookEntity {
        if (customerId != null) {
            return getOrCreateCustomerNotebook(
                customerId = customerId,
                direction = direction,
                dateKey = dateKey,
                preferredTitle = title
            )
        }
        val safeTitle = title.trim().ifEmpty { "ملاحظة جديدة" }
        return database.withTransaction {
            val now = System.currentTimeMillis()
            val resolvedDailyId = dateKey?.let { resolveOrCreateDailyId(it, now) }
            val entity = NotebookEntity(
                id = UUID.randomUUID().toString(),
                title = safeTitle,
                direction = direction.name,
                tokensJson = "[]",
                wordCount = 0,
                createdAt = now,
                updatedAt = now,
                lastScrollY = 0,
                lineNotesJson = "{}",
                draftPadJson = "[]",
                customerId = null,
                dailyNotebookId = resolvedDailyId
            )
            notebookDao.upsertNotebook(entity)
            entity
        }
    }

    /**
     * Links or re-links an existing notebook (including legacy uncategorized notebooks) to a customer.
     * Never modifies tokensJson, lineNotesJson, draftPadJson, or id.
     */
    suspend fun linkNotebookToCustomer(notebookId: String, customerId: String?) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            notebookDao.setNotebookCustomer(notebookId, customerId, now)
            if (customerId != null) {
                customerDao.touchCustomer(customerId, now)
            }
        }
    }

    /**
     * Safely unlinks a customer from a notebook. The notebook and all handwriting remain intact.
     */
    suspend fun unlinkCustomerFromNotebook(notebookId: String) {
        linkNotebookToCustomer(notebookId, null)
    }

    private fun CustomerEntity.toDomain() = Customer(
        id = id,
        displayName = displayName,
        normalizedName = normalizedName,
        phone = phone,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun CustomerStatsRow.toDomain() = CustomerWithStats(
        id = id,
        displayName = displayName,
        normalizedName = normalizedName,
        phone = phone,
        createdAt = createdAt,
        updatedAt = updatedAt,
        notebookCount = notebookCount,
        lastActivityAt = lastActivityAt
    )

    private fun DailyNotebookEntity.toDomain() = DailyNotebook(
        id = id,
        dateKey = dateKey,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun DailyNotebookStatsRow.toDomain() = DailyNotebookWithStats(
        id = id,
        dateKey = dateKey,
        createdAt = createdAt,
        updatedAt = updatedAt,
        noteCount = noteCount,
        customerNoteCount = customerNoteCount,
        generalNoteCount = generalNoteCount,
        lastActivityAt = lastActivityAt
    )

    private fun NotebookSummaryRow.toDomain() = NotebookSummary(
        id = id,
        title = title,
        direction = runCatching { WritingDirection.valueOf(direction) }.getOrDefault(WritingDirection.RTL),
        wordCount = wordCount,
        createdAt = createdAt,
        updatedAt = updatedAt,
        customerId = customerId,
        customerName = customerName,
        dailyNotebookId = dailyNotebookId,
        dailyDateKey = dailyDateKey
    )

    private fun NotebookSearchRow.toSearchRow(): NotebookSearchIndexRow {
        val dir = runCatching { WritingDirection.valueOf(direction) }.getOrDefault(WritingDirection.RTL)
        val notes = VectorSerializer.deserializeLineNotes(lineNotesJson)
        val typedText = extractTypedTextSafely(tokensJson)
        return NotebookSearchIndexRow(
            id = id,
            title = title,
            direction = dir,
            wordCount = wordCount,
            createdAt = createdAt,
            updatedAt = updatedAt,
            customerId = customerId,
            customerName = customerName,
            dailyNotebookId = dailyNotebookId,
            dailyDateKey = dailyDateKey,
            lineNotes = notes,
            searchableTypedText = typedText
        )
    }

    private fun extractTypedTextSafely(tokensJson: String): String {
        if (tokensJson.isBlank() || tokensJson == "[]" || !tokensJson.contains("\"text\"")) {
            return ""
        }
        return runCatching {
            VectorSerializer.deserialize(tokensJson)
                .mapNotNull { it.text?.takeIf { t -> t.isNotBlank() } }
                .joinToString(" ")
        }.getOrDefault("")
    }
}
