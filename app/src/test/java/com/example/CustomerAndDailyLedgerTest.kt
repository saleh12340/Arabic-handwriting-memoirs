package com.example

import com.example.data.InkLiftDatabase
import com.example.data.NotebookEntity
import com.example.engine.CustomerNameNormalizer
import com.example.engine.UnifiedSearchEngine
import com.example.model.CustomerWithStats
import com.example.model.NotebookSearchIndexRow
import com.example.model.NotebookSummary
import com.example.model.SearchFilterType
import com.example.model.WritingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerAndDailyLedgerTest {

    private fun sampleCustomer(
        id: String,
        displayName: String,
        phone: String? = null,
        count: Int = 1,
        lastActivityAt: Long = 1000L
    ) = CustomerWithStats(
        id = id,
        displayName = displayName,
        normalizedName = CustomerNameNormalizer.normalize(displayName),
        phone = phone,
        createdAt = 1000L,
        updatedAt = lastActivityAt,
        notebookCount = count,
        lastActivityAt = lastActivityAt
    )

    @Test
    fun normalizeArabicName_stripsSpacesTashkeelTatweelAndUnifiesAlef() {
        val base = CustomerNameNormalizer.normalize("احمد محمد")
        assertEquals(base, CustomerNameNormalizer.normalize("  أحمد   محمد  "))
        assertEquals(base, CustomerNameNormalizer.normalize("إحمد\u00A0مُحَمَّد"))
        assertEquals(base, CustomerNameNormalizer.normalize("آحـمـد   مُحَـمّـد"))
        assertEquals(base, CustomerNameNormalizer.normalize("ٱحمد\tمحمد"))
    }

    @Test
    fun normalizeArabicName_handlesLatinCaseAndArabicDigits() {
        assertEquals("ali 2026", CustomerNameNormalizer.normalize("  ALI   ٢٠٢٦ "))
        assertEquals("sara 15", CustomerNameNormalizer.normalize("Sara   ۱۵"))
    }

    @Test
    fun cleanDisplayName_preservesOriginalFormsWhileCollapsingSpaces() {
        assertEquals("أحمد محمد علي", CustomerNameNormalizer.cleanDisplayName("  أحمد   محمد\u00A0علي "))
    }

    @Test
    fun exactDuplicateDetection_matchesAcrossNormalizedVariants() {
        val existing = listOf(
            sampleCustomer("c1", "أحمد محمد", count = 3, lastActivityAt = 5000L),
            sampleCustomer("c2", "خالد السالم", count = 1, lastActivityAt = 4000L)
        )
        val match = CustomerNameNormalizer.findExactCustomer("  احمد   مُحَـمّد ", existing)
        assertNotNull(match)
        assertEquals("c1", match?.id)
        assertEquals(3, match?.notebookCount)

        assertNull(CustomerNameNormalizer.findExactCustomer("أحمد محمود", existing))
    }

    @Test
    fun similarCustomers_suggestsWithoutExactOrAutoMerge() {
        val existing = listOf(
            sampleCustomer("c1", "أحمد محمد", lastActivityAt = 5000L),
            sampleCustomer("c2", "أحمد محمد علي", lastActivityAt = 4500L),
            sampleCustomer("c3", "أحمد محمود", lastActivityAt = 4000L),
            sampleCustomer("c4", "فاطمة حسن", lastActivityAt = 3500L),
            sampleCustomer("c5", "سالم عمر", lastActivityAt = 3000L)
        )

        // Exact match excluded from suggestions list
        val similarToAhmed = CustomerNameNormalizer.findSimilarCustomers("أحمد محمد", existing)
        assertFalse(similarToAhmed.any { it.id == "c1" })
        assertTrue(similarToAhmed.any { it.id == "c2" })
        assertTrue(similarToAhmed.any { it.id == "c3" })
        assertFalse(similarToAhmed.any { it.id == "c5" })

        // Phonetic ة vs ه shows up as suggestion, NOT exact duplicate!
        assertNull(CustomerNameNormalizer.findExactCustomer("فاطمه حسن", existing))
        val similarToFatima = CustomerNameNormalizer.findSimilarCustomers("فاطمه حسن", existing)
        assertEquals(listOf("c4"), similarToFatima.map { it.id })
    }

    @Test
    fun phoneNormalization_stripsSeparatorsAndConvertsDigits() {
        assertEquals("+966501234567", CustomerNameNormalizer.normalizePhone("+٩٦٦ ٥٠-١٢٣-٤٥٦٧"))
        assertNull(CustomerNameNormalizer.normalizePhone("   "))
    }

    @Test
    fun dateKeyHelpers_formatShiftAndExtractCorrectly() {
        assertEquals("21/12/2026", CustomerNameNormalizer.formatDisplayDate("2026-12-21"))
        assertEquals("2026", CustomerNameNormalizer.extractYear("2026-12-21"))
        assertEquals("2026-12", CustomerNameNormalizer.extractYearMonth("2026-12-21"))
        assertEquals("2026-12-20", CustomerNameNormalizer.shiftDateKey("2026-12-21", -1))
        assertEquals("2027-01-01", CustomerNameNormalizer.shiftDateKey("2026-12-31", 1))
        assertEquals("2026-12-31", CustomerNameNormalizer.shiftDateKey("2027-01-01", -1))
        assertEquals("ديسمبر 2026", CustomerNameNormalizer.formatMonthYear("2026-12", isArabic = true))
        assertEquals("Dec 2026", CustomerNameNormalizer.formatMonthYear("2026-12", isArabic = false))
    }

    @Test
    fun unifiedSearch_filtersByCustomerDateMonthYearRecentAndArabicDigits() {
        val now = 1_797_840_000_000L // reference timestamp
        val oldTime = now - (40L * 24L * 60L * 60L * 1000L)

        val rows = listOf(
            NotebookSearchIndexRow(
                id = "n1",
                title = "دفتر حسابات ديسمبر",
                direction = WritingDirection.RTL,
                wordCount = 12,
                createdAt = now,
                updatedAt = now,
                customerId = "c1",
                customerName = "أحمد محمد",
                dailyNotebookId = "d1",
                dailyDateKey = "2026-12-21",
                lineNotes = mapOf(0 to "باقي مبلغ ١٥٠٠٠ ريال"),
                searchableTypedText = "دفعة أولى 5000"
            ),
            NotebookSearchIndexRow(
                id = "n2",
                title = "ملاحظة يومية عامة",
                direction = WritingDirection.RTL,
                wordCount = 4,
                createdAt = now - 1000L,
                updatedAt = now - 1000L,
                customerId = null,
                customerName = null,
                dailyNotebookId = "d1",
                dailyDateKey = "2026-12-21",
                lineNotes = mapOf(0 to "مصاريف محل"),
                searchableTypedText = ""
            ),
            NotebookSearchIndexRow(
                id = "n3",
                title = "سجل العام الماضي",
                direction = WritingDirection.RTL,
                wordCount = 8,
                createdAt = oldTime,
                updatedAt = oldTime,
                customerId = "c2",
                customerName = "خالد علي",
                dailyNotebookId = "d2",
                dailyDateKey = "2025-11-05",
                lineNotes = emptyMap(),
                searchableTypedText = ""
            )
        )

        // Match customer name ignoring alef/tashkeel
        val byCustomerName = UnifiedSearchEngine.search(rows, "احمد مُحمّد")
        assertEquals(listOf("n1"), byCustomerName.map { it.notebookId })
        assertTrue(byCustomerName.first().matchedInCustomer)

        // Match Arabic-Indic digits stored as Western digits & vice versa
        val byAmount = UnifiedSearchEngine.search(rows, "15000")
        assertEquals(listOf("n1"), byAmount.map { it.notebookId })
        val byArabicAmount = UnifiedSearchEngine.search(rows, "٥٠٠٠")
        assertEquals(listOf("n1"), byArabicAmount.map { it.notebookId })

        // Match display date
        val byDateQuery = UnifiedSearchEngine.search(rows, "21/12/2026")
        assertEquals(setOf("n1", "n2"), byDateQuery.map { it.notebookId }.toSet())

        // Filter by RECENT excludes old 40-day note
        val recent = UnifiedSearchEngine.search(rows, "", filterType = SearchFilterType.RECENT, nowMillis = now)
        assertEquals(setOf("n1", "n2"), recent.map { it.notebookId }.toSet())

        // Filter by CUSTOMER
        val onlyC2 = UnifiedSearchEngine.search(
            rows,
            "",
            filterType = SearchFilterType.CUSTOMER,
            selectedCustomerId = "c2"
        )
        assertEquals(listOf("n3"), onlyC2.map { it.notebookId })

        // Filter by DATE, MONTH, YEAR
        val onlyDec21 = UnifiedSearchEngine.search(
            rows,
            "",
            filterType = SearchFilterType.DATE,
            selectedDateKey = "2026-12-21"
        )
        assertEquals(setOf("n1", "n2"), onlyDec21.map { it.notebookId }.toSet())

        val only2025Nov = UnifiedSearchEngine.search(
            rows,
            "",
            filterType = SearchFilterType.MONTH,
            selectedMonthKey = "2025-11"
        )
        assertEquals(listOf("n3"), only2025Nov.map { it.notebookId })

        val only2025 = UnifiedSearchEngine.search(
            rows,
            "",
            filterType = SearchFilterType.YEAR,
            selectedYear = "2025"
        )
        assertEquals(listOf("n3"), only2025.map { it.notebookId })
    }

    @Test
    fun migration2to3_isNonDestructiveAndCreatesRequiredUniqueIndices() {
        val statements = InkLiftDatabase.MIGRATION_2_3_STATEMENTS
        assertTrue(statements.isNotEmpty())

        val joinedUpper = statements.joinToString("\n").uppercase()
        // Must NEVER destroy or rewrite legacy data
        assertFalse(joinedUpper.contains("DROP TABLE"))
        assertFalse(joinedUpper.contains("DELETE FROM"))
        assertFalse(joinedUpper.contains("TRUNCATE"))
        assertFalse(joinedUpper.contains("TOKENSJSON"))
        assertFalse(joinedUpper.contains("LINENOTESJSON"))
        assertFalse(joinedUpper.contains("DRAFTPADJSON"))

        // Must enforce UNIQUE constraints & indexed nullable links
        assertTrue(joinedUpper.contains("CREATE TABLE IF NOT EXISTS `CUSTOMERS`"))
        assertTrue(joinedUpper.contains("CREATE UNIQUE INDEX IF NOT EXISTS `INDEX_CUSTOMERS_NORMALIZEDNAME`"))
        assertTrue(joinedUpper.contains("CREATE TABLE IF NOT EXISTS `DAILY_NOTEBOOKS`"))
        assertTrue(joinedUpper.contains("CREATE UNIQUE INDEX IF NOT EXISTS `INDEX_DAILY_NOTEBOOKS_DATEKEY`"))
        assertTrue(joinedUpper.contains("ALTER TABLE `NOTEBOOKS` ADD COLUMN `CUSTOMERID` TEXT"))
        assertTrue(joinedUpper.contains("ALTER TABLE `NOTEBOOKS` ADD COLUMN `DAILYNOTEBOOKID` TEXT"))
        assertTrue(joinedUpper.contains("CREATE INDEX IF NOT EXISTS `INDEX_NOTEBOOKS_CUSTOMERID`"))
        assertTrue(joinedUpper.contains("CREATE INDEX IF NOT EXISTS `INDEX_NOTEBOOKS_DAILYNOTEBOOKID`"))
    }

    @Test
    fun legacyNotebookEntity_defaultsToNullLinksAndPreservesAllLegacyFields() {
        val legacy = NotebookEntity(
            id = "legacy-id-123",
            title = "دفتر قديم",
            direction = "RTL",
            tokensJson = "[{\"id\":\"t1\"}]",
            wordCount = 1,
            createdAt = 100L,
            updatedAt = 200L,
            lastScrollY = 42,
            lineNotesJson = "{\"0\":\"1500\"}",
            draftPadJson = "[]"
        )
        assertNull(legacy.customerId)
        assertNull(legacy.dailyNotebookId)
        assertEquals("legacy-id-123", legacy.id)
        assertEquals("[{\"id\":\"t1\"}]", legacy.tokensJson)
        assertEquals("{\"0\":\"1500\"}", legacy.lineNotesJson)

        // Safe unlink keeps all note data intact
        val linked = NotebookSummary(
            id = legacy.id,
            title = legacy.title,
            direction = WritingDirection.RTL,
            wordCount = 1,
            createdAt = 100L,
            updatedAt = 200L,
            customerId = "c1",
            customerName = "أحمد محمد",
            dailyNotebookId = "d1",
            dailyDateKey = "2026-12-21"
        )
        assertFalse(linked.isLegacyUnlinked)

        val unlinked = linked.copy(customerId = null, customerName = null)
        assertEquals("legacy-id-123", unlinked.id)
        assertEquals("d1", unlinked.dailyNotebookId)
        assertFalse(unlinked.isLegacyUnlinked) // still inside daily journal

        val completelyDetached = unlinked.copy(dailyNotebookId = null, dailyDateKey = null)
        assertTrue(completelyDetached.isLegacyUnlinked)
    }
}
