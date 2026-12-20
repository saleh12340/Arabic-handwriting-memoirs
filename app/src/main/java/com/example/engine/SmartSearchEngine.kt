package com.example.engine

import com.example.model.Notebook

data class SmartSearchMatch(
    val notebook: Notebook,
    val matchedInTitle: Boolean,
    val matchedLineIndices: List<Int>,
    val snippet: String?
)

object SmartSearchEngine {

    private val DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val PUNCT_SEPARATOR_REGEX = Regex("[,،\\-_\\s]+")

    fun normalizeForSearch(input: String): String {
        if (input.isBlank()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input.lowercase()) {
            val mapped = when (ch) {
                // Arabic-Indic digits -> Western digits
                '٠' -> '0'
                '١' -> '1'
                '٢' -> '2'
                '٣' -> '3'
                '٤' -> '4'
                '٥' -> '5'
                '٦' -> '6'
                '٧' -> '7'
                '٨' -> '8'
                '٩' -> '9'
                // Persian/Extended Arabic-Indic digits -> Western digits
                '۰' -> '0'
                '۱' -> '1'
                '۲' -> '2'
                '۳' -> '3'
                '۴' -> '4'
                '۵' -> '5'
                '۶' -> '6'
                '۷' -> '7'
                '۸' -> '8'
                '۹' -> '9'
                // Arabic letter variant normalization
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ة' -> 'ه'
                'ى' -> 'ي'
                'ؤ' -> 'و'
                'ئ' -> 'ي'
                // Thousand/decimal separators stripped only when comparing compact numeric tokens below
                '،', '\u066C' -> ','
                '\u066B' -> '.'
                '\u00A0' -> ' '
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
            .replace(DIACRITICS_REGEX, "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun compactNumbers(normalized: String): String {
        // Turn "15,000" or "15 000" into "15000" for seamless amount matching
        return normalized.replace(Regex("(?<=\\d)[,\\s](?=\\d)"), "")
    }

    fun matchesQuery(candidate: String, rawQuery: String): Boolean {
        val normQuery = normalizeForSearch(rawQuery)
        if (normQuery.isEmpty()) return true
        val normCandidate = normalizeForSearch(candidate)
        if (normCandidate.isEmpty()) return false

        val compactCandidate = compactNumbers(normCandidate)
        val compactQuery = compactNumbers(normQuery)

        if (compactCandidate.contains(compactQuery)) return true

        // Multi-term partial matching: every token in the query must appear in the candidate
        val terms = compactQuery.split(PUNCT_SEPARATOR_REGEX).filter { it.isNotBlank() }
        if (terms.isEmpty()) return false
        return terms.all { term ->
            compactCandidate.contains(term)
        }
    }

    fun searchNotebooks(notebooks: List<Notebook>, rawQuery: String): List<SmartSearchMatch> {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return notebooks.map {
                SmartSearchMatch(
                    notebook = it,
                    matchedInTitle = false,
                    matchedLineIndices = emptyList(),
                    snippet = null
                )
            }
        }

        val matches = mutableListOf<SmartSearchMatch>()
        for (notebook in notebooks) {
            val titleHit = matchesQuery(notebook.title, trimmed)
            val typedWordsText = notebook.tokens
                .mapNotNull { it.text?.takeIf { t -> t.isNotBlank() } }
                .joinToString(" ")
            val matchedLines = notebook.lineNotes.entries
                .sortedBy { it.key }
                .filter { (_, noteText) -> matchesQuery(noteText, trimmed) }

            val combinedText = buildString {
                append(notebook.title)
                if (typedWordsText.isNotEmpty()) {
                    append(' ')
                    append(typedWordsText)
                }
                if (notebook.lineNotes.isNotEmpty()) {
                    append(' ')
                    append(notebook.lineNotes.values.joinToString(" "))
                }
            }
            val combinedHit = matchesQuery(combinedText, trimmed)

            if (titleHit || matchedLines.isNotEmpty() || combinedHit) {
                val snippet = matchedLines.firstOrNull()?.let { (lineIdx, text) ->
                    "س${lineIdx + 1}: $text"
                } ?: typedWordsText.takeIf { it.isNotEmpty() && matchesQuery(it, trimmed) }?.let {
                    if (it.length > 48) it.take(48) + "…" else it
                }
                matches.add(
                    SmartSearchMatch(
                        notebook = notebook,
                        matchedInTitle = titleHit,
                        matchedLineIndices = matchedLines.map { it.key },
                        snippet = snippet
                    )
                )
            }
        }
        return matches
    }
}
