package com.example

import com.example.engine.NotebookLayoutEngine
import com.example.engine.ThermalPaperWidth
import com.example.engine.ThermalPrintDiagnostics
import com.example.engine.ThermalPrintEngine
import com.example.engine.ThermalPrintMode
import com.example.engine.ThermalPrintOptions
import com.example.engine.WordLifterEngine
import com.example.model.AppSettings
import com.example.model.LiftedToken
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.WordSizePreset
import com.example.model.WordTokenType
import com.example.model.WritingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LineManagementAndSizingTest {

    @Before
    fun setUp() {
        ThermalPrintDiagnostics.clear()
    }

    private fun word(id: String, scaleFactor: Float = 0.78f): LiftedToken = LiftedToken(
        id = id,
        type = WordTokenType.WORD,
        strokes = emptyList(),
        width = 80f,
        height = 40f,
        scaleFactor = scaleFactor
    )

    private fun br(id: String): LiftedToken = LiftedToken(
        id = id,
        type = WordTokenType.LINE_BREAK
    )

    private fun sp(id: String): LiftedToken = LiftedToken(
        id = id,
        type = WordTokenType.SPACE
    )

    private fun layoutOf(tokens: List<LiftedToken>, liftedWordScale: Float = 0.68f) =
        NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = WritingDirection.RTL,
            canvasWidthPx = 800f,
            lineHeightPx = 60f,
            topPaddingPx = 10f,
            horizontalPaddingPx = 24f,
            wordSpacingPx = 10f,
            liftedWordScale = liftedWordScale,
            padReferenceHeightPx = 200f,
            useTokenScaleFactor = true
        )

    @Test
    fun deleteFirstLine_keepsSlotAndAllowsInsertionInPlace() {
        val tokens = listOf(
            word("a1"), word("a2"), br("b0"),
            word("c1"), br("b1"),
            word("d1")
        )
        val initialLayout = layoutOf(tokens)
        val notes = mapOf(0 to "First", 1 to "Second", 2 to "Third")

        val edited = NotebookLayoutEngine.deleteLines(
            tokens = tokens,
            layout = initialLayout,
            lineIndices = setOf(0),
            lineNotes = notes
        )

        assertEquals(0, edited.targetLineIndex)
        assertEquals(0, edited.insertIndex)
        assertEquals(mapOf(1 to "Second", 2 to "Third"), edited.lineNotes)

        // Write a new word straight back into the freed first line
        val afterInsert = edited.tokens.toMutableList().apply {
            add(edited.insertIndex!!, word("new_a"))
        }
        val newLayout = layoutOf(afterInsert)
        assertEquals(0, newLayout.placedWords.first { it.token.id == "new_a" }.lineIndex)
        assertEquals(1, newLayout.placedWords.first { it.token.id == "c1" }.lineIndex)
        assertEquals(2, newLayout.placedWords.first { it.token.id == "d1" }.lineIndex)
    }

    @Test
    fun deleteMiddleLine_writesMultipleWordsStraightBackWithoutShiftingNeighbors() {
        val tokens = listOf(
            word("top"), br("b0"),
            word("mid1"), sp("s1"), word("mid2"), br("b1"),
            word("bot")
        )
        val initialLayout = layoutOf(tokens)
        val edited = NotebookLayoutEngine.deleteLines(
            tokens = tokens,
            layout = initialLayout,
            lineIndices = setOf(1),
            lineNotes = mapOf(0 to "Header", 1 to "OldMid", 2 to "Footer")
        )

        assertEquals(1, edited.targetLineIndex)
        assertNotNull(edited.insertIndex)

        // Simulate writing two sequential words inside the freed middle line
        val mutable = edited.tokens.toMutableList()
        var idx = edited.insertIndex!!
        mutable.add(idx, word("new_m1")); idx += 1
        mutable.add(idx, word("new_m2"))

        val updatedLayout = layoutOf(mutable)
        assertEquals(0, updatedLayout.placedWords.first { it.token.id == "top" }.lineIndex)
        assertEquals(1, updatedLayout.placedWords.first { it.token.id == "new_m1" }.lineIndex)
        assertEquals(1, updatedLayout.placedWords.first { it.token.id == "new_m2" }.lineIndex)
        assertEquals(2, updatedLayout.placedWords.first { it.token.id == "bot" }.lineIndex)
    }

    @Test
    fun deleteLastLine_rewritesInPlace() {
        val tokens = listOf(
            word("l0"), br("b0"),
            word("l1"), br("b1"),
            word("last_word")
        )
        val layout = layoutOf(tokens)
        val edited = NotebookLayoutEngine.deleteLines(
            tokens = tokens,
            layout = layout,
            lineIndices = setOf(2),
            lineNotes = mapOf(2 to "LastNote")
        )

        assertEquals(2, edited.targetLineIndex)
        assertTrue(edited.lineNotes.isEmpty())

        val rewritten = edited.tokens.toMutableList().apply {
            add(edited.insertIndex!!, word("replaced_last"))
        }
        val finalLayout = layoutOf(rewritten)
        assertEquals(2, finalLayout.placedWords.first { it.token.id == "replaced_last" }.lineIndex)
        assertEquals(0, finalLayout.placedWords.first { it.token.id == "l0" }.lineIndex)
        assertEquals(1, finalLayout.placedWords.first { it.token.id == "l1" }.lineIndex)
    }

    @Test
    fun deleteScatteredMultipleLines_preservesRemainingLines() {
        val tokens = listOf(
            word("r0"), br("b0"),
            word("r1"), br("b1"),
            word("r2"), br("b2"),
            word("r3"), br("b3"),
            word("r4")
        )
        val layout = layoutOf(tokens)
        val edited = NotebookLayoutEngine.deleteLines(
            tokens = tokens,
            layout = layout,
            lineIndices = setOf(1, 3),
            lineNotes = mapOf(0 to "N0", 1 to "N1", 2 to "N2", 3 to "N3", 4 to "N4")
        )

        assertEquals(mapOf(0 to "N0", 2 to "N2", 4 to "N4"), edited.lineNotes)
        val remainingLayout = layoutOf(edited.tokens)
        assertEquals(0, remainingLayout.placedWords.first { it.token.id == "r0" }.lineIndex)
        assertEquals(2, remainingLayout.placedWords.first { it.token.id == "r2" }.lineIndex)
        assertEquals(4, remainingLayout.placedWords.first { it.token.id == "r4" }.lineIndex)
        assertTrue(remainingLayout.placedWords.none { it.token.id == "r1" || it.token.id == "r3" })
    }

    @Test
    fun compactEmptyLines_pullsNotesUpwardAndRemapsLineNotesAccurately() {
        val tokens = listOf(
            br("lead"),
            word("w0"), br("b1"),
            br("empty1"),
            sp("orphan"), br("empty2"),
            word("w3"), br("b4"),
            br("trail"),
            word("w5")
        )
        val oldNotes = mapOf(1 to "First", 4 to "Middle", 6 to "End")

        val (compacted, remapped) = NotebookLayoutEngine.compactEmptyLines(tokens, oldNotes)
        val layout = layoutOf(compacted)

        assertEquals(3, layout.totalLines)
        assertEquals(0, layout.placedWords.first { it.token.id == "w0" }.lineIndex)
        assertEquals(1, layout.placedWords.first { it.token.id == "w3" }.lineIndex)
        assertEquals(2, layout.placedWords.first { it.token.id == "w5" }.lineIndex)
        assertEquals(mapOf(0 to "First", 1 to "Middle", 2 to "End"), remapped)
    }

    @Test
    fun perTokenScaleFactor_isolatesOldWordsFromNewWordSizeChanges() {
        val stroke = listOf(VectorStroke(points = listOf(VecPoint(10f, 10f), VecPoint(90f, 70f))))
        val oldNormalized = WordLifterEngine.normalizeWord(stroke, tokenScale = WordSizePreset.SMALL.scale)!!
        val newNormalized = WordLifterEngine.normalizeWord(stroke, tokenScale = WordSizePreset.LARGE.scale)!!

        // Even when global liftedWordScale changes to LARGE, old word keeps SMALL height!
        val layoutAfterSettingChange = layoutOf(
            tokens = listOf(oldNormalized.token, newNormalized.token),
            liftedWordScale = WordSizePreset.LARGE.scale
        )

        val oldPlaced = layoutAfterSettingChange.placedWords[0]
        val newPlaced = layoutAfterSettingChange.placedWords[1]
        assertTrue(newPlaced.rect.height > oldPlaced.rect.height * 1.35f)
        assertEquals(WordSizePreset.SMALL.scale, oldPlaced.token.scaleFactor, 0.001f)
        assertEquals(WordSizePreset.LARGE.scale, newPlaced.token.scaleFactor, 0.001f)
    }

    @Test
    fun tokensForNewPage_avoidsCreatingDuplicateBlankPage() {
        val empty = NotebookLayoutEngine.tokensForNewPage(emptyList(), currentTotalLines = 1)
        assertTrue(empty.isEmpty())

        val page0 = listOf(word("p0_w"))
        val withPage1 = NotebookLayoutEngine.tokensForNewPage(page0, currentTotalLines = 1, linesPerPage = 22)
        assertEquals(22, withPage1.count { it.type == WordTokenType.LINE_BREAK })

        // Calling again when standing on top of the brand-new empty page must NOT add another blank page
        val layoutPage1 = layoutOf(withPage1)
        val calledAgain = NotebookLayoutEngine.tokensForNewPage(
            tokens = withPage1,
            currentTotalLines = layoutPage1.totalLines,
            linesPerPage = 22
        )
        assertEquals(withPage1.size, calledAgain.size)
    }

    @Test
    fun thermalPrintEngine_selectsSpecificPagesAndAllPagesAccurately() {
        val tokens = mutableListOf<LiftedToken>()
        tokens.add(word("page0_word"))
        repeat(NotebookLayoutEngine.DEFAULT_LINES_PER_PAGE) { tokens.add(br("lb0_$it")) }
        tokens.add(word("page1_word"))
        repeat(NotebookLayoutEngine.DEFAULT_LINES_PER_PAGE) { tokens.add(br("lb1_$it")) }
        tokens.add(word("page2_word"))

        val settings = AppSettings()

        val selectedOnly = ThermalPrintEngine.selectTokensToPrint(
            tokens = tokens,
            direction = WritingDirection.RTL,
            settings = settings,
            options = ThermalPrintOptions(
                paperWidth = ThermalPaperWidth.MM_58,
                mode = ThermalPrintMode.SELECTED_PAGES,
                selectedPageIndices = setOf(0, 2)
            )
        )
        val selectedIds = selectedOnly.first.filter { it.type == WordTokenType.WORD }.map { it.id }.toSet()
        assertEquals(setOf("page0_word", "page2_word"), selectedIds)
        assertEquals(2, selectedOnly.second)

        val allPages = ThermalPrintEngine.selectTokensToPrint(
            tokens = tokens,
            direction = WritingDirection.RTL,
            settings = settings,
            options = ThermalPrintOptions(
                paperWidth = ThermalPaperWidth.MM_58,
                mode = ThermalPrintMode.ALL_PAGES
            )
        )
        val allIds = allPages.first.filter { it.type == WordTokenType.WORD }.map { it.id }.toSet()
        assertEquals(setOf("page0_word", "page1_word", "page2_word"), allIds)
        assertEquals(3, allPages.second)
    }

    @Test
    fun thermalPrintDiagnostics_recordsIdenticalCrc32AcrossRepeatedJobs() {
        val escPos = ThermalPrintEngine.encodeMonochromeRasterToEscPos(
            width = 384,
            height = 24,
            feedDotsAfterPrint = 16
        ) { x, y -> (x + y) % 5 == 0 }

        val first = ThermalPrintDiagnostics.record(jobId = 1, bytes = escPos, outcome = "SUCCESS")
        val second = ThermalPrintDiagnostics.record(jobId = 2, bytes = escPos, outcome = "SUCCESS")
        val third = ThermalPrintDiagnostics.record(jobId = 3, bytes = escPos, outcome = "SUCCESS")

        assertTrue(first.framingValid)
        assertEquals(first.crc32Hex, second.crc32Hex)
        assertEquals(second.crc32Hex, third.crc32Hex)
        assertEquals(first.byteCount, third.byteCount)
        assertEquals(3, ThermalPrintDiagnostics.recentEntries().size)
    }
}
