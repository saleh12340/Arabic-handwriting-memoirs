package com.example.engine

import com.example.model.NotebookSearchIndexRow
import com.example.model.SearchFilterType
import com.example.model.UnifiedSearchResult

/**
 * Pure JVM unified search across customer names, notebook titles, saved typed tokens,
 * saved searchable line annotations (`lineNotes`), dates, and Arabic/English digits.
 *
 * Does NOT perform OCR on raw vector handwriting strokes.
 */
object UnifiedSearchEngine {

    const val RECENT_WINDOW_MS: Long = 14L * 24L * 60L * 60L * 1000L

    fun search(
        rows: List<NotebookSearchIndexRow>,
        rawQuery: String,
        filterType: SearchFilterType = SearchFilterType.ALL,
        selectedCustomerId: String? = null,
        selectedDateKey: String? = null,
        selectedMonthKey: String? = null, // YYYY-MM
        selectedYear: String? = null,     // YYYY
        nowMillis: Long = System.currentTimeMillis()
    ): List<UnifiedSearchResult> {
        val trimmedQuery = rawQuery.trim()
        val hasQuery = trimmedQuery.isNotEmpty()
        val results = mutableListOf<UnifiedSearchResult>()

        for (row in rows) {
            val effectiveDateKey = row.dailyDateKey
                ?: CustomerNameNormalizer.dateKeyFromMillis(row.createdAt)

            // Apply structured filter
            val matchesFilter = when (filterType) {
                SearchFilterType.ALL -> true
                SearchFilterType.RECENT -> (nowMillis - row.updatedAt) <= RECENT_WINDOW_MS
                SearchFilterType.CUSTOMER -> {
                    selectedCustomerId.isNullOrBlank() || row.customerId == selectedCustomerId
                }
                SearchFilterType.DATE -> {
                    selectedDateKey.isNullOrBlank() || effectiveDateKey == selectedDateKey
                }
                SearchFilterType.MONTH -> {
                    selectedMonthKey.isNullOrBlank() || effectiveDateKey.startsWith(selectedMonthKey)
                }
                SearchFilterType.YEAR -> {
                    selectedYear.isNullOrBlank() || effectiveDateKey.startsWith(selectedYear)
                }
            }
            if (!matchesFilter) continue

            if (!hasQuery) {
                val previewSnippet = row.lineNotes.entries.minByOrNull { it.key }?.let { (lineIdx, text) ->
                    "س${lineIdx + 1}: $text"
                } ?: row.searchableTypedText.takeIf { it.isNotBlank() }?.let {
                    trimSnippet(it)
                }
                results.add(
                    UnifiedSearchResult(
                        notebookId = row.id,
                        title = row.title,
                        customerId = row.customerId,
                        customerName = row.customerName,
                        dailyNotebookId = row.dailyNotebookId,
                        dailyDateKey = row.dailyDateKey,
                        displayDateKey = effectiveDateKey,
                        wordCount = row.wordCount,
                        createdAt = row.createdAt,
                        updatedAt = row.updatedAt,
                        snippet = previewSnippet,
                        matchedInCustomer = false
                    )
                )
                continue
            }

            val displayDate = CustomerNameNormalizer.formatDisplayDate(effectiveDateKey)
            val customerHit = !row.customerName.isNullOrBlank() &&
                SmartSearchEngine.matchesQuery(row.customerName, trimmedQuery)
            val titleHit = SmartSearchEngine.matchesQuery(row.title, trimmedQuery)
            val dateHit = SmartSearchEngine.matchesQuery("$effectiveDateKey $displayDate", trimmedQuery)
            val matchedLines = row.lineNotes.entries
                .sortedBy { it.key }
                .filter { (_, text) -> SmartSearchEngine.matchesQuery(text, trimmedQuery) }
            val typedHit = row.searchableTypedText.isNotBlank() &&
                SmartSearchEngine.matchesQuery(row.searchableTypedText, trimmedQuery)

            val combined = buildString {
                append(row.title)
                if (!row.customerName.isNullOrBlank()) append(' ').append(row.customerName)
                append(' ').append(effectiveDateKey).append(' ').append(displayDate)
                if (row.searchableTypedText.isNotBlank()) append(' ').append(row.searchableTypedText)
                if (row.lineNotes.isNotEmpty()) append(' ').append(row.lineNotes.values.joinToString(" "))
            }
            val combinedHit = SmartSearchEngine.matchesQuery(combined, trimmedQuery)

            if (customerHit || titleHit || dateHit || matchedLines.isNotEmpty() || typedHit || combinedHit) {
                val snippet = matchedLines.firstOrNull()?.let { (lineIdx, text) ->
                    "س${lineIdx + 1}: ${trimSnippet(text)}"
                } ?: if (typedHit) {
                    trimSnippet(row.searchableTypedText)
                } else {
                    row.lineNotes.entries.minByOrNull { it.key }?.let { (lineIdx, text) ->
                        "س${lineIdx + 1}: ${trimSnippet(text)}"
                    }
                }
                results.add(
                    UnifiedSearchResult(
                        notebookId = row.id,
                        title = row.title,
                        customerId = row.customerId,
                        customerName = row.customerName,
                        dailyNotebookId = row.dailyNotebookId,
                        dailyDateKey = row.dailyDateKey,
                        displayDateKey = effectiveDateKey,
                        wordCount = row.wordCount,
                        createdAt = row.createdAt,
                        updatedAt = row.updatedAt,
                        snippet = snippet,
                        matchedInCustomer = customerHit
                    )
                )
            }
        }

        return results.sortedWith(
            compareByDescending<UnifiedSearchResult> { it.matchedInCustomer && hasQuery }
                .thenByDescending { it.updatedAt }
        )
    }

    private fun trimSnippet(text: String, maxLen: Int = 56): String {
        val singleLine = text.replace(Regex("\\s+"), " ").trim()
        return if (singleLine.length > maxLen) singleLine.take(maxLen) + "…" else singleLine
    }
}
