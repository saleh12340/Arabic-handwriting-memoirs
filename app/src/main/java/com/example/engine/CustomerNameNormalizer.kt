package com.example.engine

import com.example.model.CustomerWithStats
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/**
 * Pure JVM normalization, similarity matching, and calendar date-key helpers for
 * customer deduplication and daily journal indexing.
 */
object CustomerNameNormalizer {

    private val TASHKEEL_AND_TATWEEL_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val DATE_KEY_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")

    /**
     * Exact comparison key stored in Room (`customers.normalizedName` UNIQUE index):
     * 1. Converts NBSP & collapses repeated whitespace; trims ends.
     * 2. Strips Arabic diacritics (tashkeel) and tatweel (ـ).
     * 3. Unifies common alef forms (أ إ آ ٱ -> ا).
     * 4. Converts Arabic-Indic / Persian digits to Western digits and lowercases Latin.
     */
    fun normalize(raw: String): String {
        if (raw.isBlank()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw.lowercase(Locale.ROOT)) {
            val mapped = when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                '\u00A0', '\t', '\n', '\r' -> ' '
                else -> mapDigitToWestern(ch)
            }
            sb.append(mapped)
        }
        return sb.toString()
            .replace(TASHKEEL_AND_TATWEEL_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /**
     * Display-friendly cleanup that keeps original letter forms/alefs intact while
     * removing accidental leading/trailing/repeated spaces.
     */
    fun cleanDisplayName(raw: String): String {
        return raw.replace('\u00A0', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /**
     * Looser phonetic key used strictly for non-automatic similarity suggestions.
     * Never used to block creation or auto-merge accounts.
     */
    fun looseNormalize(raw: String): String {
        val base = normalize(raw)
        if (base.isEmpty()) return ""
        val sb = StringBuilder(base.length)
        for (ch in base) {
            val mapped = when (ch) {
                'ة' -> 'ه'
                'ى' -> 'ي'
                'ؤ' -> 'و'
                'ئ' -> 'ي'
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    fun normalizeDigitsToWestern(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            sb.append(mapDigitToWestern(ch))
        }
        return sb.toString()
    }

    private fun mapDigitToWestern(ch: Char): Char = when (ch) {
        '٠', '۰' -> '0'
        '١', '۱' -> '1'
        '٢', '۲' -> '2'
        '٣', '۳' -> '3'
        '٤', '۴' -> '4'
        '٥', '۵' -> '5'
        '٦', '۶' -> '6'
        '٧', '۷' -> '7'
        '٨', '۸' -> '8'
        '٩', '۹' -> '9'
        else -> ch
    }

    fun findExactCustomer(rawName: String, customers: List<CustomerWithStats>): CustomerWithStats? {
        val key = normalize(rawName)
        if (key.isEmpty()) return null
        return customers.firstOrNull { it.normalizedName == key }
    }

    /**
     * Finds non-exact similar customers for manual user selection/suggestions.
     * Never auto-merges or replaces the user's input.
     */
    fun findSimilarCustomers(
        rawName: String,
        customers: List<CustomerWithStats>,
        limit: Int = 5
    ): List<CustomerWithStats> {
        val exactKey = normalize(rawName)
        if (exactKey.isEmpty()) return emptyList()
        val queryLoose = looseNormalize(rawName)
        val queryTokens = queryLoose.split(' ').filter { it.length >= 2 }

        data class Scored(val customer: CustomerWithStats, val score: Int)
        val scored = mutableListOf<Scored>()

        for (customer in customers) {
            // Exact matches are handled separately in the duplicate alert card
            if (customer.normalizedName == exactKey) continue
            val candLoose = looseNormalize(customer.displayName)
            if (candLoose.isEmpty()) continue

            val score = computeSimilarityScore(queryLoose, queryTokens, candLoose)
            if (score > 0) {
                scored.add(Scored(customer, score))
            }
        }

        return scored
            .sortedWith(compareByDescending<Scored> { it.score }.thenByDescending { it.customer.lastActivityAt })
            .take(limit)
            .map { it.customer }
    }

    private fun computeSimilarityScore(
        queryLoose: String,
        queryTokens: List<String>,
        candLoose: String
    ): Int {
        // Same loose phonetic spelling (e.g., فاطمه vs فاطمة)
        if (queryLoose == candLoose) return 100
        // Direct substring or prefix match
        if (candLoose.startsWith(queryLoose) || queryLoose.startsWith(candLoose)) return 85
        if (candLoose.contains(queryLoose) || queryLoose.contains(candLoose)) return 70

        // Shared word tokens
        val candTokens = candLoose.split(' ').filter { it.length >= 2 }
        val sharedTokens = queryTokens.count { qTok ->
            candTokens.any { cTok ->
                cTok == qTok || (qTok.length >= 3 && (cTok.startsWith(qTok) || qTok.startsWith(cTok)))
            }
        }
        if (sharedTokens > 0) return 50 + sharedTokens * 10

        // Bounded edit distance for typos (e.g., محمد vs محمود)
        if (queryLoose.length >= 3 && candLoose.length >= 3 && abs(queryLoose.length - candLoose.length) <= 2) {
            val maxDist = if (queryLoose.length <= 5) 1 else 2
            val dist = levenshteinDistance(queryLoose, candLoose, maxDist)
            if (dist <= maxDist) return 45 - dist * 10
        }
        return 0
    }

    internal fun levenshteinDistance(a: String, b: String, limit: Int): Int {
        if (a == b) return 0
        if (abs(a.length - b.length) > limit) return limit + 1
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            val ai = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ai == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
                if (curr[j] < rowMin) rowMin = curr[j]
            }
            if (rowMin > limit) return limit + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    fun normalizePhone(raw: String?): String? {
        val cleaned = raw?.trim()?.let { normalizeDigitsToWestern(it) }
            ?.replace(Regex("[^0-9+]"), "")
            ?.takeIf { it.isNotEmpty() }
        return cleaned
    }

    fun dateKeyFromMillis(millis: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    fun todayDateKey(nowMillis: Long = System.currentTimeMillis()): String = dateKeyFromMillis(nowMillis)

    fun isValidDateKey(dateKey: String): Boolean = DATE_KEY_REGEX.matches(dateKey.trim())

    fun formatDisplayDate(dateKey: String): String {
        val match = DATE_KEY_REGEX.matchEntire(dateKey.trim()) ?: return dateKey
        val (year, month, day) = match.destructured
        return "$day/$month/$year"
    }

    fun extractYear(dateKey: String): String = dateKey.take(4)

    fun extractYearMonth(dateKey: String): String = dateKey.take(7)

    fun extractMonth(dateKey: String): String {
        val match = DATE_KEY_REGEX.matchEntire(dateKey.trim()) ?: return ""
        return match.groupValues[2]
    }

    fun shiftDateKey(dateKey: String, deltaDays: Int): String {
        val match = DATE_KEY_REGEX.matchEntire(dateKey.trim()) ?: return todayDateKey()
        val (y, m, d) = match.destructured
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(y.toInt(), m.toInt() - 1, d.toInt(), 12, 0, 0)
        cal.add(Calendar.DAY_OF_MONTH, deltaDays)
        return dateKeyFromMillis(cal.timeInMillis)
    }

    fun formatMonthYear(yearMonth: String, isArabic: Boolean): String {
        val parts = yearMonth.split('-')
        if (parts.size != 2) return yearMonth
        val year = parts[0]
        val monthNum = parts[1].toIntOrNull() ?: return yearMonth
        val monthName = if (isArabic) {
            when (monthNum) {
                1 -> "يناير"
                2 -> "فبراير"
                3 -> "مارس"
                4 -> "أبريل"
                5 -> "مايو"
                6 -> "يونيو"
                7 -> "يوليو"
                8 -> "أغسطس"
                9 -> "سبتمبر"
                10 -> "أكتوبر"
                11 -> "نوفمبر"
                12 -> "ديسمبر"
                else -> parts[1]
            }
        } else {
            when (monthNum) {
                1 -> "Jan"
                2 -> "Feb"
                3 -> "Mar"
                4 -> "Apr"
                5 -> "May"
                6 -> "Jun"
                7 -> "Jul"
                8 -> "Aug"
                9 -> "Sep"
                10 -> "Oct"
                11 -> "Nov"
                12 -> "Dec"
                else -> parts[1]
            }
        }
        return "$monthName $year"
    }

    fun formatTimeShort(millis: Long): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }
}
