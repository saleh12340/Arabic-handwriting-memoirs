package com.example.model

enum class HomeTab {
    CUSTOMERS,
    DAILY
}

enum class CustomerSortOption {
    LAST_ACTIVITY,
    NAME
}

enum class SearchFilterType {
    ALL,
    RECENT,
    CUSTOMER,
    DATE,
    MONTH,
    YEAR
}

data class Customer(
    val id: String,
    val displayName: String,
    val normalizedName: String,
    val phone: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

data class CustomerWithStats(
    val id: String,
    val displayName: String,
    val normalizedName: String,
    val phone: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val notebookCount: Int,
    val lastActivityAt: Long
)

data class DailyNotebook(
    val id: String,
    val dateKey: String,
    val createdAt: Long,
    val updatedAt: Long
)

data class DailyNotebookWithStats(
    val id: String,
    val dateKey: String,
    val createdAt: Long,
    val updatedAt: Long,
    val noteCount: Int,
    val customerNoteCount: Int,
    val generalNoteCount: Int,
    val lastActivityAt: Long
)

/**
 * Lightweight notebook metadata row used in Customers, Daily Journals, and Legacy lists
 * so heavy vector blobs (`tokensJson`, `draftPadJson`) are never deserialized during scrolling.
 */
data class NotebookSummary(
    val id: String,
    val title: String,
    val direction: WritingDirection,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val customerId: String? = null,
    val customerName: String? = null,
    val dailyNotebookId: String? = null,
    val dailyDateKey: String? = null
) {
    val isLegacyUnlinked: Boolean
        get() = customerId == null && dailyNotebookId == null
}

/**
 * Search-only projection containing saved searchable `lineNotesJson` and extracted typed text
 * (no raw vector handwriting strokes).
 */
data class NotebookSearchIndexRow(
    val id: String,
    val title: String,
    val direction: WritingDirection,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val customerId: String? = null,
    val customerName: String? = null,
    val dailyNotebookId: String? = null,
    val dailyDateKey: String? = null,
    val lineNotes: Map<Int, String> = emptyMap(),
    val searchableTypedText: String = ""
)

data class UnifiedSearchResult(
    val notebookId: String,
    val title: String,
    val customerId: String?,
    val customerName: String?,
    val dailyNotebookId: String?,
    val dailyDateKey: String?,
    val displayDateKey: String,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val snippet: String? = null,
    val matchedInCustomer: Boolean = false
)

sealed class CustomerCreationOutcome {
    data class Created(val customer: Customer) : CustomerCreationOutcome()
    data class ExistingExact(val customer: CustomerWithStats) : CustomerCreationOutcome()
}
