package com.example

import com.example.engine.NotebookLayoutEngine
import com.example.engine.SmartSearchEngine
import com.example.engine.ThermalPrintEngine
import com.example.engine.ThermalPrintMode
import com.example.engine.ThermalPrintOptions
import com.example.model.AppSettings
import com.example.model.LiftedToken
import com.example.model.Notebook
import com.example.model.PaperStyle
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.WordTokenType
import com.example.model.WritingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialLedgerAndPrintTest {

    private fun sampleNotebook(
        id: String,
        title: String,
        lineNotes: Map<Int, String> = emptyMap(),
        tokens: List<LiftedToken> = emptyList()
    ) = Notebook(
        id = id,
        title = title,
        direction = WritingDirection.RTL,
        tokens = tokens,
        wordCount = tokens.count { it.type == WordTokenType.WORD },
        createdAt = 1L,
        updatedAt = 2L,
        lineNotes = lineNotes
    )

    private fun makeWord(id: String, width: Float = 120f, height: Float = 60f): LiftedToken {
        return LiftedToken(
            id = id,
            type = WordTokenType.WORD,
            strokes = listOf(
                VectorStroke(
                    points = listOf(VecPoint(0f, 10f), VecPoint(width, height))
                )
            ),
            width = width,
            height = height
        )
    }

    @Test
    fun smartSearch_matchesArabicPersianAndEnglishDigitsAndCommaAmounts() {
        val notebook = sampleNotebook(
            id = "n1",
            title = "دفتر المديونيات",
            lineNotes = mapOf(
                0 to "١٥٬٠٠٠ - أحمد محمد - باقي حساب البضاعة",
                1 to "25,000 - صالح - استلم جزءاً من المبلغ"
            )
        )

        val englishQuery = SmartSearchEngine.searchNotebooks(listOf(notebook), "15000")
        assertEquals(1, englishQuery.size)
        assertEquals(listOf(0), englishQuery.first().matchedLineIndices)
        assertNotNull(englishQuery.first().snippet)

        val arabicDigitQuery = SmartSearchEngine.searchNotebooks(listOf(notebook), "٢٥٠٠٠")
        assertEquals(1, arabicDigitQuery.size)
        assertEquals(listOf(1), arabicDigitQuery.first().matchedLineIndices)

        val persianDigitQuery = SmartSearchEngine.searchNotebooks(listOf(notebook), "۱۵۰۰۰")
        assertEquals(1, persianDigitQuery.size)
        assertEquals(listOf(0), persianDigitQuery.first().matchedLineIndices)
    }

    @Test
    fun smartSearch_normalizesArabicLettersAndPartialMixedQueries() {
        val notebook = sampleNotebook(
            id = "n2",
            title = "حسابات السوق",
            lineNotes = mapOf(
                0 to "15000 - أحمد محمد - باقي حساب البضاعة",
                1 to "12000 - عبدالله - دفع 5000 والباقي مستحق",
                2 to "7500 - فاطمة علي - قيمة مشتريات آجلة"
            )
        )

        val hitHamza = SmartSearchEngine.searchNotebooks(listOf(notebook), "احمد 15000")
        assertEquals(1, hitHamza.size)
        assertEquals(listOf(0), hitHamza.first().matchedLineIndices)

        val hitTaMarbuta = SmartSearchEngine.searchNotebooks(listOf(notebook), "فاطمه")
        assertEquals(1, hitTaMarbuta.size)
        assertEquals(listOf(2), hitTaMarbuta.first().matchedLineIndices)

        val hitPartialMixed = SmartSearchEngine.searchNotebooks(listOf(notebook), "عبدالله 5000")
        assertEquals(1, hitPartialMixed.size)
        assertEquals(listOf(1), hitPartialMixed.first().matchedLineIndices)

        val noMatch = SmartSearchEngine.searchNotebooks(listOf(notebook), "99999 غيرموجود")
        assertTrue(noMatch.isEmpty())
    }

    @Test
    fun smartSearch_blankQueryReturnsAllWithNoSnippet() {
        val n1 = sampleNotebook("1", "الأول")
        val n2 = sampleNotebook("2", "الثاني")
        val results = SmartSearchEngine.searchNotebooks(listOf(n1, n2), "   ")
        assertEquals(2, results.size)
        assertTrue(results.all { it.snippet == null && !it.matchedInTitle })
    }

    @Test
    fun layoutEngine_compactHeightPaginationAndLineExtraction() {
        val compactHeight = NotebookLayoutEngine.lineHeightDpForPaper(PaperStyle.NARROW_RULED, 0.85f)
        val roomyHeight = NotebookLayoutEngine.lineHeightDpForPaper(PaperStyle.STANDARD_RULED, 1.2f)
        assertTrue(compactHeight < roomyHeight)
        assertEquals(0, NotebookLayoutEngine.pageIndexForLine(0, 22))
        assertEquals(0, NotebookLayoutEngine.pageIndexForLine(21, 22))
        assertEquals(1, NotebookLayoutEngine.pageIndexForLine(22, 22))
        assertEquals(22..43, NotebookLayoutEngine.lineRangeForPage(1, 22))

        val tokens = listOf(
            makeWord("w1"),
            LiftedToken(id = "br1", type = WordTokenType.LINE_BREAK),
            makeWord("w2"),
            LiftedToken(id = "br2", type = WordTokenType.LINE_BREAK),
            makeWord("w3")
        )
        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = WritingDirection.RTL,
            canvasWidthPx = 960f,
            lineHeightPx = 80f,
            topPaddingPx = 20f,
            horizontalPaddingPx = 30f,
            wordSpacingPx = 18f,
            liftedWordScale = 0.78f,
            padReferenceHeightPx = 240f
        )
        assertEquals(3, layout.totalLines)

        val extracted = NotebookLayoutEngine.extractTokensForLines(layout, setOf(0, 2))
        assertEquals(listOf("w1", "lb_1", "w3"), extracted.map { it.id })
    }

    @Test
    fun thermalPrintEngine_selectTokensByModeOnlyReturnsRequestedLines() {
        val tokens = listOf(
            makeWord("l0_a"),
            makeWord("l0_b"),
            LiftedToken(id = "br0", type = WordTokenType.LINE_BREAK),
            makeWord("l1_a"),
            LiftedToken(id = "br1", type = WordTokenType.LINE_BREAK),
            makeWord("l2_a")
        )
        val settings = AppSettings()

        val (currentTokens, currentLines) = ThermalPrintEngine.selectTokensToPrint(
            tokens = tokens,
            direction = WritingDirection.RTL,
            settings = settings,
            options = ThermalPrintOptions(mode = ThermalPrintMode.CURRENT_NOTE)
        )
        assertEquals(1, currentLines)
        assertEquals(listOf("l2_a"), currentTokens.filter { it.type == WordTokenType.WORD }.map { it.id })

        val (selectedTokens, selectedLinesCount) = ThermalPrintEngine.selectTokensToPrint(
            tokens = tokens,
            direction = WritingDirection.RTL,
            settings = settings,
            options = ThermalPrintOptions(
                mode = ThermalPrintMode.SELECTED_LINES,
                selectedLineIndices = setOf(0, 2)
            )
        )
        assertEquals(2, selectedLinesCount)
        assertEquals(
            listOf("l0_a", "l0_b", "l2_a"),
            selectedTokens.filter { it.type == WordTokenType.WORD }.map { it.id }
        )

        val (emptyPageTokens, emptyPageLines) = ThermalPrintEngine.selectTokensToPrint(
            tokens = tokens,
            direction = WritingDirection.RTL,
            settings = settings,
            options = ThermalPrintOptions(
                mode = ThermalPrintMode.FULL_PAGE,
                targetPageIndex = 3
            )
        )
        assertEquals(0, emptyPageLines)
        assertTrue(emptyPageTokens.isEmpty())

        val (firstPageTokens, firstPageLines) = ThermalPrintEngine.selectTokensToPrint(
            tokens = tokens,
            direction = WritingDirection.RTL,
            settings = settings,
            options = ThermalPrintOptions(
                mode = ThermalPrintMode.FULL_PAGE,
                targetPageIndex = 0
            )
        )
        assertEquals(3, firstPageLines)
        assertFalse(firstPageTokens.isEmpty())
    }
}
